package dev.edgeglass.module;

import android.content.SharedPreferences;

final class Options {
    static final String EDGE = "com.microsoft.emmx";
    static final String VERSION = "158.0.4370.56";
    static final long BUILD = 437005605L;
    static final String GROUP = "glass";
    final boolean enabled, immersive, collapse, resize;
    final int bottom, bounce, statusExtra, statusBlur, barBlur;
    Options(SharedPreferences p) {
        enabled = p == null || p.getBoolean("enabled", true);
        immersive = p == null || p.getBoolean("immersive", true);
        collapse = p == null || p.getBoolean("collapse", true);
        resize = p == null || p.getBoolean("resize", true);
        bottom = Math.max(4, Math.min(48, p == null ? 20 : p.getInt("bottom",20)));
        bounce = Math.max(0, Math.min(100, p == null ? 85 : p.getInt("bounce",85)));
        statusExtra = Math.max(0, Math.min(24, p == null ? 10 : p.getInt("statusExtra",10)));
        statusBlur = Math.max(3, Math.min(22, p == null ? 11 : p.getInt("statusBlur",11)));
        barBlur = Math.max(3, Math.min(22, p == null ? 10 : p.getInt("barBlur",10)));
    }
}
