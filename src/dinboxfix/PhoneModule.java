package dinboxfix;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.widget.Toast;
import com.facebook.react.bridge.Callback;
import com.facebook.react.bridge.LifecycleEventListener;
import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.bridge.ReactContextBaseJavaModule;
import com.facebook.react.bridge.ReactMethod;
import com.facebook.react.bridge.ReadableArray;
import java.util.HashMap;
import java.util.Map;

/** The app's screens (index.android.bundle, dfx.js) talk to the player through NativeModules.DinboxFix. */
public class PhoneModule extends ReactContextBaseJavaModule implements LifecycleEventListener {
    private final SharedPreferences prefs;
    public PhoneModule(ReactApplicationContext c) { super(c); prefs = c.getSharedPreferences("dinbox_phone_lists", 0); c.addLifecycleEventListener(this); }
    public String getName() { return "DinboxFix"; }

    static String version(Context c) {
        try { PackageInfo i = c.getPackageManager().getPackageInfo(c.getPackageName(), 0); return i.versionName + " (" + i.versionCode + ")"; } catch (Throwable t) { return ""; }
    }
    /** Known to the screens from the start: the version, and the favourites kept on this phone. */
    @Override public Map<String, Object> getConstants() {
        HashMap<String, Object> m = new HashMap<String, Object>();
        m.put("version", version(getReactApplicationContext())); m.put("lists", prefs.getString("lists", "")); m.put("lang", lang());
        return m;
    }

    /** Romanian, unless something else was chosen, or the phone speaks another language that the app has (its Armenian is called "am"). */
    private String lang() {
        String l = prefs.getString("lang", "");
        if (l.length() > 0) return l;
        l = java.util.Locale.getDefault().getLanguage();
        return "hy".equals(l) ? "am" : java.util.Arrays.asList("ru", "es", "uz", "be").contains(l) ? l : "ro";
    }
    /** Chosen in the menu: the screens start again in that language. */
    @ReactMethod public void language(String l) {
        prefs.edit().putString("lang", l).commit();
        PhonePlayer.MAIN.post(new Runnable() { public void run() {
            try { ((com.facebook.react.ReactApplication) getReactApplicationContext().getApplicationContext()).getReactNativeHost().getReactInstanceManager().recreateReactContextInBackground(); }
            catch (Throwable t) { android.util.Log.w(PhonePlayer.TAG, "language", t); }
        } });
    }

    /** A stream link and the provider request that answered with it: asked again when the stream stops. */
    @ReactMethod public void link(String url, String request) { PhonePlayer.remember(url, request); }
    /** The gear button on the player. */
    @ReactMethod public void menu() { PhonePlayer.openMenu(); }
    /** The favourites kept on this phone. */
    @ReactMethod public void save(String json) { prefs.edit().putString("lists", json).apply(); }
    /** Every channel's SD version and kind. */
    @ReactMethod public void channels(String json) { PhoneLive.channels(json); }
    @ReactMethod public void toast(final String s) { PhonePlayer.MAIN.post(new Runnable() { public void run() { Toast.makeText(getReactApplicationContext(), s, Toast.LENGTH_SHORT).show(); } }); }
    @ReactMethod public void log(String s) { android.util.Log.i(PhonePlayer.TAG, s); }
    /** A list to choose from; -1 = closed. */
    @ReactMethod public void pick(final String title, ReadableArray items, final int checked, final Callback cb) {
        final String[] s = new String[items.size()]; for (int i = 0; i < s.length; i++) s[i] = items.getString(i);
        PhonePlayer.MAIN.post(new Runnable() { public void run() {
            Activity a = getCurrentActivity(); final boolean[] told = { false };
            if (a == null || a.isFinishing()) { cb.invoke(-1); return; }
            DialogInterface.OnClickListener l = new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int i) { if (!told[0]) { told[0] = true; cb.invoke(i); } d.dismiss(); } };
            AlertDialog.Builder b = new AlertDialog.Builder(a, 4).setTitle(title);
            if (checked >= 0) b.setSingleChoiceItems(s, checked, l); else b.setItems(s, l);
            AlertDialog d = b.create();
            d.setOnDismissListener(new DialogInterface.OnDismissListener() { public void onDismiss(DialogInterface x) { if (!told[0]) { told[0] = true; cb.invoke(-1); } } });
            d.show();
        } });
    }

    public void onHostResume() { PhoneUpdater.resumed(getCurrentActivity()); }
    public void onHostPause() { }
    public void onHostDestroy() { }
}
