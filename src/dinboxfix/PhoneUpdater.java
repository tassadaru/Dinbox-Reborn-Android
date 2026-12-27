package dinboxfix;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.lang.ref.WeakReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The app updates itself from the Dinbox Reborn Android releases on GitHub (the TV build's Updater, for the phone).
 * When the app opens (at most every 12 h) it reads the list of releases, betas included. The release text carries a line
 * "dinbox-reborn-update versionCode=N sha256=H". If N is higher than the installed build, a window offers it: Update /
 * Later / Skip. The APK is streamed into an Android install session, its SHA-256 is checked, then Android asks to install it.
 * Same package and signing key, so the login, settings and favourites stay. Nothing about the phone or the user is sent.
 */
public final class PhoneUpdater {
    private static final String TAG = "DinboxFix";
    static final String API = "https://api.github.com/repos/tassadaru/Dinbox-Reborn-Android/releases?per_page=15";
    private static final String PREFS = "dinboxfix_update";
    private static final String ACTION = "tv.dinboxtv.portal.reborn.INSTALL_STATUS";
    private static final long RECHECK = 12L * 3600 * 1000;
    private static final Pattern MARK = Pattern.compile("dinbox-reborn-update\\s+versionCode=(\\d+)(?:\\s+sha256=([0-9a-fA-F]{64}))?");

    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static WeakReference<Activity> act = new WeakReference<Activity>(null);
    private static long checkedAt;
    private static Context app;
    private static boolean asked, busy, receiverOn, resumeTried;
    // the release found (null = none newer)
    private static volatile String rName, rUrl, rSha;
    private static volatile long rCode, rSize;

    private PhoneUpdater() { }

    /** PhoneModule: the app is on screen. */
    static void resumed(Activity a) {
        if (a == null) return;
        act = new WeakReference<Activity>(a);
        app = a.getApplicationContext();
        if (!resumeTried) { resumeTried = true; ui.postDelayed(new Runnable() { public void run() { resumeSaved(); } }, 1500); }
        long now = android.os.SystemClock.elapsedRealtime();
        if (checkedAt == 0 || now - checkedAt > RECHECK) { checkedAt = now; ui.postDelayed(new Runnable() { public void run() { check(); } }, 2500); }
        else tick();
    }
    /** Offers the release that was found, once per start; never over a playing video. */
    private static void tick() {
        if (rUrl == null || asked || busy || skipped()) return;
        PhonePlayer p = PhonePlayer.current;
        if (p != null && !p.released && p.isShown()) { ui.removeCallbacks(again); ui.postDelayed(again, 20000); return; }
        asked = true;
        if (continueAfterPermission()) { Log.i(TAG, "update: installing apps is allowed now, continuing with " + rName); download(); } else offer();
    }
    private static final Runnable again = new Runnable() { public void run() { tick(); } };

    private static void check() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    PackageInfo me = installed();
                    JSONArray all = new JSONArray(get(API));
                    long code = 0; String sha = null, tag = ""; JSONObject apk = null;
                    for (int k = 0; k < all.length(); k++) {                       // the highest build of all releases, betas too
                        JSONObject rel = all.getJSONObject(k);
                        Matcher m = MARK.matcher(rel.optString("body", ""));
                        if (rel.optBoolean("draft") || !m.find() || m.group(2) == null || Long.parseLong(m.group(1)) <= code) continue;
                        JSONArray assets = rel.optJSONArray("assets");
                        for (int i = 0; assets != null && i < assets.length(); i++) {
                            JSONObject a = assets.getJSONObject(i);
                            String n = a.optString("name", "");
                            if (n.startsWith("Dinbox-") && n.endsWith(".apk")) { apk = a; code = Long.parseLong(m.group(1)); sha = m.group(2); tag = rel.optString("tag_name", ""); break; }
                        }
                    }
                    if (code <= me.versionCode) { Log.i(TAG, "update: up to date (" + me.versionCode + (apk == null ? ", no release yet" : ", latest " + tag) + ")"); return; }
                    rName = tag.startsWith("v") ? tag.substring(1) : tag;
                    rSha = sha.toLowerCase();
                    rSize = apk.optLong("size");
                    rCode = code;
                    rUrl = apk.optString("browser_download_url", "");
                    Log.i(TAG, "update: " + rName + " (" + code + ") available, " + rSize + " bytes");
                    ui.post(new Runnable() { public void run() { tick(); } });
                } catch (Throwable t) {
                    Log.i(TAG, "update: check failed: " + t);
                }
            }
        }, "dfx-update-check").start();
    }

    private static void offer() {
        final Activity a = activity();
        if (a == null || rUrl == null) { asked = false; return; }
        String mine = "";
        try { PackageInfo me = installed(); mine = me.versionName + " (" + me.versionCode + ")"; } catch (Throwable t) { }
        String mb = rSize > 0 ? Math.round(rSize / 1048576.0) + " MB" : "";
        String code = " (" + rCode + ")";
        String msg = "Este disponibilă o versiune nouă: Dinbox Reborn " + rName + code + ".\n"
                + "Ai acum: " + mine + ".\n"
                + "Se descarcă " + mb + " de pe GitHub. Contul, setările și favoritele rămân.\n\n"
                + "A new version is available: " + rName + ". You have " + mine + ". "
                + mb + " download from GitHub; login, settings and favourites are kept.";
        try {
            Dialogs.show(new AlertDialog.Builder(a, 4)
                    .setTitle("Actualizare Dinbox Reborn / Update")
                    .setMessage(msg)
                    .setPositiveButton("Actualizează / Update", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { checkPermissionThenDownload(); }
                    })
                    .setNeutralButton("Mai târziu / Later", null)
                    .setNegativeButton("Sari peste / Skip", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { skip(); }
                    })
                    );
            Log.i(TAG, "update: offered " + rName);
        } catch (Throwable t) {
            asked = false;
            Log.w(TAG, "update: dialog failed", t);
        }
    }

    private static void checkPermissionThenDownload() {
        if (canInstall()) { download(); return; }
        final Activity a = activity();
        if (a == null) { download(); return; }
        String msg = "Android \u00ee\u021bi cere o singur\u0103 dat\u0103 s\u0103 permi\u021bi aplica\u021biei Dinbox Reborn s\u0103 instaleze actualiz\u0103ri. Pe ecranul urm\u0103tor activeaz\u0103 op\u021biunea, apoi \u00eentoarce-te aici.\n\n"
                + "Android asks once to allow Dinbox Reborn to install updates. Turn the switch on in the next screen, then come back here.";
        try {
            Dialogs.now(new AlertDialog.Builder(a, 4)
                    .setTitle("Permisiune necesară / Permission needed")
                    .setMessage(msg)
                    .setPositiveButton("Continuă / Continue", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { openUnknownSources(); }
                    })
                    .setNegativeButton("Anulează / Cancel", null)
                    );
        } catch (Throwable t) {
            download();
        }
    }

    private static void openUnknownSources() {
        try { app.getSharedPreferences(PREFS, 0).edit().putLong("go", rCode).commit(); } catch (Throwable t) { }
        Activity a = activity();
        Context c = a != null ? a : app;
        try {
            Intent i = new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + app.getPackageName()));
            if (a == null) i.addFlags(0x10000000);
            c.startActivity(i);
            asked = false;   // ask again when the user is back on the start screen
            return;
        } catch (Throwable t) { }
        try {
            Intent i = new Intent("android.settings.SETTINGS");
            if (a == null) i.addFlags(0x10000000);
            c.startActivity(i);
            asked = false;
        } catch (Throwable t) {
            note("Deschide Setările telefonului și permite instalarea din Dinbox Reborn.", 8000);
        }
    }

    private static void download() {
        if (busy || rUrl == null) return;
        busy = true;
        final String url = rUrl, sha = rSha, name = rName;
        final long size = rSize;
        new Thread(new Runnable() {
            public void run() {
                PackageInstaller.Session s = null;
                int sid = -1;
                try {
                    long free = app.getFilesDir().getUsableSpace();
                    if (size > 0 && free < size * 2 + 50L * 1048576) {
                        fail("Spațiu insuficient pe telefon pentru actualizare (" + (free / 1048576) + " MB liberi).\nNot enough free space (" + (free / 1048576) + " MB free).");
                        return;
                    }
                    PackageInstaller pi = app.getPackageManager().getPackageInstaller();
                    PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(1);   // MODE_FULL_INSTALL
                    p.setAppPackageName(app.getPackageName());
                    if (size > 0) p.setSize(size);
                    sid = pi.createSession(p);
                    s = pi.openSession(sid);
                    HttpURLConnection c = open(url);
                    long total = size > 0 ? size : c.getContentLength();
                    MessageDigest md = MessageDigest.getInstance("SHA-256");
                    InputStream in = c.getInputStream();
                    OutputStream out = s.openWrite("base.apk", 0, total > 0 ? total : -1);
                    byte[] buf = new byte[65536];
                    long done = 0; int lastPct = -1; int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        md.update(buf, 0, n);
                        done += n;
                        int pct = total > 0 ? (int) (done * 100 / total) : -1;
                        if (pct != lastPct && (pct % 2 == 0 || pct < 0)) {
                            lastPct = pct;
                            String prog = pct >= 0 ? pct + "% (" + done / 1048576 + "/" + total / 1048576 + " MB)" : done / 1048576 + " MB";
                            note("Se descarcă actualizarea " + name + "… " + prog + "\nDownloading update…", 0);
                        }
                    }
                    in.close();
                    s.fsync(out);
                    out.close();
                    String got = hex(md.digest());
                    if (!got.equalsIgnoreCase(sha)) {
                        s.abandon(); s = null;
                        fail("Descărcarea nu corespunde (SHA-256 greșit), nu instalez. Încearcă mai târziu.\nThe download doesn't match the release (wrong SHA-256); not installed.");
                        Log.w(TAG, "update: SHA-256 mismatch " + got + " != " + sha);
                        return;
                    }
                    Log.i(TAG, "update: downloaded " + done + " bytes, SHA-256 OK, asking Android to install");
                    app.getSharedPreferences(PREFS, 0).edit().putInt("sid", sid).putLong("scode", rCode).putString("sname", name).commit();
                    note("Descărcare completă. Confirmă instalarea pe ecranul următor.\nDownload complete. Confirm on the next screen.", 4000);
                    commit(s);
                    s.close(); s = null;
                } catch (Throwable t) {
                    Log.w(TAG, "update: download/install failed", t);
                    if (s != null) try { s.abandon(); } catch (Throwable x) { }
                    fail("Actualizarea a eșuat (" + t.getClass().getSimpleName() + "). Încearcă mai târziu.\nUpdate failed; try again later.");
                }
            }
        }, "dfx-update-download").start();
    }

    private static void commit(PackageInstaller.Session s) {
        listen();
        Intent i = new Intent(ACTION).setPackage(app.getPackageName());
        int flags = 0x08000000 | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0);   // UPDATE_CURRENT (+ MUTABLE on 12+)
        s.commit(PendingIntent.getBroadcast(app, 7001, i, flags).getIntentSender());
    }

    /** At start: an update downloaded and checked before Dinbox was closed (e.g. by turning on Install unknown apps). */
    private static void resumeSaved() {
        try {
            SharedPreferences p = app.getSharedPreferences(PREFS, 0);
            int sid = p.getInt("sid", -1);
            if (sid < 0) return;
            long code = p.getLong("scode", 0);
            String name = p.getString("sname", "");
            PackageInstaller pi = app.getPackageManager().getPackageInstaller();
            PackageInfo me = installed();
            if (me.versionCode >= code || pi.getSessionInfo(sid) == null) {   // installed already, or the session is gone
                try { pi.abandonSession(sid); } catch (Throwable t) { }
                clearSaved();
                Log.i(TAG, "update: saved session " + sid + " cleared (installed " + me.versionCode + ")");
                return;
            }
            if (!canInstall()) { Log.i(TAG, "update: saved session " + sid + " waits for Install unknown apps"); return; }
            busy = true; asked = true;
            Log.i(TAG, "update: resuming saved session " + sid + " (" + name + "), no new download");
            note("Continui actualizarea " + name + ". Confirmă instalarea.\nContinuing the update.", 4000);
            try {
                PackageInstaller.Session s = pi.openSession(sid);
                commit(s);
                s.close();
            } catch (Throwable committed) {
                // Already handed to Android before Dinbox was closed: open its install screen for that session again.
                Log.i(TAG, "update: session " + sid + " already committed (" + committed + "), reopening the install screen");
                Intent c = new Intent("android.content.pm.action.CONFIRM_INSTALL").putExtra("android.content.pm.extra.SESSION_ID", sid);
                Activity a = activity();
                if (a != null) a.startActivity(c); else { c.addFlags(0x10000000); app.startActivity(c); }
                listen();
            }
        } catch (Throwable t) {
            Log.w(TAG, "update: resume failed", t);
            clearSaved();
            busy = false;
        }
    }

    /** Android allows Dinbox to install apps ("Install unknown apps"); always true before Android 8. */
    private static boolean canInstall() {
        try { return Build.VERSION.SDK_INT < 26 || app.getPackageManager().canRequestPackageInstalls(); } catch (Throwable t) { return true; }
    }

    private static PackageInfo installed() throws Exception {
        return app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
    }

    /** True once: Update was chosen for this version, then Android closed Dinbox when Install unknown apps was turned on. */
    private static boolean continueAfterPermission() {
        try {
            SharedPreferences p = app.getSharedPreferences(PREFS, 0);
            if (p.getLong("go", 0) != rCode) return false;
            p.edit().remove("go").commit();
            return canInstall();
        } catch (Throwable t) { return false; }
    }

    private static void clearSaved() {
        try { app.getSharedPreferences(PREFS, 0).edit().remove("sid").remove("scode").remove("sname").commit(); } catch (Throwable t) { }
    }

    /** Install session results: ask for the user's confirmation, or report the outcome. */
    private static void listen() {
        if (receiverOn) return;
        receiverOn = true;
        BroadcastReceiver r = new BroadcastReceiver() {
            public void onReceive(Context c, Intent in) {
                int st = in.getIntExtra("android.content.pm.extra.STATUS", -999);
                String m = in.getStringExtra("android.content.pm.extra.STATUS_MESSAGE");
                Log.i(TAG, "update: install status " + st + (m != null ? " " + m : ""));
                if (st == -1) {   // STATUS_PENDING_USER_ACTION: Android's install screen
                    Intent confirm = in.getParcelableExtra("android.intent.extra.INTENT");
                    if (confirm != null) {
                        try {
                            Activity a = activity();
                            if (a != null) a.startActivity(confirm);
                            else { confirm.addFlags(0x10000000); app.startActivity(confirm); }
                        } catch (Throwable t) { Log.w(TAG, "update: confirm screen failed", t); fail("Nu pot deschide ecranul de instalare.\nCan't open the install screen."); }
                    }
                } else if (st == 0) {
                    note("Actualizare instalată. Dinbox repornește.\nUpdate installed.", 4000);
                    busy = false;
                } else if (st == 3) {   // STATUS_FAILURE_ABORTED: user pressed Cancel
                    busy = false; asked = true;
                    note("Actualizare anulată.\nUpdate cancelled.", 3000);
                } else {
                    clearSaved();
                    fail("Instalarea a eșuat" + (m != null ? ": " + m : "") + ".\nInstall failed.");
                }
            }
        };
        try {
            IntentFilter f = new IntentFilter(ACTION);
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(r, f, 4);   // RECEIVER_NOT_EXPORTED
            else app.registerReceiver(r, f);
        } catch (Throwable t) { Log.w(TAG, "update: receiver failed", t); }
    }

    private static void fail(String msg) {
        busy = false;
        note(msg, 8000);
    }

    private static void skip() {
        try { app.getSharedPreferences(PREFS, 0).edit().putLong("skip", rCode).apply(); } catch (Throwable t) { }
        Log.i(TAG, "update: skipped " + rName);
    }

    private static boolean skipped() {
        try { return app.getSharedPreferences(PREFS, 0).getLong("skip", 0) == rCode; } catch (Throwable t) { return false; }
    }

    private static AlertDialog prog; private static final Runnable hide = new Runnable() { public void run() { try { if (prog != null) prog.dismiss(); } catch (Throwable t) { } prog = null; } };
    /** A small window with the progress; ms = 0: stays. */
    private static void note(final String s, final int ms) {
        ui.post(new Runnable() { public void run() {
            ui.removeCallbacks(hide);
            Activity a = activity();
            if (a == null) return;
            try {
                if (prog == null || !prog.isShowing()) { prog = new AlertDialog.Builder(a, 4).setMessage(s).create(); prog.setCanceledOnTouchOutside(false); prog.show(); } else prog.setMessage(s);
            } catch (Throwable t) { }
            if (ms > 0) ui.postDelayed(hide, ms);
        } });
    }

    private static Activity activity() {
        Activity a = act.get();
        return a == null || a.isFinishing() ? null : a;
    }

    private static HttpURLConnection open(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "DinboxReborn-PhoneUpdater");
        c.setRequestProperty("Accept", u.startsWith("https://api.github.com/") ? "application/vnd.github+json" : "application/octet-stream");
        int rc = c.getResponseCode();
        if (rc / 100 != 2) throw new java.io.IOException("HTTP " + rc);
        return c;
    }

    private static String get(String u) throws Exception {
        HttpURLConnection c = open(u);
        InputStream in = c.getInputStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > 2000000) break; }
        in.close();
        return b.toString("UTF-8");
    }

    private static String hex(byte[] d) {
        StringBuilder sb = new StringBuilder();
        for (byte x : d) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }
}
