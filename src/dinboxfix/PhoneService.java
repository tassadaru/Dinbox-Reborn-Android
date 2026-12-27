package dinboxfix;

import android.app.*;
import android.content.*;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.*;
import android.net.wifi.WifiManager;
import android.os.*;
import android.util.Log;

/**
 * Sound while the phone is locked. Android lets an app play with the screen off only through a foreground service with a
 * notification; the media session puts the channel's name with play/pause and stop on the lock screen (no permission needed).
 * It runs only from locking until (5 s after) unlocking, "stop", or 10 minutes of pause.
 */
public class PhoneService extends Service {
    private static final String TAG = "DinboxFix", CH = "playback", GO = "dinboxfix.TOGGLE", END = "dinboxfix.STOP";
    private static final int ID = 5113;
    private static PhonePlayer player;          // the one that plays on while locked; null = the service should be gone
    private static PhoneService me;
    private static String shownAs = "";
    private MediaSession session; private boolean leaving;
    private PowerManager.WakeLock cpu;
    private WifiManager.WifiLock wifi;

    static boolean start(Context c, PhonePlayer p) {
        PhonePlayer.MAIN.removeCallbacks(bye);
        try {
            player = p; shownAs = "";
            if (me != null && !me.leaving) { me.show(true); return true; }      // still there from the last time
            Intent i = new Intent(c, PhoneService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
            return true;
        } catch (Throwable t) { Log.w(TAG, "locked: sound can't go on (" + t + ")"); player = null; return false; }
    }
    /** Unlocked: the service stays 5 s more. If the screen goes off again meanwhile, Android would refuse a new one. */
    static void later() { PhonePlayer.MAIN.removeCallbacks(bye); PhonePlayer.MAIN.postDelayed(bye, 5000); }
    private static final Runnable bye = new Runnable() { public void run() { stop(null); } };
    static void stop(PhonePlayer p) {
        if (player == null || p != null && p != player) return;
        PhonePlayer.MAIN.removeCallbacks(bye);
        player = null;
        if (me != null) { me.leaving = true; me.stopSelf(); }          // not started yet: it sees player == null and leaves by itself
    }
    /** Once a second: the controls show what the player really does (headphones unplugged, a call, another channel). */
    static void refresh(PhonePlayer p) { if (me != null && p == player) me.show(false); }

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onCreate() {
        super.onCreate();
        me = this;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "Redare / Playback", NotificationManager.IMPORTANCE_LOW);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC); ch.setShowBadge(false);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
        session = new MediaSession(this, "dinbox");
        session.setCallback(new MediaSession.Callback() {
            public void onPlay() { set(false); }
            public void onPause() { set(true); }
            public void onStop() { end(); }
            public void onCustomAction(String a, Bundle b) { if (END.equals(a)) end(); }
        });
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setActive(true);
        cpu = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dinbox:locked");
        cpu.setReferenceCounted(false);
        try {
            wifi = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "dinbox:locked");
            wifi.setReferenceCounted(false);
        } catch (Throwable t) { wifi = null; }
        show(true);
    }
    @Override public int onStartCommand(Intent i, int flags, int startId) {
        show(true);                             // startForegroundService asks for this every time
        String a = i == null ? null : i.getAction();
        if (player == null) { leaving = true; stopSelf(); }
        else if (GO.equals(a)) set(player.playsNow());
        else if (END.equals(a)) end();
        return START_NOT_STICKY;
    }
    @Override public void onTaskRemoved(Intent i) { end(); }
    @Override public void onDestroy() {
        PhonePlayer.MAIN.removeCallbacks(enough);
        locks(false);
        if (session != null) session.release();
        if (me == this) me = null;
        if (!leaving) {                          // ended by Android; one that leaves by itself may already have a successor
            PhonePlayer p = player; player = null;
            if (p != null) p.endLocked();
        }
        super.onDestroy();
    }

    private void set(boolean pause) { if (player != null) { player.pauseLocked(pause); show(false); } }
    private void end() { PhonePlayer p = player; player = null; if (p != null) p.endLocked(); leaving = true; stopSelf(); }
    private final Runnable enough = new Runnable() { public void run() { end(); } };
    private void locks(boolean on) {
        try { if (on) cpu.acquire(); else if (cpu.isHeld()) cpu.release(); } catch (Throwable t) { }
        try { if (wifi != null) { if (on) wifi.acquire(); else if (wifi.isHeld()) wifi.release(); } } catch (Throwable t) { }
    }

    private PendingIntent to(String action) {
        return PendingIntent.getService(this, action.hashCode(), new Intent(this, PhoneService.class).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? 0x04000000 : 0));
    }
    private Notification.Action action(int icon, String text, String what) {
        return Build.VERSION.SDK_INT >= 23 ? new Notification.Action.Builder(Icon.createWithResource("android", icon), text, to(what)).build() : new Notification.Action.Builder(icon, text, to(what)).build();
    }
    private void show(boolean always) {
        boolean on = player != null && player.playsNow();
        String title = player == null ? "" : player.title(), now = on + title;
        if (!always && now.equals(shownAs)) return;
        shownAs = now;
        locks(on);
        PhonePlayer.MAIN.removeCallbacks(enough);
        if (!on && player != null) PhonePlayer.MAIN.postDelayed(enough, 600000);
        if (title.length() == 0) title = "Dinbox Reborn";
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).putString(MediaMetadata.METADATA_KEY_ARTIST, "Dinbox Reborn").putLong(MediaMetadata.METADATA_KEY_DURATION, -1).build());
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP)
                .addCustomAction(new PlaybackState.CustomAction.Builder(END, "Stop", android.R.drawable.ic_menu_close_clear_cancel).build())
                .setState(on ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build());
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this).setPriority(Notification.PRIORITY_LOW);
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (open != null) b.setContentIntent(PendingIntent.getActivity(this, 1, open, Build.VERSION.SDK_INT >= 23 ? 0x04000000 : 0));
        b.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title).setContentText("Dinbox Reborn").setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true).setShowWhen(false)
                .addAction(on ? action(android.R.drawable.ic_media_pause, "Pauz\u0103 / Pause", GO) : action(android.R.drawable.ic_media_play, "Redare / Play", GO))
                .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, "Stop", END))
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1));
        Notification n = b.build();
        try { if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, 2); else startForeground(ID, n); }      // 2 = media playback
        catch (Throwable t) { Log.w(TAG, "locked: no foreground service (" + t + ")"); }
    }
}
