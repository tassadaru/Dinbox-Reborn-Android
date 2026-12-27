package dinboxfix;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PictureInPictureParams;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.Rational;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.LifecycleEventListener;
import com.facebook.react.bridge.WritableMap;
import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.uimanager.events.RCTEventEmitter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;

/**
 * Dinbox phone app: the video view behind every player screen (live TV, archive, films). Media3 instead of Android's
 * MediaPlayer (which leaked memory on some live channels), plus: automatic reconnect with a fresh link and the last
 * picture kept on screen, best quality on Wi-Fi, choice of sound / subtitles / quality / picture size, and
 * picture-in-picture. Android's MediaPlayer stays as the fallback for a stream Media3 can't play.
 */
public class PhonePlayer extends FrameLayout implements LifecycleEventListener {
    static final String TAG = "DinboxFix";
    public static final String[] EVENTS = { "onVideoLoadStart", "onVideoLoad", "onVideoError", "onVideoProgress", "onTimedMetadata", "onVideoSeek", "onVideoEnd",
            "onPlaybackStalled", "onPlaybackResume", "onReadyForDisplay", "onVideoFullscreenPlayerWillPresent", "onVideoFullscreenPlayerDidPresent",
            "onVideoFullscreenPlayerWillDismiss", "onVideoFullscreenPlayerDidDismiss" };
    static final int EVERY_MS = 3000, MAX_MS = 60000, NOTE_MS = 2000, STALL_MS = 6000;
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    static PhonePlayer current;

    private final ThemedReactContext rc;
    private final SurfaceView surface;
    private final ImageView still;
    private final ProgressBar spinner;
    private final TextView note;
    private final SharedPreferences prefs;
    private ExoPlayer x;
    private DefaultTrackSelector ts;
    private android.media.MediaPlayer mp;       // fallback
    private boolean mpReady;
    private String src = "", appMode = "3", lastSubs = "";
    private boolean paused, muted, repeat, background, hostOn = true, loadedSent, sawReady, live;
    boolean released;
    private float volume = 1f, rate = 1f, ratio;
    private long interval = 250, wantSeek = -1, lastPos;
    // reconnect
    private boolean cycle;
    private int tries, formatErrors, gen, code;
    private boolean empty;                      // the channel sends an empty stream: every 10 s, 6 times
    private long t0;
    // picture in picture
    private FrameLayout pip;

    public PhonePlayer(ThemedReactContext c) {
        super(c);
        rc = c;
        prefs = c.getSharedPreferences("dinbox_phone", 0);
        if (PhoneLive.prefs == null) { PhoneLive.prefs = prefs; PhoneLive.SESSIONS.load(prefs.getString("sessions", ""), System.currentTimeMillis()); }
        setBackgroundColor(0xff000000);
        surface = new SurfaceView(c);
        addView(surface);
        still = new ImageView(c);
        still.setScaleType(ImageView.ScaleType.FIT_XY);
        still.setVisibility(GONE);
        addView(still);
        spinner = new ProgressBar(c);
        spinner.setVisibility(GONE);
        addView(spinner);
        note = new TextView(c);
        note.setTextColor(0xffffffff); note.setTextSize(13); note.setGravity(Gravity.CENTER);
        int p = dp(12);
        note.setPadding(p, p / 2, p, p / 2);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xd0080a10); g.setCornerRadius(dp(10));
        note.setBackground(g);
        note.setVisibility(GONE);
        addView(note);
        c.addLifecycleEventListener(this);
        ALIVE.add(this); watch(c.getApplicationContext());
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    // ------------------------------------------------------------------ size: React Native lays out only this view
    private final Runnable relayout = new Runnable() { public void run() {
        measure(MeasureSpec.makeMeasureSpec(getWidth(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(getHeight(), MeasureSpec.EXACTLY));
        layout(getLeft(), getTop(), getRight(), getBottom());
    } };
    @Override public void requestLayout() { super.requestLayout(); if (relayout != null) post(relayout); }

    @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
        int w = r - l, h = b - t;
        if (surface.getParent() == this) place(surface, w, h);
        place(still, w, h);
        spinner.measure(MeasureSpec.makeMeasureSpec(dp(44), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(44), MeasureSpec.EXACTLY));
        spinner.layout((w - dp(44)) / 2, (h - dp(44)) / 2, (w + dp(44)) / 2, (h + dp(44)) / 2);
        note.measure(MeasureSpec.makeMeasureSpec(Math.max(0, w * 9 / 10), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(h, MeasureSpec.AT_MOST));
        int nw = note.getMeasuredWidth(), nh = note.getMeasuredHeight(), y = loadedSent ? Math.max(0, (h - nh) / 2) : Math.min(dp(52), Math.max(0, h - nh));
        note.layout((w - nw) / 2, y, (w + nw) / 2, y + nh);
    }

    private void place(View v, int w, int h) {
        int vw = w, vh = h;
        float a = shape();
        if (a > 0 && w > 0 && h > 0) { if (w > h * a) vw = Math.round(h * a); else vh = Math.round(w / a); }
        v.measure(MeasureSpec.makeMeasureSpec(vw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(vh, MeasureSpec.EXACTLY));
        v.layout((w - vw) / 2, (h - vh) / 2, (w - vw) / 2 + vw, (h - vh) / 2 + vh);
    }

    /** The picture's shape on screen; 0 = the whole view. */
    private float shape() {
        String m = prefs.getString("size", "app");
        if ("app".equals(m)) m = "1".equals(appMode) ? "fill" : "13".equals(appMode) ? "zoom" : "fit";
        if ("fill".equals(m) || "zoom".equals(m)) return 0;
        if ("16_9".equals(m)) return 16f / 9f;
        if ("4_3".equals(m)) return 4f / 3f;
        return ratio;
    }

    private void applySize() {
        String m = prefs.getString("size", "app");
        boolean zoom = "zoom".equals(m) || ("app".equals(m) && "13".equals(appMode));
        if (x != null) x.setVideoScalingMode(zoom ? C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING : C.VIDEO_SCALING_MODE_SCALE_TO_FIT);
        requestLayout();
    }

    // ------------------------------------------------------------------ props
    public void setSrc(String u) {
        if (u == null) u = "";
        if (u.equals(src)) return;
        src = u;
        endCycle(); formatErrors = 0; loadedSent = false; sawReady = false; ratio = 0; lastPos = 0; wantSeek = -1; stopFallback();
        still.setVisibility(GONE);
        if (u.length() == 0) { PhoneLive.link = null; if (x != null) { x.stop(); x.clearMediaItems(); } spinner.setVisibility(GONE); return; }
        current = this;
        WritableMap m = Arguments.createMap();
        m.putMap("src", Arguments.createMap());
        emit("onVideoLoadStart", m);
        open(u, C.TIME_UNSET);                  // the app shows its own spinner until onVideoLoad
    }
    public void setMode(String m) { appMode = m == null ? "3" : m; applySize(); }
    public void setRepeat(boolean b) { repeat = b; if (x != null) x.setRepeatMode(b ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF); }
    public void setPaused(boolean b) {
        paused = b;
        if (b) { MAIN.removeCallbacks(stallNote); MAIN.removeCallbacks(stall); if (cycle) endCycle(); }
        else {
            current = this;
            if (x != null && live && x.getPlaybackState() == Player.STATE_READY) x.seekToDefaultPosition();     // live: back to "now"
            else if (x != null && src.length() > 0 && mp == null && x.getPlaybackState() == Player.STATE_IDLE) open(src, live ? C.TIME_UNSET : lastPos);
        }
        applyPlay();
    }
    public void setMuted(boolean b) { muted = b; applyVolume(); }
    public void setVolume(float f) { volume = f; applyVolume(); }
    public void setRate(float f) { rate = f <= 0 ? 1f : f; if (x != null && PhoneLive.speed == 1f) x.setPlaybackParameters(new PlaybackParameters(rate)); }
    public void setInterval(float f) { interval = Math.max(200, Math.round(f)); }
    public void setBackground(boolean b) { background = b; }
    public void seek(long ms) {
        WritableMap m = Arguments.createMap();
        m.putDouble("currentTime", position() / 1000.0); m.putDouble("seekTime", ms / 1000.0);
        if (mp != null) { if (mpReady) mp.seekTo((int) ms); }
        else if (x != null && x.getPlaybackState() != Player.STATE_IDLE) x.seekTo(ms);
        else wantSeek = ms;
        emit("onVideoSeek", m);
    }
    private void applyVolume() { float v = muted ? 0f : volume; if (x != null) x.setVolume(v); if (mp != null) mp.setVolume(v, v); }
    private void applyPlay() {
        boolean on = !paused && hostOn && !released && !pausedLocked;
        if (x != null && mp == null) x.setPlayWhenReady(on);
        if (mp != null && mpReady) { if (on) mp.start(); else if (mp.isPlaying()) mp.pause(); }
        setKeepScreenOn(on && src.length() > 0);
        MAIN.removeCallbacks(tick);
        if (on) MAIN.postDelayed(tick, interval);
        pipState();
    }
    private long position() { try { return mp != null ? (mpReady ? mp.getCurrentPosition() : 0) : x != null ? x.getCurrentPosition() : 0; } catch (Throwable t) { return 0; } }

    private final Runnable tick = new Runnable() { public void run() {
        if (released || paused) return;
        MAIN.postDelayed(this, live ? Math.max(1000, interval) : interval);      // live TV has no time bar: once a second is enough
        if (cycle) return;
        boolean playing = mp != null ? mpReady : x != null && x.getPlaybackState() == Player.STATE_READY;
        if (!playing) return;
        long d = mp != null ? Math.max(0, mp.getDuration()) : live || x.getDuration() == C.TIME_UNSET ? 0 : x.getDuration();
        lastPos = position();
        WritableMap m = Arguments.createMap();
        m.putDouble("currentTime", lastPos / 1000.0);
        m.putDouble("playableDuration", (mp != null ? d : live ? 0 : x.getBufferedPosition()) / 1000.0);
        m.putDouble("seekableDuration", d / 1000.0);
        emit("onVideoProgress", m);
    } };

    private void emit(String name, WritableMap m) {
        try { if (!released) ((RCTEventEmitter) rc.getJSModule(RCTEventEmitter.class)).receiveEvent(getId(), name, m); } catch (Throwable t) { Log.w(TAG, "event " + name, t); }
    }

    // ------------------------------------------------------------------ Media3
    private void create() {
        if (x != null) return;
        Context app = getContext().getApplicationContext();
        ts = new DefaultTrackSelector(app);
        applyQuality();
        x = new ExoPlayer.Builder(app, new DefaultRenderersFactory(app).setEnableDecoderFallback(true)).setTrackSelector(ts).setLoadControl(new Load()).setLooper(Looper.getMainLooper()).setDetachSurfaceTimeoutMs(4000).build();
        x.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true);
        x.setHandleAudioBecomingNoisy(true);           // headphones unplugged: pause
        x.setWakeMode(C.WAKE_MODE_NONE);
        if (Build.VERSION.SDK_INT == 30) x.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF);      // Android 11 restarts its whole screen when a surface that just went away (small window) is told a frame rate
        x.setVideoSurfaceView(surface);
        x.addListener(listener);
        MAIN.postDelayed(second, 1000);
        setRepeat(repeat); setRate(rate); applyVolume(); applySize();
        Log.i(TAG, "phone player: Media3 1.11.1");
    }

    private boolean metered() {
        try { return ((ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE)).isActiveNetworkMetered(); } catch (Throwable t) { return false; }
    }

    /** auto: the best picture on Wi-Fi, adapts on mobile data; best: always the best; save: at most 720p. */
    private void applyQuality() {
        String q = prefs.getString("quality", "auto");
        DefaultTrackSelector.Parameters.Builder b = ts.buildUponParameters()
                .setExceedRendererCapabilitiesIfNecessary(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setForceHighestSupportedBitrate("best".equals(q) || ("auto".equals(q) && !metered()));
        if ("save".equals(q)) b.setMaxVideoSize(1280, 720); else b.clearVideoSizeConstraints();
        String lang = prefs.getString("audio", "");
        if (lang.length() > 0) b.setPreferredAudioLanguage(lang);
        String sub = prefs.getString("subs", "");
        b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, sub.length() == 0);
        if (sub.length() > 0) b.setPreferredTextLanguage(sub);
        ts.setParameters(b);
    }

    private void open(String url, long pos) {
        create();
        applyQuality();
        gen++;
        try {
            Context app = getContext().getApplicationContext();
            DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(8000).setReadTimeoutMs(10000);
            DefaultDataSource.Factory data = new DefaultDataSource.Factory(app, http);
            MediaItem item = MediaItem.fromUri(Uri.parse(url));
            String req; synchronized (LINKS) { req = LINKS.get(key(url)); }
            boolean hls = url.toLowerCase(Locale.ROOT).contains(".m3u8");
            if (!hls) PhoneLive.link = null;
            MediaSource s = hls ? PhoneLive.hls(app, url, req) : new ProgressiveMediaSource.Factory(data).createMediaSource(item);
            if (wantSeek >= 0) { pos = wantSeek; wantSeek = -1; }
            x.setPlaybackParameters(new PlaybackParameters(rate));
            if (pos == C.TIME_UNSET || pos <= 0) x.setMediaSource(s); else x.setMediaSource(s, pos);
            x.prepare();
            applyPlay();
        } catch (Throwable t) { Log.w(TAG, "phone player: can't open the stream", t); fallback(); }
    }

    private final Player.Listener listener = new PhoneEvents() {
        @Override public void onPlaybackStateChanged(int st) {
            if (released || mp != null) return;
            MAIN.removeCallbacks(stallNote); MAIN.removeCallbacks(stall);
            if (st == Player.STATE_READY) {
                if (PhoneLive.link != null) PhoneLive.link.played = true;
                live = x.isCurrentMediaItemLive();
                if (cycle) recovered(); else if (SystemClock.elapsedRealtime() > softUntil) note.setVisibility(GONE);
                sawReady = true; formatErrors = 0;
                spinner.setVisibility(GONE);
                MAIN.postDelayed(hideStill, 500);
                loaded();
            } else if (st == Player.STATE_BUFFERING) {
                if (loadedSent && !cycle) spinner.setVisibility(VISIBLE);
                if (sawReady && !cycle && !paused) { MAIN.postDelayed(stallNote, NOTE_MS); MAIN.postDelayed(stall, STALL_MS); MAIN.postDelayed(usedUp, 300); }
            } else if (st == Player.STATE_ENDED) {
                spinner.setVisibility(GONE);
                if (live || (cycle && live)) begin("stuck", 0); else emit("onVideoEnd", null);
            }
        }
        @Override public void onVideoSizeChanged(VideoSize v) {
            if (v.width <= 0 || v.height <= 0) return;
            ratio = v.width * v.pixelWidthHeightRatio / v.height;
            Log.i(TAG, "phone player: video " + v.width + "x" + v.height);
            requestLayout();
            pipState();
        }
        @Override public void onRenderedFirstFrame() { emit("onReadyForDisplay", Arguments.createMap()); }
        @Override public void onTracksChanged(Tracks t) {
            for (Tracks.Group g : t.getGroups()) for (int i = 0; i < g.length; i++) if (g.isTrackSelected(i)) {
                Format f = g.getTrackFormat(i);
                Log.i(TAG, "phone player: " + f.sampleMimeType + (f.width > 0 ? " " + f.width + "x" + f.height : "") + (f.bitrate > 0 ? " " + f.bitrate / 1000 + " kb/s" : "") + (f.language != null ? " " + f.language : ""));
            }
        }
        @Override public void onPlayerError(PlaybackException e) {
            int http = 0;
            for (Throwable c = e; c != null; c = c.getCause()) if (c instanceof HttpDataSource.InvalidResponseCodeException) http = ((HttpDataSource.InvalidResponseCodeException) c).responseCode;
            Log.w(TAG, "phone player: " + e.getErrorCodeName() + (http > 0 ? " HTTP " + http : ""));
            if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) { x.seekToDefaultPosition(); x.prepare(); return; }
            boolean empty = http == 0 && e.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED;      // the channel answers, but sends no programme
            if (empty) { if (!cycle) begin(sawReady ? "connection" : "empty", 0); return; }      // never a reason for Android's player
            boolean format = http == 0 && e.errorCode >= 3000 && e.errorCode < 6000;
            if (format && ++formatErrors >= 2) { fallback(); return; }
            if (cycle) { if (http > 0) code = http; return; }      // the next try is already planned
            begin(http > 0 ? "provider" : "connection", http);
        }
    };

    private void loaded() {
        if (loadedSent) return;
        loadedSent = true;
        long d = mp != null ? mp.getDuration() : x.getDuration();
        WritableMap m = Arguments.createMap(), n = Arguments.createMap();
        int w = mp != null ? mp.getVideoWidth() : x.getVideoSize().width, h = mp != null ? mp.getVideoHeight() : x.getVideoSize().height;
        n.putInt("width", w); n.putInt("height", h); n.putString("orientation", w >= h ? "landscape" : "portrait");
        m.putDouble("duration", live || d <= 0 || d == C.TIME_UNSET ? 0 : d / 1000.0);
        m.putDouble("currentTime", position() / 1000.0);
        m.putMap("naturalSize", n);
        for (String k : new String[] { "canPlayFastForward", "canPlaySlowForward", "canPlaySlowReverse", "canPlayReverse", "canStepBackward", "canStepForward" }) m.putBoolean(k, !live);
        emit("onVideoLoad", m);
    }

    // ------------------------------------------------------------------ reconnect: fresh link at once, then every 3 s for a minute
    private static final LinkedHashMap<String, String> LINKS = new LinkedHashMap<String, String>();
    static void remember(String url, String request) {
        if (url == null || request == null || url.length() == 0) return;
        synchronized (LINKS) { if (LINKS.size() > 60) LINKS.clear(); LINKS.put(key(url), request); }
    }
    private static String key(String u) { return u.split("#")[0].split("\\?")[0]; }

    private final Runnable stallNote = new Runnable() { public void run() { spinner.setVisibility(GONE); say("Semnal oprit, se a\u0219teapt\u0103\u2026\nNo signal, waiting\u2026"); } };
    /** The reserve is used up and the provider still refuses: say so at once. */
    private final Runnable usedUp = new Runnable() { public void run() {
        PhoneLive.Link l = PhoneLive.link;
        if (released || cycle || paused || x == null || l == null || !l.failing || l.twin != null || !l.played || x.getPlaybackState() != Player.STATE_BUFFERING) return;
        Log.i(TAG, "silent: the reserve is used up - frozen picture and message");
        MAIN.removeCallbacks(stallNote); MAIN.removeCallbacks(stall);
        begin(l.code > 0 ? "provider" : "connection", l.code);
    } };
    /** The SD channel plays in place of the HD one. first = from the opening on. */
    static void softer(final boolean first) { MAIN.post(new Runnable() { public void run() {
        final PhonePlayer p = current;
        if (p == null || p.released) return;
        p.say(first ? "Canalul HD nu r\u0103spunde acum. Redau varianta SD.\nThe HD channel does not answer now. Playing the SD version."
                : "Imagine SD p\u00e2n\u0103 revine canalul HD.\nSD picture until the HD channel is back.");
        MAIN.postDelayed(new Runnable() { public void run() { if (!p.cycle) p.note.setVisibility(GONE); } }, 4000);
        p.softUntil = SystemClock.elapsedRealtime() + 4000;
    } }); }
    private long softUntil;
    /** Once a second while something plays: the reserve, and a picture that stands still. */
    private final Runnable second = new Runnable() { public void run() {
        if (released || x == null) return;
        MAIN.removeCallbacks(this); MAIN.postDelayed(this, 1000);
        pipState();
        PhoneService.refresh(PhonePlayer.this);
        boolean on = !paused && hostOn && !pausedLocked && !cycle && mp == null && live && x.getPlaybackState() == Player.STATE_READY;
        try {
            if (on) PhoneLive.reserve(x);
            if (PhoneLive.stands(x, on)) begin("stuck", 0);
        } catch (Throwable t) { }
    } };
    private final Runnable stall = new Runnable() { public void run() { if (!cycle && !paused && !released) begin("stuck", 0); } };
    private final Runnable hideStill = new Runnable() { public void run() { still.setVisibility(GONE); still.setImageBitmap(null); } };
    private final Runnable attempt = new Runnable() { public void run() { tryNow(); } };

    private void begin(String why, int c) {
        if (released || paused || pausedLocked || !hostOn || src.length() == 0) return;
        empty = "empty".equals(why);
        cycle = true; tries = 0; t0 = SystemClock.elapsedRealtime(); code = c;
        Log.i(TAG, "reconnect: " + why + (c > 0 ? " HTTP " + c : "") + (empty ? " - again every 10 s, 6 times" : " - fresh link now, then every 3 s for 60 s"));
        spinner.setVisibility(GONE);            // the message takes its place
        if (sawReady) keepPicture();
        MAIN.removeCallbacks(attempt);
        if (empty) { t0 += 10000; countdown(10); MAIN.postDelayed(attempt, 10000); return; }
        MAIN.postDelayed(attempt, sawReady ? 60 : 0);
    }
    private void countdown(final int n) {
        if (!cycle || !empty || released) return;
        say("Canalul nu transmite acum.\nThis channel is not broadcasting now.\n" + (tries + 1) + "/6 \u00b7 " + n + " s");
        if (n > 1) MAIN.postDelayed(new Runnable() { public void run() { countdown(n - 1); } }, 1000);
    }

    private void tryNow() {
        if (!cycle || released) return;
        if (empty ? tries >= 6 : SystemClock.elapsedRealtime() - t0 > MAX_MS) {
            cycle = false;
            spinner.setVisibility(GONE);
            say("Canalul nu r\u0103spunde. \u00cencearc\u0103 din nou sau alege alt canal.\nThe channel does not answer. Try again or choose another one.");
            WritableMap m = Arguments.createMap(), e = Arguments.createMap();
            e.putInt("what", code); e.putInt("extra", 0); m.putMap("error", e);
            emit("onVideoError", m);
            return;
        }
        tries++;
        String c = code > 0 ? " (" + code + ")" : "";
        if (empty) { if (tries < 6) countdown(10); else say("Canalul nu transmite acum.\nThis channel is not broadcasting now."); }
        else say("Semnal \u00eentrerupt" + c + " \u00b7 Stream stopped" + c + "\nReconectare \u00b7 Reconnecting " + tries + "/20");
        MAIN.postDelayed(attempt, empty ? 10000 : EVERY_MS);
        final int g = ++gen;
        final String old = src, req;
        synchronized (LINKS) { req = LINKS.get(key(old)); }
        final long pos = live || !sawReady ? C.TIME_UNSET : lastPos;
        if (req == null) { open(old, pos); return; }
        new Thread("dinbox-link") { public void run() {
            final String fresh = PhoneLive.fresh(req);
            MAIN.post(new Runnable() { public void run() {
                if (!cycle || released || g != gen || !old.equals(src)) return;
                if (fresh != null) { remember(fresh, req); Log.i(TAG, "reconnect: try " + tries + ", fresh link" + (fresh.equals(old) ? " (the same)" : "")); }
                open(fresh != null ? fresh : old, pos);
            } });
        } }.start();
    }

    private void recovered() {
        Log.i(TAG, "reconnect: playing again after " + (SystemClock.elapsedRealtime() - t0) / 1000 + " s, " + tries + " tries");
        endCycle();
        say("Transmisia a revenit / The stream is back");
        MAIN.postDelayed(new Runnable() { public void run() { if (!cycle) note.setVisibility(GONE); } }, 1800);
    }
    private void endCycle() { cycle = false; MAIN.removeCallbacks(attempt); note.setVisibility(GONE); }
    private void say(String s) { note.setText(s); note.setVisibility(VISIBLE); requestLayout(); }

    /** The last picture stays on screen while the stream comes back. */
    private void keepPicture() {
        if (Build.VERSION.SDK_INT < 24 || surface.getWidth() <= 0 || still.getVisibility() == VISIBLE || pip != null) return;
        try {
            MAIN.removeCallbacks(hideStill);
            float k = Math.min(1f, 1280f / surface.getWidth());
            final Bitmap b = Bitmap.createBitmap(Math.max(1, (int) (surface.getWidth() * k)), Math.max(1, (int) (surface.getHeight() * k)), Bitmap.Config.ARGB_8888);
            PixelCopy.request(surface, b, new PixelCopy.OnPixelCopyFinishedListener() { public void onPixelCopyFinished(int r) {
                if (r == 0 && cycle && !released) { still.setImageBitmap(b); still.setVisibility(VISIBLE); requestLayout(); }
            } }, MAIN);
        } catch (Throwable t) { Log.i(TAG, "reconnect: picture not kept (" + t + ")"); }
    }

    // ------------------------------------------------------------------ fallback: Android's own player
    private void fallback() {
        if (mp != null || released || src.length() == 0) return;
        Log.i(TAG, "phone player: Media3 can't play this stream, trying Android's player");
        endCycle();
        if (x != null) { x.stop(); x.clearVideoSurface(); }
        try {
            mp = new android.media.MediaPlayer(); mpReady = false;
            mp.setDataSource(getContext().getApplicationContext(), Uri.parse(src));
            SurfaceHolder h = surface.getHolder();
            if (h.getSurface() != null && h.getSurface().isValid()) mp.setDisplay(h);
            h.addCallback(mpSurface);
            mp.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() { public void onPrepared(android.media.MediaPlayer p) {
                if (p != mp) return;
                mpReady = true; live = p.getDuration() <= 0;
                if (p.getVideoHeight() > 0) ratio = (float) p.getVideoWidth() / p.getVideoHeight();
                spinner.setVisibility(GONE); applyVolume(); applyPlay(); requestLayout(); loaded();
            } });
            mp.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() { public void onCompletion(android.media.MediaPlayer p) { emit("onVideoEnd", null); } });
            mp.setOnErrorListener(new android.media.MediaPlayer.OnErrorListener() { public boolean onError(android.media.MediaPlayer p, int w, int e) {
                stopFallback(); spinner.setVisibility(GONE);
                say("Acest canal nu poate fi redat pe telefon.\nThis channel can't be played on this phone.");
                WritableMap m = Arguments.createMap(), q = Arguments.createMap();
                q.putInt("what", w); q.putInt("extra", e); m.putMap("error", q);
                emit("onVideoError", m);
                return true;
            } });
            mp.prepareAsync();
        } catch (Throwable t) { Log.w(TAG, "phone player: fallback failed", t); stopFallback(); spinner.setVisibility(GONE); }
    }
    private final SurfaceHolder.Callback mpSurface = new SurfaceHolder.Callback() {
        public void surfaceCreated(SurfaceHolder h) { try { if (mp != null) mp.setDisplay(h); } catch (Throwable t) { } }
        public void surfaceChanged(SurfaceHolder h, int f, int w, int e) { }
        public void surfaceDestroyed(SurfaceHolder h) { try { if (mp != null) mp.setDisplay(null); } catch (Throwable t) { } }
    };
    private void stopFallback() {
        if (mp == null) return;
        surface.getHolder().removeCallback(mpSurface);
        try { mp.release(); } catch (Throwable t) { }
        mp = null; mpReady = false;
        if (x != null) x.setVideoSurfaceView(surface);
    }

    // ------------------------------------------------------------------ the gear menu
    static void openMenu() { MAIN.post(new Runnable() { public void run() { if (current != null && !current.released) current.menu(); } }); }

    private Activity act() { return rc.getCurrentActivity(); }
    private interface Pick { void on(int i); }
    private void list(String title, final ArrayList<String> items, int checked, final Pick p) {
        Activity a = act();
        if (a == null || a.isFinishing()) return;
        AlertDialog.Builder b = new AlertDialog.Builder(a, 4).setTitle(title);
        DialogInterface.OnClickListener l = new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { d.dismiss(); p.on(i); } };
        String[] s = items.toArray(new String[0]);
        if (checked >= -1) b.setSingleChoiceItems(s, checked, l); else b.setItems(s, l);
        b.show();
    }
    private void menu() {
        ArrayList<String> m = new ArrayList<String>();
        m.add("Sunet / Audio"); m.add("Subtitr\u0103ri / Subtitles"); m.add("Calitate / Quality"); m.add("Imagine / Picture size");
        final boolean lock = prefs.getBoolean("locked", true);
        m.add("Sunet cu ecranul blocat: " + (lock ? "da" : "nu") + " / Sound when locked: " + (lock ? "yes" : "no"));
        if (canPip()) m.add("Fereastr\u0103 mic\u0103 / Small window");
        list("Dinbox Reborn " + PhoneModule.version(getContext()), m, -2, new Pick() { public void on(int i) {
            if (i == 0) tracks(C.TRACK_TYPE_AUDIO); else if (i == 1) tracks(C.TRACK_TYPE_TEXT); else if (i == 2) quality(); else if (i == 3) size(); else if (i == 4) prefs.edit().putBoolean("locked", !lock).apply(); else enterPip();
        } });
    }
    private void tracks(final int type) {
        final ArrayList<String> names = new ArrayList<String>();
        final ArrayList<TrackGroup> gs = new ArrayList<TrackGroup>();
        final ArrayList<Integer> is = new ArrayList<Integer>();
        int sel = -1;
        final boolean text = type == C.TRACK_TYPE_TEXT;
        if (text) { names.add("F\u0103r\u0103 / Off"); gs.add(null); is.add(0); sel = 0; }
        if (x != null && mp == null) for (Tracks.Group g : x.getCurrentTracks().getGroups()) {
            if (g.getType() != type) continue;
            for (int i = 0; i < g.length; i++) {
                Format f = g.getTrackFormat(i);
                String l = f.language == null || "und".equals(f.language) ? "" : new Locale(f.language).getDisplayLanguage();
                String n = (f.label != null ? f.label : "") + (l.length() > 0 && (f.label == null || !f.label.equalsIgnoreCase(l)) ? (f.label != null ? " \u00b7 " : "") + l : "");
                if (n.length() == 0) n = (text ? "Subtitrare / Subtitle " : "Pista / Track ") + (names.size() + (text ? 0 : 1));
                if (!text && f.channelCount > 2) n += " \u00b7 " + (f.channelCount == 6 ? "5.1" : f.channelCount + " ch");
                if (g.isTrackSelected(i)) sel = names.size();
                names.add(n); gs.add(g.getMediaTrackGroup()); is.add(i);
            }
        }
        if (names.isEmpty()) names.add("O singur\u0103 pist\u0103 / Only one track");
        list(text ? "Subtitr\u0103ri / Subtitles" : "Sunet / Audio", names, sel, new Pick() { public void on(int i) {
            if (i >= gs.size() || ts == null) return;
            TrackGroup g = gs.get(i);
            String lang = g == null ? "" : g.getFormat(is.get(i)).language;
            prefs.edit().putString(text ? "subs" : "audio", g != null && text && (lang == null || lang.length() == 0) ? "und" : lang == null ? "" : lang).apply();
            DefaultTrackSelector.Parameters.Builder b = ts.buildUponParameters().clearOverridesOfType(type).setTrackTypeDisabled(type, g == null);
            if (g != null) b.addOverride(new TrackSelectionOverride(g, is.get(i)));
            ts.setParameters(b);
        } });
    }
    private void choice(String title, final String pref, final String[] keys, String[] names, String def, final Runnable then) {
        ArrayList<String> n = new ArrayList<String>();
        int sel = 0;
        for (int i = 0; i < keys.length; i++) { n.add(names[i]); if (keys[i].equals(prefs.getString(pref, def))) sel = i; }
        list(title, n, sel, new Pick() { public void on(int i) { prefs.edit().putString(pref, keys[i]).apply(); then.run(); } });
    }
    private void quality() {
        choice("Calitate / Quality", "quality", new String[] { "auto", "best", "save" }, new String[] { "Automat: maxim\u0103 pe Wi-Fi / Auto: best on Wi-Fi",
                "Mereu maxim\u0103 / Always the best", "Economie de date / Data saver (720p)" }, "auto", new Runnable() { public void run() { if (ts != null) applyQuality(); } });
    }
    private void size() {
        choice("Imagine / Picture size", "size", new String[] { "app", "zoom", "fill", "16_9", "4_3" }, new String[] { "Normal\u0103 / Normal", "Umple ecranul (taie marginile) / Fill the screen (crops)",
                "\u00centinde / Stretch", "16:9", "4:3" }, "app", new Runnable() { public void run() { applySize(); } });
    }

    // ------------------------------------------------------------------ picture in picture
    private boolean canPip() {
        return Build.VERSION.SDK_INT >= 26 && getContext().getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) && act() != null;
    }
    private PictureInPictureParams pipParams() {
        return new PictureInPictureParams.Builder().setAspectRatio(pipRatio()).build();
    }
    private String pipSent;
    /** Android 12 and newer opens the small window by itself, however the app is left (Home, the app switcher, another app). It must know
     *  beforehand whether a video plays, its shape and its place, so this is called whenever one of them may have changed. */
    private void pipState() {
        if (Build.VERSION.SDK_INT < 26 || current != this) return;
        try {
            if (!canPip()) return;
            boolean auto = Build.VERSION.SDK_INT >= 31 && !released && !paused && x != null && sawReady && isShown();
            if (!auto && pip == null && pipSent == null) return;
            android.graphics.Rect at = new android.graphics.Rect();
            boolean seen = pip == null && surface.getGlobalVisibleRect(at);
            String now = auto + " " + ratio + (seen ? " " + at : "");
            if (now.equals(pipSent)) return;
            PictureInPictureParams.Builder b = new PictureInPictureParams.Builder().setAspectRatio(pipRatio());
            if (seen) b.setSourceRectHint(at);
            if (Build.VERSION.SDK_INT >= 31) PictureInPictureParams.Builder.class.getMethod("setAutoEnterEnabled", boolean.class).invoke(b, auto);
            act().setPictureInPictureParams(b.build());
            if (pipSent == null || pipSent.startsWith("true") != auto) Log.i(TAG, "small window: " + (auto ? "opens by itself when the app is left" : "not by itself"));
            pipSent = now;
        } catch (Throwable t) { pipSent = null; }
    }
    private Rational pipRatio() { return new Rational(Math.round((ratio > 0 ? Math.max(0.45f, Math.min(2.35f, ratio)) : 16f / 9f) * 1000), 1000); }
    private void enterPip() {
        try { Activity a = act(); if (a != null) a.enterPictureInPictureMode(pipParams()); } catch (Throwable t) { Log.w(TAG, "small window failed", t); }
    }
    /** MainActivity.onUserLeaveHint: Home or another app while a video plays. */
    public static void leaving(Activity a) {
        PhonePlayer p = current;
        if (p == null || p.released || p.paused || p.x == null || !p.sawReady || !p.isShown() || !p.canPip() || p.act() != a) return;
        if (Build.VERSION.SDK_INT >= 31 && p.pipSent != null && p.pipSent.startsWith("true")) return;      // Android does it itself
        p.enterPip();
    }
    /** MainActivity.onPictureInPictureModeChanged: only the video in the small window. */
    public static void pipChanged(final Activity a, boolean on) {
        MAIN.removeCallbacks(bigAgain);
        if (on) smallOn = true; else { smallOf = new java.lang.ref.WeakReference<Activity>(a); MAIN.postDelayed(bigAgain, 1000); }
        final PhonePlayer p = current;
        if (p == null || p.released) return;
        if (on && p.pip == null) {
            p.pip = new FrameLayout(a);
            p.pip.setBackgroundColor(0xff000000);
            p.removeView(p.surface);
            p.pip.addView(p.surface, new FrameLayout.LayoutParams(-1, -1));
            ((ViewGroup) a.getWindow().getDecorView()).addView(p.pip, new ViewGroup.LayoutParams(-1, -1));
        } else if (!on && p.pip != null) {
            p.pip.removeView(p.surface);
            ((ViewGroup) a.getWindow().getDecorView()).removeView(p.pip);
            p.pip = null;
            p.addView(p.surface, 0);
            p.requestLayout();
            MAIN.postDelayed(new Runnable() { public void run() { if (!shown && !p.locked) p.hidden(); } }, 700);   // the window was closed
        }
        Log.i(TAG, "small window " + (on ? "on" : "off"));
    }

    private static volatile boolean smallOn;
    private static java.lang.ref.WeakReference<Activity> smallOf;
    /** The app's screens don't hear about the small window's size (ReactRootView asks here): their lists would stay that narrow afterwards. */
    public static boolean small() {
        if (smallOn) return true;
        try {
            PhonePlayer p = current; Activity a = p == null ? null : p.act();
            if (a == null && lastOf != null) a = lastOf.get();
            if (a == null || Build.VERSION.SDK_INT < 26) return false;
            if (a.isInPictureInPictureMode()) return true;
            // Android may still report the small window's size later (seen after unlocking), and a list that heard it once stays narrow:
            // only the size the window really has on the screen counts, and a small one outside split screen is never passed on
            View d = a.getWindow().getDecorView();
            int w = d.getWidth(), h = d.getHeight();
            if (w <= 0 || h <= 0) return true;
            android.util.DisplayMetrics real = new android.util.DisplayMetrics();
            a.getWindowManager().getDefaultDisplay().getRealMetrics(real);
            if (w < real.widthPixels * 0.7f && !a.isInMultiWindowMode()) return true;
            android.util.DisplayMetrics now = com.facebook.react.uimanager.DisplayMetricsHolder.getWindowDisplayMetrics(), own = a.getResources().getDisplayMetrics();
            boolean fits = Math.abs(own.widthPixels - w) < w / 4;            // bars and cut-outs make small differences
            int ww = fits ? own.widthPixels : w, hh = fits ? own.heightPixels : h;
            if (now.widthPixels != ww || now.heightPixels != hh) {
                Log.i(TAG, "size: " + now.widthPixels + "x" + now.heightPixels + " is " + ww + "x" + hh + (fits ? "" : " (the window's own: Android said " + own.widthPixels + "x" + own.heightPixels + ")"));
                android.util.DisplayMetrics c = new android.util.DisplayMetrics(); c.setTo(own); c.widthPixels = ww; c.heightPixels = hh;
                com.facebook.react.uimanager.DisplayMetricsHolder.setWindowDisplayMetrics(c);
            }
        } catch (Throwable t) { }
        return false;
    }
    private static java.lang.ref.WeakReference<Activity> lastOf;
    private static final Runnable bigAgain = new Runnable() { public void run() {
        smallOn = false;
        Activity a = smallOf == null ? null : smallOf.get();
        if (a == null || a.isFinishing()) return;
        bars(a); turned(a); a.getWindow().getDecorView().requestLayout();      // tells the screens the size now, if the phone was turned meanwhile
    } };

    private static int told, turnTries; private static boolean settled;
    private static java.lang.ref.WeakReference<Activity> turnOf;
    private static final Runnable turnAgain = new Runnable() { public void run() { Activity a = turnOf.get(); if (a != null && !a.isFinishing()) turned(a); } };
    private static void again(Activity a) { turnOf = new java.lang.ref.WeakReference<Activity>(a); MAIN.removeCallbacks(turnAgain); MAIN.postDelayed(turnAgain, 200); }
    /** MainActivity.onConfigurationChanged and every return to the app: the pages hear at once how the phone is held. The original sent it as a
     *  broadcast, which was lost when the phone was turned while the small window was up: the page stayed full screen, without its list. */
    public static void turned(Activity a) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && a.isInPictureInPictureMode()) return;      // the small window is not a landscape phone
            final int o = a.getResources().getConfiguration().orientation;
            if (o == told) { turnTries = 0; settled = false; return; }
            if (told == 0 && o == 1) { told = o; return; }
            View d = a.getWindow().getDecorView();              // first the window has its new size (5 s at most), then the pages hear of it
            if ((d.getWidth() > d.getHeight()) != (o == 2) && turnTries < 25) { turnTries++; again(a); return; }
            if (!settled) { settled = true; again(a); return; }      // the pages' own size follows a moment later
            turnTries = 0; settled = false;
            com.facebook.react.bridge.ReactContext c = ((com.facebook.react.ReactApplication) a.getApplication()).getReactNativeHost().getReactInstanceManager().getCurrentReactContext();
            if (c == null || !c.hasActiveCatalystInstance()) return;
            WritableMap m = Arguments.createMap(); m.putString("orientation", o == 2 ? "LANDSCAPE" : "PORTRAIT");
            c.getJSModule(com.facebook.react.modules.core.DeviceEventManagerModule.RCTDeviceEventEmitter.class).emit("orientationDidChange", m);
            told = o;
            Log.i(TAG, "turned: " + (o == 2 ? "landscape" : "portrait"));
        } catch (Throwable t) { Log.w(TAG, "turned", t); }
    }

    private static java.lang.ref.WeakReference<Activity> barsOf;
    /** Android 11 leaves the buttons see-through after turning the phone back, although it calls them visible: show them once more. */
    private static final Runnable barsAgain = new Runnable() { public void run() {
        try {
            Activity a = barsOf.get();
            if (a == null || a.isFinishing() || a.isInPictureInPictureMode() || a.getResources().getConfiguration().orientation == 2) return;
            android.view.WindowInsetsController c = a.getWindow().getInsetsController();
            if (c != null) { c.hide(android.view.WindowInsets.Type.navigationBars()); c.show(android.view.WindowInsets.Type.navigationBars()); }
        } catch (Throwable t) { }
    } };

    /** Portrait: Android's status bar and buttons stay visible. Landscape: only the picture (swipe from an edge for the bars). */
    public static void bars(Activity a) {
        try {
            boolean land = a.getResources().getConfiguration().orientation == 2;
            if (Build.VERSION.SDK_INT >= 26 && a.isInPictureInPictureMode()) return;      // the small window is not a landscape phone
            View d = a.getWindow().getDecorView();
            if (Build.VERSION.SDK_INT >= 30) {              // the old flags leave the buttons hidden after turning the phone back
                android.view.WindowInsetsController c = a.getWindow().getInsetsController();
                if (land) a.getWindow().addFlags(1024); else a.getWindow().clearFlags(1024);
                if (c != null) {
                    int t = android.view.WindowInsets.Type.systemBars();
                    if (land) { c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); c.hide(t); } else c.show(t);
                    MAIN.removeCallbacks(barsAgain);
                    if (!land && Build.VERSION.SDK_INT == 30) { barsOf = new java.lang.ref.WeakReference<Activity>(a); MAIN.postDelayed(barsAgain, 1200); }
                    return;
                }
            }
            if (land) a.getWindow().addFlags(1024); else a.getWindow().clearFlags(1024);
            int bits = View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            d.setSystemUiVisibility(land ? d.getSystemUiVisibility() | bits : d.getSystemUiVisibility() & ~bits);
        } catch (Throwable t) { Log.w(TAG, "bars", t); }
    }

    // ------------------------------------------------------------------ life of the app
    // Android pauses the app as soon as the app switcher opens or something small covers it, so a pause is no reason to stop. The
    // video stops when the app is out of sight: left without a small window, the small window closed, or the screen off.
    private static final java.util.ArrayList<PhonePlayer> ALIVE = new java.util.ArrayList<PhonePlayer>();
    private static boolean watching, shown = true;
    private static void watch(android.content.Context c) {
        if (watching || !(c instanceof android.app.Application)) return;
        watching = true;
        ((android.app.Application) c).registerActivityLifecycleCallbacks(new android.app.Application.ActivityLifecycleCallbacks() {
            private boolean ours(Activity a) { return a instanceof com.facebook.react.ReactActivity; }
            public void onActivityStarted(Activity a) { if (!ours(a)) return; shown = true; lastOf = new java.lang.ref.WeakReference<Activity>(a); for (PhonePlayer p : new java.util.ArrayList<PhonePlayer>(ALIVE)) p.visible(); }
            public void onActivityStopped(Activity a) { if (!ours(a)) return; shown = false; for (PhonePlayer p : new java.util.ArrayList<PhonePlayer>(ALIVE)) if (!p.playsLocked(a)) p.hidden(); }
            public void onActivityCreated(Activity a, android.os.Bundle b) { }
            public void onActivityResumed(Activity a) { if (ours(a) && Build.VERSION.SDK_INT >= 26) { smallOf = new java.lang.ref.WeakReference<Activity>(a); MAIN.removeCallbacks(bigAgain); MAIN.postDelayed(bigAgain, 1000); } }
            public void onActivityPaused(Activity a) { if (ours(a)) lastOf = new java.lang.ref.WeakReference<Activity>(a); if (ours(a) && !a.isFinishing()) covered(a, "paused"); }
            public void onActivitySaveInstanceState(Activity a, android.os.Bundle b) { }
            public void onActivityDestroyed(Activity a) { }
        });
        if (Build.VERSION.SDK_INT >= 26) try {
            c.registerReceiver(new android.content.BroadcastReceiver() { public void onReceive(android.content.Context k, android.content.Intent i) {
                PhonePlayer p = current;
                if (p != null && "recentapps".equals(i.getStringExtra("reason"))) covered(p.act(), "app switcher");
            } }, new android.content.IntentFilter("android.intent.action.CLOSE_SYSTEM_DIALOGS"));
        } catch (Throwable t) { }
    }
    /** The app switcher opens (Android announces it; some phones only pause the app): straight into the small window, the video plays on.
     *  Not when the screen goes off, and not in split screen, where the video stays visible. */
    private static void covered(Activity a, String why) {
        PhonePlayer p = current;
        if (Build.VERSION.SDK_INT < 26 || a == null || p == null || p.released || p.paused || p.x == null || !p.sawReady || !p.hostOn || !p.isShown() || !p.canPip() || p.act() != a) return;
        if (a.isInPictureInPictureMode() || a.isInMultiWindowMode() || !((android.os.PowerManager) a.getSystemService("power")).isInteractive()) return;
        Log.i(TAG, "small window: " + why);
        p.enterPip();
    }
    // ---- the phone is locked: the sound goes on (PhoneService), the picture is back after unlocking
    private boolean locked, pausedLocked;
    private boolean playsLocked(Activity a) {
        if (this != current || released || paused || !hostOn || x == null || !sawReady || !prefs.getBoolean("locked", true)) return false;
        boolean off = !((android.os.PowerManager) a.getSystemService("power")).isInteractive() || ((android.app.KeyguardManager) a.getSystemService("keyguard")).isKeyguardLocked();
        if (!off || !PhoneService.start(a.getApplicationContext(), this)) return false;
        locked = true;
        Log.i(TAG, "locked: the sound plays on");
        return true;
    }
    boolean playsNow() { return hostOn && !paused && !pausedLocked && !released && (mp != null || x != null && x.getPlayWhenReady()); }
    String title() { String q; synchronized (LINKS) { q = LINKS.get(key(src)); } return PhoneLive.name(q); }
    void pauseLocked(boolean b) {
        if (!locked || released) return;
        pausedLocked = b;
        if (b) { MAIN.removeCallbacks(stall); MAIN.removeCallbacks(stallNote); if (cycle) endCycle(); }
        else wake();
        applyPlay();
    }
    void endLocked() { if (locked) { locked = false; if (!shown) hidden(); } }
    /** After a pause: live goes back to "now", a stopped player opens again. */
    private void wake() {
        if (paused || x == null || mp != null || src.length() == 0) return;
        if (x.getPlaybackState() == Player.STATE_IDLE) open(src, live ? C.TIME_UNSET : lastPos);
        else if (live) x.seekToDefaultPosition();
    }
    private void visible() {
        if (locked) {
            locked = false; PhoneService.later();
            if (pausedLocked || x != null && !x.getPlayWhenReady()) { pausedLocked = false; wake(); applyPlay(); }
        }
        if (hostOn || released) return;
        hostOn = true; MAIN.removeCallbacks(letGo);
        wake();
        applyPlay();
    }
    private void hidden() {
        if (background || released || !hostOn) return;
        hostOn = false; pausedLocked = false;
        MAIN.removeCallbacks(stall); MAIN.removeCallbacks(stallNote);
        if (cycle) endCycle();
        applyPlay();
        Log.i(TAG, "phone player: out of sight, stopped");
        MAIN.removeCallbacks(letGo); MAIN.postDelayed(letGo, 30000);
    }
    /** Stopped and out of sight for 30 s: no more loading, the provider's connection is free; coming back opens the stream again. */
    private final Runnable letGo = new Runnable() { public void run() {
        if (released || hostOn || x == null || mp != null || x.getPlaybackState() == Player.STATE_IDLE) return;
        if (!live) lastPos = x.getCurrentPosition();
        x.stop();
        Log.i(TAG, "phone player: stream let go");
    } };
    public void onHostResume() { visible(); }
    public void onHostPause() { if (!watching) hidden(); }
    public void onHostDestroy() { release(); }

    public void release() {
        if (released) return;
        endCycle();
        released = true;
        ALIVE.remove(this); pipState(); PhoneService.stop(this);
        setKeepScreenOn(false);
        MAIN.removeCallbacks(letGo); MAIN.removeCallbacks(tick); MAIN.removeCallbacks(stall); MAIN.removeCallbacks(stallNote); MAIN.removeCallbacks(hideStill); MAIN.removeCallbacks(second); MAIN.removeCallbacks(usedUp);
        stopFallback();
        if (pip != null && pip.getParent() != null) { ((ViewGroup) pip.getParent()).removeView(pip); pip = null; }
        if (x != null) { x.release(); x = null; }
        rc.removeLifecycleEventListener(this);
        if (current == this) current = null;
    }
}
