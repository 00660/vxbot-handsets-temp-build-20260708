package com.vxbot.wechatbot;

import android.app.Application;
import android.content.SharedPreferences;

public final class BotApplication extends Application {
    private final SharedPreferences.OnSharedPreferenceChangeListener inputListener = (prefs, key) -> {
        if ("useBleHidForTextInput".equals(key)) updateInputService(prefs);
    };

    @Override
    public void onCreate() {
        super.onCreate();
        HidBleClient.initialize(this);
        SharedPreferences prefs = BotConfig.prefs(this);
        prefs.registerOnSharedPreferenceChangeListener(inputListener);
        updateInputService(prefs);
    }

    private void updateInputService(SharedPreferences prefs) {
        boolean enabled = prefs.getBoolean("useBleHidForTextInput", false);
        HidBleClient.setEnabled(enabled);
        if (enabled) HidBleClient.connectAsync();
    }
}
