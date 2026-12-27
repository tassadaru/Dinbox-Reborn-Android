package com.brentvatne.react;

import com.facebook.react.bridge.ReadableMap;
import com.facebook.react.uimanager.SimpleViewManager;
import com.facebook.react.uimanager.ThemedReactContext;
import com.facebook.react.uimanager.annotations.ReactProp;
import dinboxfix.PhonePlayer;
import java.util.HashMap;
import java.util.Map;

/** Same view name, props, constants and events as react-native-video's old Android view, with the new player inside. */
public class ReactVideoViewManager extends SimpleViewManager<PhonePlayer> {
    public String getName() { return "RCTVideo"; }

    protected PhonePlayer createViewInstance(ThemedReactContext c) { return new PhonePlayer(c); }

    public void onDropViewInstance(PhonePlayer v) { super.onDropViewInstance(v); v.release(); }

    public Map getExportedCustomDirectEventTypeConstants() {
        HashMap<String, Object> m = new HashMap<String, Object>();
        for (String e : PhonePlayer.EVENTS) { HashMap<String, Object> r = new HashMap<String, Object>(); r.put("registrationName", e); m.put(e, r); }
        return m;
    }

    public Map getExportedViewConstants() {
        HashMap<String, Object> m = new HashMap<String, Object>();
        m.put("ScaleNone", "0"); m.put("ScaleToFill", "1"); m.put("ScaleAspectFit", "3"); m.put("ScaleAspectFill", "13");
        return m;
    }

    @ReactProp(name = "src") public void setSrc(PhonePlayer v, ReadableMap s) { v.setSrc(s == null || !s.hasKey("uri") || s.isNull("uri") ? "" : s.getString("uri")); }
    @ReactProp(name = "resizeMode") public void setResizeMode(PhonePlayer v, String m) { v.setMode(m); }
    @ReactProp(name = "repeat", defaultBoolean = false) public void setRepeat(PhonePlayer v, boolean b) { v.setRepeat(b); }
    @ReactProp(name = "paused", defaultBoolean = false) public void setPaused(PhonePlayer v, boolean b) { v.setPaused(b); }
    @ReactProp(name = "muted", defaultBoolean = false) public void setMuted(PhonePlayer v, boolean b) { v.setMuted(b); }
    @ReactProp(name = "volume", defaultFloat = 1f) public void setVolume(PhonePlayer v, float f) { v.setVolume(f); }
    @ReactProp(name = "rate", defaultFloat = 1f) public void setRate(PhonePlayer v, float f) { v.setRate(f); }
    @ReactProp(name = "seek") public void setSeek(PhonePlayer v, float s) { v.seek(Math.round(s * 1000f)); }
    @ReactProp(name = "progressUpdateInterval", defaultFloat = 250f) public void setProgressUpdateInterval(PhonePlayer v, float f) { v.setInterval(f); }
    @ReactProp(name = "playInBackground", defaultBoolean = false) public void setPlayInBackground(PhonePlayer v, boolean b) { v.setBackground(b); }
}
