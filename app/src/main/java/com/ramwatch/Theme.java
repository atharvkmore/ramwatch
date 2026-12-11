package com.ramwatch;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;

// App colours. Android 12+ takes the accent from the wallpaper (Material You); older phones use RAM Watch blue.
// "Glass" keeps the original v1 look.
final class Theme {
    static final int SYSTEM = 0, LIGHT = 1, DARK = 2, GLASS = 3;
    static final String[] NAMES = {"Follow system", "Light", "Dark", "Glass (classic)"};

    final boolean dark, glass;
    final int bg, surface, container, on, dim, accent, onAccent, outline, track, good, warn, bad;

    Theme(Context c) {
        int mode = c.getSharedPreferences("p", 0).getInt("theme", SYSTEM);
        boolean sysDark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        glass = mode == GLASS;
        dark = glass || mode == DARK || (mode == SYSTEM && sysDark);
        boolean you = Build.VERSION.SDK_INT >= 31 && !glass;

        if (glass) {
            bg = 0xFF0B1026; surface = 0x1FFFFFFF; container = 0x33FFFFFF;
            on = 0xFFFFFFFF; dim = 0x99FFFFFF; accent = 0xFF0A84FF; onAccent = 0xFFFFFFFF;
            outline = 0x33FFFFFF; track = 0x40FFFFFF;
        } else if (dark) {
            bg = you ? res(c, android.R.color.system_neutral1_900) : 0xFF111318;
            surface = you ? mix(res(c, android.R.color.system_neutral1_900), res(c, android.R.color.system_neutral2_800), 0.55f) : 0xFF1D2027;
            container = you ? res(c, android.R.color.system_accent2_700) : 0xFF2C3A55;
            on = you ? res(c, android.R.color.system_neutral1_50) : 0xFFE3E5EC;
            dim = you ? res(c, android.R.color.system_neutral2_200) : 0xFFA9AEBA;
            accent = you ? res(c, android.R.color.system_accent1_200) : 0xFF9DBEFF;
            onAccent = you ? res(c, android.R.color.system_accent1_800) : 0xFF0B2A5C;
            outline = 0x1FFFFFFF; track = 0x2EFFFFFF;
        } else {
            bg = you ? res(c, android.R.color.system_neutral1_10) : 0xFFF8F9FD;
            surface = you ? res(c, android.R.color.system_neutral2_50) : 0xFFEDF0F7;
            container = you ? res(c, android.R.color.system_accent2_100) : 0xFFD8E2FA;
            on = you ? res(c, android.R.color.system_neutral1_900) : 0xFF1A1C21;
            dim = you ? res(c, android.R.color.system_neutral2_600) : 0xFF5C6170;
            accent = you ? res(c, android.R.color.system_accent1_600) : 0xFF1F5FCF;
            onAccent = 0xFFFFFFFF;
            outline = 0x14000000; track = 0x1F000000;
        }
        good = dark ? 0xFF30D158 : 0xFF1E8E3E;
        warn = dark ? 0xFFFF9F0A : 0xFFB86A00;
        bad = dark ? 0xFFFF453A : 0xFFD93025;
    }

    // Colour that tells how healthy a value is: below warn = good, below bad = warn, else bad
    int level(float v, float warnAt, float badAt) { return v >= badAt ? bad : v >= warnAt ? warn : good; }

    private static int res(Context c, int id) { return c.getColor(id); }

    static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
