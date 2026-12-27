package dinboxfix;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.TransferListener;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * fix13 on the phone (the TV build's Fix13, without the TV parts): the provider's interruptions stay hidden.
 *  - The SD channel stands in: when the provider refuses an HD channel's list, the same channel in SD goes on inside
 *    the same player (ListBridge); HD rests for 35 s and is then asked again. Also when the channel is opened.
 *  - Channels without an SD version play slightly slower until they have a reserve (4K and sport 3 %, the others 1 %).
 *  - A fresh link is fetched behind the playing picture as long as there are seconds in reserve.
 * The links are asked with the app's own last request (PhoneModule.link); the SD channel's with its number in it.
 */
final class PhoneLive {
    static final String TAG = "DinboxFix";
    static final int RESERVE_MS = 22000;            // how far behind live a channel starts (the provider keeps 24 s)
    static SharedPreferences prefs;
    static void log(String s) { Log.i(TAG, s); }
    static volatile Link link;                      // what plays now

    static MediaSource hls(Context c, String url, String request) {
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(5000).setReadTimeoutMs(6000);
        DefaultHttpDataSource.Factory calm = new DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(8000).setReadTimeoutMs(10000);
        Link l = new Link(url, request, new DefaultDataSource.Factory(c, http), new DefaultDataSource.Factory(c, calm));
        link = l;
        int[] k = kind(request);
        sport = k[1] == 1; twins = k[0] > 0; resNo = 0; speed = 1f; uhd = false; goal = fullWas = full();
        MediaItem item = new MediaItem.Builder().setUri(url).setLiveConfiguration(new MediaItem.LiveConfiguration.Builder()
                .setTargetOffsetMs(RESERVE_MS).setMinPlaybackSpeed(1f).setMaxPlaybackSpeed(1f).build()).build();
        return new HlsMediaSource.Factory(l).setAllowChunklessPreparation(true).setLoadErrorHandlingPolicy(new Patience(l)).createMediaSource(item);
    }

    // ---------------------------------------------------------------- the provider's channels (from dfx.js)
    private static final HashMap<Integer, int[]> KIND = new HashMap<Integer, int[]>();      // channel -> { its SD channel, sport }
    private static final HashMap<Integer, String> NAME = new HashMap<Integer, String>();
    static String name(String request) { String n; synchronized (KIND) { n = NAME.get(cid(request)); } return n == null ? "" : n; }
    static void channels(String json) {
        try {
            JSONArray a = new JSONArray(json); HashMap<Integer, int[]> m = new HashMap<Integer, int[]>(); HashMap<Integer, String> names = new HashMap<Integer, String>(); int n = 0;
            for (int i = 0; i < a.length(); i++) { JSONArray c = a.getJSONArray(i); m.put(c.getInt(0), new int[] { c.getInt(1), c.getInt(2) }); if (c.getInt(1) > 0) n++; names.put(c.getInt(0), c.optString(3)); }
            synchronized (KIND) { KIND.clear(); KIND.putAll(m); NAME.clear(); NAME.putAll(names); }
            log("channels: " + n + " HD channels have an SD version that can stand in, " + m.size() + " known");
        } catch (Throwable t) { Log.w(TAG, "channels", t); }
    }
    static int cid(String request) {
        if (request == null || !request.contains("/channel/url/")) return 0;            // a recording or a film
        try { return Integer.parseInt(Uri.parse(request).getQueryParameter("cid")); } catch (Throwable t) { return 0; }
    }
    static int[] kind(String request) { int[] k; synchronized (KIND) { k = KIND.get(cid(request)); } return k != null ? k : new int[] { 0, 0 }; }
    /** The same request for the SD channel; null = there is none. */
    static String sdRequest(String request) {
        int sd = kind(request)[0];
        return sd <= 0 ? null : request.replaceAll("([?&]cid=)\\d+", "$1" + sd);
    }
    /** Asks the provider for a link again. */
    static String fresh(String request) {
        if (request == null) return null;
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(request).openConnection();
            h.setConnectTimeout(3000); h.setReadTimeout(3000); h.setUseCaches(false);
            InputStream in = h.getInputStream();
            ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0 && o.size() < 200000; ) o.write(b, 0, n);
            JSONObject j = new JSONObject(o.toString("UTF-8"));
            String u = j.optString("uri", "");
            if (!u.startsWith("http")) { log("fresh link: none, answer " + j.optInt("error")); return null; }
            return u;
        } catch (Throwable t) { log("fresh link: no answer (" + t.getClass().getSimpleName() + ")"); return null; }
        finally { if (h != null) h.disconnect(); }
    }

    // ---------------------------------------------------------------- the player's requests
    /** While a channel that has played still has seconds in reserve, keep asking for its list (once a second). */
    static final class Patience extends DefaultLoadErrorHandlingPolicy {
        final Link l;
        Patience(Link l) { this.l = l; }
        @Override public int getMinimumLoadableRetryCount(int type) { return l.played ? (type == C.DATA_TYPE_MANIFEST ? 60 : 8) : super.getMinimumLoadableRetryCount(type); }
        @Override public long getRetryDelayMsFor(LoadErrorHandlingPolicy.LoadErrorInfo e) {
            long d = super.getRetryDelayMsFor(e);
            return d == C.TIME_UNSET || !l.played ? d : Math.min(d, 1000);
        }
    }

    static final class Link implements DataSource.Factory {
        final String master;
        final DataSource.Factory base, calm;               // calm: films, recordings, and what hasn't played yet (a film server may need 8 s to answer)
        volatile boolean played, failing, live, multi, direct;    // multi: several lists (qualities or sound): left as they are; direct: opened with the SD channel
        volatile String first; final String req;
        volatile long goodAt;                              // its last good list; 0 = none yet
        final ListBridge bridge = new ListBridge();
        volatile String inner, swapped;                    // the inner list's new address after a recovery
        volatile int code, tries, swaps, lastHttp = 200;
        volatile long since, asked, quiet;                 // quiet: until then the provider is not asked
        volatile String twin; volatile long twinAt, hdAt; volatile int rests; volatile boolean twinTried, wantTwin; volatile long twinNext; volatile int twinTries;      // the SD channel's list while it stands in; when HD is asked again
        Link(String m, String q, DataSource.Factory b, DataSource.Factory k) { master = m; req = q; base = b; calm = k; }
        @Override public DataSource createDataSource() { return new Src(base.createDataSource(), calm.createDataSource(), this); }

        void fail(int c, String what) {
            lastHttp = c > 0 ? c : -1;
            if (!failing) { failing = true; since = SystemClock.elapsedRealtime(); tries = 0; code = c;
                log("silent: the stream's list failed (" + (c > 0 ? "HTTP " + c : what) + ") " + (played ? "while the picture plays from the reserve - asking for a fresh link" : "while the channel was opening - trying its SD channel")); }
            else if (c > 0) code = c;
        }
        void ok() {
            lastHttp = 200;
            if (!failing) return;
            failing = false; quiet = 0; rests = 0; twinTried = false; wantTwin = false; twinTries = 0;
            log("silent: the list works again after " + (SystemClock.elapsedRealtime() - since) / 1000 + " s, " + tries + " fresh links");
        }
    }

    static final class Src implements DataSource {
        private final DataSource quick, calm;
        private DataSource d;
        final Link l;
        private byte[] buf; private int at; private Uri from;              // a list, read whole and bridged
        Src(DataSource q, DataSource c, Link l) { quick = q; calm = c; d = c; this.l = l; }
        @Override public void addTransferListener(TransferListener t) { quick.addTransferListener(t); calm.addTransferListener(t); }
        @Override public int read(byte[] b, int o, int n) throws IOException {
            if (buf == null) return d.read(b, o, n);
            if (n == 0) return 0;
            if (at >= buf.length) return C.RESULT_END_OF_INPUT;
            n = Math.min(n, buf.length - at);
            System.arraycopy(buf, at, b, o, n); at += n;
            return n;
        }
        private long bridged(boolean sd) throws IOException {
            from = d.getUri();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = d.read(b, 0, b.length)) != C.RESULT_END_OF_INPUT && o.size() < 4000000; ) o.write(b, 0, n);
            try { d.close(); } catch (IOException e) { }
            int k = l.bridge.bridges;
            String text = o.toString("UTF-8");
            if (l.played && !text.contains("#EXTINF")) throw new IOException("empty list");      // the channel stopped sending: an interruption like any other
            l.live = !text.contains("#EXT-X-ENDLIST");
            buf = l.bridge.apply(text, from == null ? null : from.toString(), sd ? "sd" : "hd").getBytes("UTF-8"); at = 0;
            if (l.bridge.bridges != k) log("silent: seam to " + (sd ? "the SD channel" : "the channel's own list") + ", " + (l.bridge.lost < 0 ? -l.bridge.lost + " s of programme twice" : l.bridge.lost + " s of programme left out"));
            if (!sd) listOk(l);
            return buf.length;
        }
        @Override public Uri getUri() { return buf != null ? from : d.getUri(); }
        @Override public Map<String, List<String>> getResponseHeaders() { return d.getResponseHeaders(); }
        @Override public void close() throws IOException { buf = null; d.close(); }
        static IOException refused(DataSpec s) { return new HttpDataSource.InvalidResponseCodeException(402, "refused", null, new HashMap<String, List<String>>(), s, new byte[0]); }

        @Override public long open(DataSpec s) throws IOException {
            String u = s.uri.toString();
            d = l.live && l.played ? quick : calm;
            if (isList(u) && !key(u).equals(key(l.master))) l.inner = u;
            if (!isList(u)) return d.open(s);
            if (key(u).equals(key(l.master))) {                                 // the first list: as it is
                try { return d.open(s); }
                catch (HttpDataSource.InvalidResponseCodeException e) {
                    if (e.responseCode == 402) refusedAt = SystemClock.elapsedRealtime();
                    if (e.responseCode < 400 || l != link || sdRequest(l.req) == null) throw e;
                    try { d.close(); } catch (Throwable t) { }
                    l.fail(e.responseCode, "");                         // refused while opening: start with the SD channel, HD comes later
                    if (!twin(SystemClock.elapsedRealtime())) throw e;
                    l.direct = true;
                    PhonePlayer.softer(true);
                    return stoodIn(s);
                }
            }
            if (l.first == null) l.first = key(u);
            else if (!l.direct && l.twin == null && l.swapped == null && !l.first.equals(key(u))) l.multi = true;
            if (l.multi) return d.open(s);
            if (l.twin != null) return stoodIn(s);
            String use = l.swapped != null ? l.swapped : u;
            long now = SystemClock.elapsedRealtime();
            if (l.failing && l.wantTwin) {                              // the SD channel's link didn't come yet: ask for it again, not for HD
                if (now < l.twinNext) throw refused(s);
                if (twin(now)) return stoodIn(s);
                if (l != link) throw new IOException("another channel");
                if (l.wantTwin) throw refused(s);
            }
            if (l.failing && l.code == 402 && now < l.quiet) throw refused(s);   // asking all the time seems to make a refusal longer
            try {
                d.open(use.equals(u) ? s : s.withUri(Uri.parse(use)));
                long n = bridged(false);
                l.ok();
                return n;
            } catch (IOException e) {
                int c = e instanceof HttpDataSource.InvalidResponseCodeException ? ((HttpDataSource.InvalidResponseCodeException) e).responseCode : 0;
                if (c == 402) refusedAt = SystemClock.elapsedRealtime();
                if (!l.played || l != link) throw e;
                l.fail(c, "empty list".equals(e.getMessage()) ? "empty" : e.getClass().getSimpleName());
                try { d.close(); } catch (Throwable t) { }
                now = SystemClock.elapsedRealtime();
                if (l.tries > 0 && now - l.asked < 2500) throw e;            // the old address every second, a fresh link every 2.5 s
                l.asked = now;
                l.tries++;
                String inner = innerOf(fresh(l.req), l.tries == 1);
                if (l != link) throw e;
                if (inner == null) {
                    if (c >= 400 && !l.twinTried) {
                        l.twinTried = true;
                        if (twin(now)) return stoodIn(s);
                        if (l.wantTwin) throw e;
                    }
                    if (c == 402) l.quiet = now + QUIET_MS;
                    throw e;
                }
                d.open(s.withUri(Uri.parse(inner)));               // still refused: Media3 asks again in a second
                l.swapped = inner;
                l.swaps++;
                l.ok();
                log("silent: playing on with a fresh link" + (key(inner).equals(key(u)) ? "" : " (new address)"));
                return bridged(false);
            }
        }
        /** Asks the provider for the SD channel's link (up to 6 times, 1.5 s apart, when the channel has one). */
        private boolean twin(long now) {
            String a = fresh(sdRequest(l.req)), t = innerOf(a, false);
            if (l != link) return false;
            now = SystemClock.elapsedRealtime();
            if (t != null) {
                l.wantTwin = false; l.twin = t; l.twinAt = now; l.hdAt = now + REST_MS;
                log("silent: playing on with the SD channel, the HD channel is left alone for " + REST_MS / 1000 + " s");
                return true;
            }
            l.wantTwin = sdRequest(l.req) != null && ++l.twinTries < 6;
            l.twinNext = now + 1500;
            log("silent: no SD channel to go on with" + (sdRequest(l.req) == null ? "" : a == null || a.length() == 0 ? " (no link)" : " (its list does not answer)") + (l.wantTwin ? ", asking again" : ""));
            return false;
        }
        /** The SD channel stands in: its pieces go to the player; the HD channel gets a rest and is then asked again. */
        private long stoodIn(DataSpec s) throws IOException {
            long now = SystemClock.elapsedRealtime();
            if (now >= l.hdAt) {
                String hd = innerOf(fresh(l.req), false);
                if (l != link) throw new IOException("another channel");
                if (hd != null) try {
                    d.open(s.withUri(Uri.parse(hd)));
                    l.swapped = hd; l.swaps++;
                    log("silent: the HD channel answers again after " + (now - l.twinAt) / 1000 + " s with the SD channel");
                    long n = bridged(false);
                    l.twin = null; l.ok();
                    return n;
                } catch (IOException e) { try { d.close(); } catch (Throwable t) { } }
                l.rests++;
                l.hdAt = now + (l.rests < 4 ? REST_MS : 2 * REST_MS);
                log("silent: the HD channel is still refused, next question in " + (l.hdAt - now) / 1000 + " s");
                if (l.rests == 3) PhonePlayer.softer(false);      // it takes long: say why the picture is softer
            }
            try { d.open(s.withUri(Uri.parse(l.twin))); return bridged(true); }
            catch (IOException e) {
                log("silent: the SD channel stopped too (" + (e instanceof HttpDataSource.InvalidResponseCodeException ? "HTTP " + ((HttpDataSource.InvalidResponseCodeException) e).responseCode : e.getClass().getSimpleName()) + ")");
                l.twin = null; l.quiet = 0; l.asked = 0; l.tries = 1;
                throw e;
            }
        }
        /** The address of the list with the pieces, when the link answers and has some. */
        private static String innerOf(String link, boolean say) {
            if (link == null) return null;
            try {
                Pl m = list(link); String in = link;
                if (m.http == 200 && m.child != null) { in = m.child; m = list(in); }
                if (m.http == 200 && m.pieces.size() > 1) return in;
                if (say) log("silent: the fresh link answers HTTP " + m.http + " too");
            } catch (Throwable t) { }
            return null;
        }
    }
    static final int REST_MS = 35000, QUIET_MS = 30000;
    static boolean isList(String u) { return key(u).toLowerCase(Locale.ROOT).endsWith(".m3u8"); }
    static String key(String u) { return u.split("#")[0].split("\\?")[0]; }

    // ---------------------------------------------------------------- reading lists
    static final class Pl { int http; String url, child; long seq = -1; final ArrayList<String> pieces = new ArrayList<String>(); }
    static Pl list(String u) throws IOException {
        Pl p = new Pl();
        int[] c = new int[1]; String[] f = { u };
        String text = new String(get(u, c, f, 4000000), "UTF-8");
        p.http = c[0]; p.url = f[0];
        if (p.http != 200) return p;
        boolean inf = false;
        for (String s : text.split("\n")) {
            s = s.trim();
            if (s.startsWith("#EXT-X-STREAM-INF")) inf = true;
            else if (s.startsWith("#EXT-X-MEDIA-SEQUENCE:")) { try { p.seq = Long.parseLong(s.substring(22).trim()); } catch (NumberFormatException e) { } }
            else if (s.length() > 0 && s.charAt(0) != '#') {
                String a = new URL(new URL(p.url), s).toString();
                if (inf) { inf = false; if (p.child == null) p.child = a; } else p.pieces.add(a);
            }
        }
        return p;
    }
    static byte[] get(String u, int[] code, String[] fin, int max) throws IOException {
        for (int hop = 0; hop < 5; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(3000); c.setReadTimeout(5000); c.setInstanceFollowRedirects(false); c.setUseCaches(false);
            try {
                int r = c.getResponseCode(); code[0] = r;
                String to = r >= 300 && r < 400 ? c.getHeaderField("Location") : null;
                if (to != null) { u = new URL(new URL(u), to).toString(); continue; }
                fin[0] = u;
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                if (r < 400) { InputStream in = c.getInputStream(); byte[] b = new byte[16384]; for (int n; o.size() < max && (n = in.read(b)) > 0; ) o.write(b, 0, n); }
                return o.toByteArray();
            } finally { c.disconnect(); }
        }
        return new byte[0];
    }

    // ---------------------------------------------------------------- the reserve
    static final float WANT_S = 65f, SPORT_S = 32f, SPORT_MAX_S = 62f, SLOWEST = 0.99f, SPORT_SLOWEST = 0.97f, SPORT_FASTER = 1.03f;
    static volatile long refusedAt;
    static float speed = 1f, goal = WANT_S, ref; private static int refAt;  // goal: less when the memory is full (4K)
    private static final float[] RES = new float[8]; private static int resNo;

    /**
     * Sports channels stay as close to live as they can without a visible stop: 32 s in reserve (~38 s
     * behind live) hides what comes unannounced; in the 30 min before a possible end of the 2-hour session it grows to
     * 62 s, and goes back (3 % faster) when no end is near. Which opening began the session is not always known, so
     * every opening counts as possible (Sessions).
     */
    static volatile boolean sport;
    static final Sessions SESSIONS = new Sessions();
    static final long NEAR_MS = 1800000L;           // 32 -> 62 s takes ~17 min at 3 %
    static volatile boolean uhd;                    // 4K: no SD twin, so the reserve is all there is
    /** Sports and 4K channels fill their reserve at 3 %, the others at 1 %. */
    static float slow() { return sport || uhd ? SPORT_SLOWEST : SLOWEST; }
    static volatile boolean twins;                  // the channel has an SD twin that can stand in: the reserve of the start is enough
    static float full() {
        if (twins) return 0f;
        if (!sport) return WANT_S;
        long now = System.currentTimeMillis(), end = SESSIONS.next(now - 60000);
        return end > 0 && end - now < NEAR_MS ? SPORT_MAX_S : SPORT_S;
    }
    private static float fullWas;
    /** A list of the playing channel arrived. */
    static void listOk(Link l) {
        long now = System.currentTimeMillis(), up = SystemClock.elapsedRealtime(), r = refusedAt, was = l.goodAt;
        l.goodAt = up;
        if (r != 0) {
            refusedAt = 0;
            if (up - r < 180000) {
                SESSIONS.began(now);
                log("reserve: a refusal ended, the next cut is expected at " + clock(now + Sessions.LENGTH));
                keepSessions(); return;
            }
        }
        if ((was == 0 || up - was > 15000) && SESSIONS.add(now)) keepSessions();
    }
    private static void keepSessions() { if (prefs != null) prefs.edit().putString("sessions", SESSIONS.save()).apply(); }
    static String clock(long t) { return new java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(new java.util.Date(t)); }
    /** Once a second while a channel plays. */
    static void reserve(ExoPlayer x) {
        Link l = link;
        if (x == null) return;
        float want = 1f;
        if (l != null && l.played && x.getPlaybackState() == 3 && x.getPlayWhenReady() && x.isCurrentMediaItemLive()) {
            RES[resNo++ % RES.length] = x.getTotalBufferedDuration() / 1000f;
            if (resNo >= RES.length) {
                float low = 999f; for (float f : RES) low = Math.min(low, f);     // the reserve goes up and down by one piece (6 s)
                float f = full();
                if (f != fullWas) { fullWas = f; goal = f; if (sport) log("reserve: sports channel, goal " + (int) f + " s"); }
                Runtime m = Runtime.getRuntime();                                 // 4K: 65 s can be 200 MB, so what fits is enough
                if (goal > low && (Load.used > Load.CAP * 85 / 100 || m.maxMemory() - (m.totalMemory() - m.freeMemory()) < 60000000L)) { goal = low; log("reserve: " + sec((long) (low * 1000)) + " s is all that fits in the memory"); }
                if (speed >= 1f || l.failing || goal <= low) { ref = low; refAt = 0; }
                else if (++refAt >= 300) {                                        // 5 minutes slower must give ~3 s more
                    if (low < ref + 1f && low > 20f) { goal = low; log("reserve: does not grow beyond " + sec((long) (low * 1000)) + " s"); }
                    ref = low; refAt = 0;
                }
                uhd = x.getVideoSize().height > 1088;
                want = wanted(low, goal, speed, slow());
                if (sport && !twins && !l.failing && low > goal + (speed > 1f ? 0f : 6f)) want = SPORT_FASTER;      // no cut near: back towards live
                if (want == 1f && speed != 1f) log("reserve: ready, at least " + sec((long) (low * 1000)) + " s, " + Load.used / 1000000 + " MB");
            } else want = speed;
        } else { resNo = 0; goal = fullWas = full(); }
        if (want != speed) {
            if (speed == 1f && want < 1f) log("reserve: growing to " + (int) goal + " s" + (sport ? " (sports channel)" : uhd ? " (4K)" : "") + " (speed " + String.format(Locale.US, "%.3f", want) + ")");
            speed = want;
            x.setPlaybackParameters(new androidx.media3.common.PlaybackParameters(speed));
        }
    }
    /** low = the smallest reserve of the last 8 s. */
    static float wanted(float low, float goal, float now, float slow) { return goal - low <= (now < 1f ? 0f : 3f) ? 1f : slow; }

    // ---------------------------------------------------------------- the picture stands still
    private static long offWas; private static int still;
    /** Once a second: true = the picture has not moved for 5 s although there are seconds in reserve. */
    static boolean stands(ExoPlayer x, boolean on) {
        long off = !on || link == null || !x.getPlayWhenReady() || x.getTotalBufferedDuration() < 4000 ? C.TIME_UNSET : x.getCurrentLiveOffset();
        long was = offWas; offWas = off;
        if (off == C.TIME_UNSET || was == C.TIME_UNSET || off - was < 700 || off - was > 3000) { still = 0; return false; }
        if (++still < 5) return false;
        still = 0; offWas = C.TIME_UNSET;
        log("stuck: the picture has not moved for 5 s with " + sec(x.getTotalBufferedDuration()) + " s in reserve - starting the channel afresh");
        return true;
    }
    static String sec(long ms) { return String.format(Locale.US, "%.1f", ms / 1000.0); }
}
