package com.ramwatch;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import java.net.URLEncoder;
import java.util.ArrayList;

public class MainActivity extends Activity {
    static final int[] TAB_ICON = {R.drawable.ic_tab_home, R.drawable.ic_tab_hw, R.drawable.ic_tab_bat,
            R.drawable.ic_tab_net, R.drawable.ic_tab_set};
    static final String[] TAB_NAME = {"Home", "Hardware", "Battery", "Network", "Settings"};

    static final class Tile { TextView val, sub; ProgressBar bar; Spark spark; int color; }

    private final Handler h = new Handler(Looper.getMainLooper());
    private final ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
    private final Stats.Net net = new Stats.Net();
    private ActivityManager am;
    private BatteryManager bm;
    private SharedPreferences p;
    private Theme t;
    private final ScrollView[] scrolls = new ScrollView[5];
    private final LinearLayout[] pages = new LinearLayout[5];
    private final TextView[] tabs = new TextView[5];
    private final ImageView[] tabIcons = new ImageView[5];
    private LinearLayout page;
    private int current = 0;
    private long pinHold; // after a tap on the pin switch, give the service a moment to start or stop

    private TextView vUp, vSto, vCpuTemp, vGpuLoad, vBatStat, vBatHealth, vBatV, vBatCur, vBatTech,
            vNetType, vOp, vBwD, vBwU, vRx, vTx, vWifiSig, vWifiLink, vWifiFreq, vCellSig,
            ramBig, ramSub, batTempVal, batTempSub, vDrain, vLeft, vAvg, vCap, vDayWifi, vDayMob, vDayTot,
            vSesTot, vSesOn, vSesOff, vHistNote;
    private Spark histSpark;
    private String histShown;
    private final Drain.Smooth curSmooth = new Drain.Smooth(0.15f);
    private int lastPlugState = -1;
    private TextView[] vCore;
    private ProgressBar[] barCore;
    private long[] coreMax;
    private Switch pinSwitch, ovSwitch, sbtSwitch;
    private Ring ramRing, batRing;
    private Spark ramSpark, batTempSpark;
    private LinearLayout sugCard;
    private TextView sugTitle, sugText;
    private String sugId, sugQuery;
    private Tile tCpu, tBat, tNet, tDown, tUp;
    private final ArrayList<Object> report = new ArrayList<>(); // Hardware tab: card titles and rows, for Copy/Share

    private final Runnable tick = new Runnable() {
        public void run() { refresh(); h.postDelayed(this, 1000); }
    };

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        p = getSharedPreferences("p", 0);
        t = new Theme(this);
        setTheme(t.dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(b);
        am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        bm = (BatteryManager) getSystemService(BATTERY_SERVICE);

        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        int ui = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!t.dark) {
            ui |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) ui |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        w.getDecorView().setSystemUiVisibility(ui);

        FrameLayout root = new FrameLayout(this);
        if (t.glass) {
            // Classic look: deep gradient + soft colour glows (glass feel without costly blur)
            root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFF0B1026, 0xFF1A1036, 0xFF06202B}));
            glow(root, 0x990A84FF, Gravity.TOP | Gravity.START, -90, -60);
            glow(root, 0x80BF5AF2, Gravity.CENTER_VERTICAL | Gravity.END, -120, 0);
            glow(root, 0x6630D158, Gravity.BOTTOM | Gravity.START, -100, -40);
        } else root.setBackgroundColor(t.bg);

        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout hd = new LinearLayout(this);
        hd.setGravity(Gravity.CENTER_VERTICAL);
        hd.setPadding(dp(20), dp(12), dp(20), dp(8));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher);
        hd.addView(logo, new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout tt = new LinearLayout(this);
        tt.setOrientation(LinearLayout.VERTICAL);
        tt.setPadding(dp(12), 0, 0, 0);
        tt.addView(text("RAM Watch", 24, t.on, true));
        tt.addView(single(text(Build.MANUFACTURER + " " + Build.MODEL, 13, t.dim, false)));
        hd.addView(tt, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(hd);

        FrameLayout pager = new FrameLayout(this);
        col.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1f));
        for (int i = 0; i < 5; i++) {
            ScrollView sv = new ScrollView(this);
            sv.setVerticalScrollBarEnabled(false);
            sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            LinearLayout l = new LinearLayout(this);
            l.setOrientation(LinearLayout.VERTICAL);
            l.setPadding(dp(16), 0, dp(16), dp(16));
            sv.addView(l);
            pager.addView(sv);
            scrolls[i] = sv;
            pages[i] = l;
        }

        // Bottom navigation: icon in a pill above a label (Material 3 style)
        LinearLayout bar = new LinearLayout(this);
        bar.setBackground(round(28, t.surface));
        bar.setPadding(dp(4), dp(8), dp(4), dp(8));
        bar.setElevation(t.glass ? 0 : dp(2));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.setMargins(dp(12), dp(4), dp(12), dp(10));
        col.addView(bar, blp);
        for (int i = 0; i < 5; i++) {
            LinearLayout tab = new LinearLayout(this);
            tab.setOrientation(LinearLayout.VERTICAL);
            tab.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView iv = new ImageView(this);
            iv.setImageResource(TAB_ICON[i]);
            iv.setPadding(dp(16), dp(4), dp(16), dp(4));
            tab.addView(iv, new LinearLayout.LayoutParams(dp(56), dp(32)));
            TextView l = single(text(TAB_NAME[i], 11, t.dim, false));
            l.setGravity(Gravity.CENTER);
            l.setPadding(dp(2), dp(4), dp(2), 0);
            tab.addView(l, new LinearLayout.LayoutParams(-1, -2));
            final int k = i;
            tab.setOnClickListener(v -> select(k));
            bar.addView(tab, new LinearLayout.LayoutParams(0, -2, 1f));
            tabs[i] = l;
            tabIcons[i] = iv;
        }

        root.setOnApplyWindowInsetsListener((v, ins) -> {
            col.setPadding(ins.getSystemWindowInsetLeft(), ins.getSystemWindowInsetTop(),
                    ins.getSystemWindowInsetRight(), ins.getSystemWindowInsetBottom());
            return ins;
        });

        buildHome();
        buildHardware();
        buildBattery();
        buildNetwork();
        buildSettings();
        setContentView(root);
        select(p.getInt("tab", 0));

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        if (p.getBoolean("on", true) && !RamService.running) {
            p.edit().putBoolean("on", true).apply();
            RamService.start(this);
        }
    }

    // ---------- Pages ----------

    private void buildHome() {
        page = pages[0];
        // Hero: RAM ring, free memory and a 60-second graph
        LinearLayout hero = new LinearLayout(this);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(18), dp(18), dp(18), dp(18));
        hero.setBackground(round(28, t.surface));
        ramRing = new Ring(this, t.track, t.on, t.dim);
        hero.addView(ramRing, new LinearLayout.LayoutParams(dp(128), dp(128)));
        LinearLayout hc = new LinearLayout(this);
        hc.setOrientation(LinearLayout.VERTICAL);
        hc.setPadding(dp(16), 0, 0, 0);
        hc.addView(label("Memory"));
        ramBig = single(text("…", 24, t.on, true));
        hc.addView(ramBig);
        ramSub = text("", 13, t.dim, false);
        hc.addView(ramSub);
        ramSpark = new Spark(this, t.accent, 100);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(44));
        sp.topMargin = dp(10);
        hc.addView(ramSpark, sp);
        hero.addView(hc, new LinearLayout.LayoutParams(0, -2, 1f));
        add(hero, 8);

        // Pin switch
        LinearLayout pin = new LinearLayout(this);
        pin.setOrientation(LinearLayout.VERTICAL);
        pin.setPadding(dp(18), dp(8), dp(18), dp(12));
        pin.setBackground(round(24, t.surface));
        pinSwitch = styledSwitch("Pin to status bar");
        pinSwitch.setChecked(RamService.running);
        pinSwitch.setOnCheckedChangeListener((x, on) -> {
            if (on == RamService.running) return;
            pinHold = SystemClock.uptimeMillis() + 2000;
            p.edit().putBoolean("on", on).apply();
            if (on) RamService.start(this); else stopService(new Intent(this, RamService.class));
            h.postDelayed(this::refresh, 300);
        });
        pin.addView(pinSwitch);
        pin.addView(text("Live stats in your notification and status bar, alerts and widget updates.", 12, t.dim, false));
        add(pin, 12);

        LinearLayout r = hrow();
        tCpu = tile(r, "CPU", true, 100);
        tBat = tile(r, "Battery", false, -1);
        r = hrow();
        tNet = tile(r, "Network", true, 0);

        if (BuildConfig.SUGGESTIONS) buildSuggestion();

        LinearLayout c = card("At a glance");
        vSto = row(c, "Storage free");
        vUp = row(c, "Uptime");
        row(c, "Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
    }

    private void buildHardware() {
        page = pages[1];
        LinearLayout btns = new LinearLayout(this);
        btns.addView(button("Copy report", v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("RAM Watch report", report()));
            Toast.makeText(this, "Device report copied", Toast.LENGTH_SHORT).show();
        }), new LinearLayout.LayoutParams(0, dp(44), 1f));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, dp(44), 1f);
        sl.leftMargin = dp(12);
        btns.addView(button("Share", v -> {
            Intent s = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report());
            startActivity(Intent.createChooser(s, "Share device report"));
        }), sl);
        add(btns, 8);

        LinearLayout c = card("Device");
        row(c, "Model", Build.MANUFACTURER + " " + Build.MODEL);
        row(c, "Codename", Build.DEVICE);
        row(c, "Board", Build.BOARD);
        row(c, "Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        row(c, "Security patch", Build.VERSION.SECURITY_PATCH);
        row(c, "Kernel", System.getProperty("os.version"));

        c = card("CPU / SoC");
        if (Build.VERSION.SDK_INT >= 31) row(c, "SoC", Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL);
        row(c, "Hardware", Build.HARDWARE);
        row(c, "Cores", String.valueOf(Stats.cores()));
        row(c, "ABI", Build.SUPPORTED_ABIS[0]);
        row(c, "Clock range", Stats.clockRange());
        vCpuTemp = row(c, "Temperature");
        int n = Stats.cores();
        vCore = new TextView[n];
        barCore = new ProgressBar[n];
        coreMax = new long[n];
        for (int i = 0; i < n; i++) {
            coreMax[i] = Stats.maxFreq(i);
            coreRow(c, i);
        }

        c = card("GPU");
        String[] g = Stats.gpu();
        row(c, "Renderer", g == null ? null : g[0]);
        row(c, "Vendor", g == null ? null : g[1]);
        row(c, "OpenGL ES", g == null ? null : g[2]);
        vGpuLoad = row(c, "Load");

        DisplayMetrics dm = new DisplayMetrics();
        Display d = getWindowManager().getDefaultDisplay();
        d.getRealMetrics(dm);
        c = card("Display");
        row(c, "Resolution", dm.widthPixels + " × " + dm.heightPixels);
        row(c, "Density", dm.densityDpi + " dpi");
        row(c, "Refresh rate", Math.round(d.getRefreshRate()) + " Hz");

        am.getMemoryInfo(mi);
        c = card("Memory");
        row(c, "Total RAM", Stats.gb(mi.totalMem));
        row(c, "Total storage", Stats.gb(Stats.storage()[0]));
    }

    private void buildBattery() {
        page = pages[2];
        LinearLayout hero = new LinearLayout(this);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(18), dp(18), dp(18), dp(18));
        hero.setBackground(round(28, t.surface));
        batRing = new Ring(this, t.track, t.on, t.dim);
        hero.addView(batRing, new LinearLayout.LayoutParams(dp(128), dp(128)));
        LinearLayout hc = new LinearLayout(this);
        hc.setOrientation(LinearLayout.VERTICAL);
        hc.setPadding(dp(16), 0, 0, 0);
        hc.addView(label("Temperature"));
        batTempVal = text("…", 24, t.on, true);
        hc.addView(batTempVal);
        batTempSub = text("", 13, t.dim, false);
        hc.addView(batTempSub);
        batTempSpark = new Spark(this, t.accent, 60);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(44));
        sp.topMargin = dp(10);
        hc.addView(batTempSpark, sp);
        hero.addView(hc, new LinearLayout.LayoutParams(0, -2, 1f));
        add(hero, 8);

        LinearLayout c = card("Usage");
        vDrain = row(c, "Drain rate");
        vLeft = row(c, "Time left");
        vAvg = row(c, "Measured average");
        note(c, "Drain rate is live, from the current the battery reports. The measured average needs RAM Watch pinned and a 2% drop.");

        c = card("Time on battery");
        vSesTot = row(c, "Since unplugged");
        vSesOn = row(c, "Screen on");
        vSesOff = row(c, "Screen off");
        note(c, "Each 1% used is counted against whether the screen was on or off. Tracked while RAM Watch is pinned.");

        c = card("Battery level, last 24 hours");
        histSpark = new Spark(this, t.accent, 100, RamService.HISTORY);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, dp(72));
        hl.topMargin = dp(8);
        c.addView(histSpark, hl);
        vHistNote = text("", 12, t.dim, false);
        vHistNote.setPadding(0, dp(6), 0, dp(4));
        c.addView(vHistNote);
        c = card("Details");
        vBatStat = row(c, "Status");
        vBatHealth = row(c, "Health");
        vBatV = row(c, "Voltage");
        vBatCur = row(c, "Current");
        vBatTech = row(c, "Technology");
        vCap = row(c, "Capacity");
    }

    private void buildNetwork() {
        page = pages[3];
        LinearLayout r = hrow();
        tDown = tile(r, "Download", true, 0);
        tUp = tile(r, "Upload", false, 0);
        LinearLayout c = card("Today");
        vDayWifi = row(c, "Wi-Fi and other");
        vDayMob = row(c, "Mobile data");
        vDayTot = row(c, "Total");
        note(c, "Counted while RAM Watch is pinned or open.");
        c = card("Connection");
        vNetType = row(c, "Type");
        vBwD = row(c, "Est. downlink");
        vBwU = row(c, "Est. uplink");
        vRx = row(c, "Received since boot");
        vTx = row(c, "Sent since boot");
        c = card("Wi-Fi");
        vWifiSig = row(c, "Signal");
        vWifiLink = row(c, "Link speed");
        vWifiFreq = row(c, "Band");
        c = card("Cellular");
        vCellSig = row(c, "Signal");
        vOp = row(c, "Operator");
    }

    private void buildSettings() {
        page = pages[4];
        LinearLayout c = card("Appearance");
        radios(c, "theme", Theme.NAMES, Theme.SYSTEM, null, this::recreate);
        note(c, "On Android 12 and newer, the colours follow your wallpaper.");

        c = card("Status bar icon");
        note(c, "Shows a live value next to the clock, as a small icon.");
        radios(c, "sb", Stats.SB, 0, null, null);
        note(c, "OnePlus, Oppo, Realme and Xiaomi show the app logo instead. Turn this on to draw the value as text in the status bar:");
        sbtSwitch = overlaySwitch("Show as text in status bar", "sbt");
        c.addView(sbtSwitch);
        sub(c, "Text position");
        radios(c, "sbt_pos", new String[]{"Left", "Centre", "Right"}, 1, null, null);
        slider(c, "sbt_off", 12, 0, 45, "Shift right (move it clear of the camera and icons)", "%");

        c = card("Floating overlay (over games & apps)");
        ovSwitch = overlaySwitch("Show overlay", "ov");
        c.addView(ovSwitch);
        Switch drag = prefSwitch("Drag to move", "ov_drag", false);
        c.addView(drag);
        note(c, "While this is on you can drag the overlay with a finger. Turn it off afterwards so touches pass through to your game.");
        sub(c, "Position");
        radios(c, "ov_pos", Stats.OV_POS, 2, null, null);
        slider(c, "ov_x", 0, 0, 90, "Move sideways (away from the edge; right of centre)", "%");
        slider(c, "ov_y", 0, 0, 90, "Move down", "%");
        sub(c, "Size");
        radios(c, "ov_size", new String[]{"Small", "Normal", "Large"}, 1, null, null);
        slider(c, "ov_alpha", 80, 30, Build.VERSION.SDK_INT >= 31 ? 80 : 100, "Opacity", "%");
        sub(c, "Show");
        checks(c, Stats.OV);
        note(c, "FPS shows how fast the screen is refreshing. Android only lets privileged (root/Shizuku) apps read a game's exact frame rate.");

        c = card("Notification shows");
        checks(c, Stats.OPTS);
        note(c, "The first ticked item becomes the notification title.");

        c = card("Battery alerts");
        c.addView(prefSwitch("Tell me when charged to my limit", "al_chg", false));
        slider(c, "al_lim", 80, 50, 100, "Charge limit", "%");
        c.addView(prefSwitch("Warn me when the battery gets hot", "al_hot", false));
        radios(c, "al_temp", new String[]{"40 °C", "42 °C", "45 °C"}, 42, new int[]{40, 42, 45}, null);
        note(c, "Alerts work while RAM Watch is pinned.");

        c = card("Update interval");
        radios(c, "iv", new String[]{"1 second", "2 seconds (recommended)", "5 seconds (battery saver)"}, 2, new int[]{1, 2, 5}, null);

        c = card("Widget & Quick Settings");
        note(c, "Add the RAM Watch widget from your home screen's widget list. Two Quick Settings tiles are available when you edit your quick settings: RAM Watch (pin) and Game overlay.");
        if (Build.VERSION.SDK_INT >= 33) {
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(44));
            bl.topMargin = dp(10);
            c.addView(button("Add Quick Settings tile", v -> addTile()), bl);
        }

        if (BuildConfig.SUGGESTIONS) {
            c = card("Suggestions");
            CheckBox sg = new CheckBox(this);
            sg.setText("Show helpful product suggestions when a problem is detected");
            sg.setTextColor(t.on);
            sg.setButtonTintList(checkTint());
            sg.setChecked(p.getBoolean("sugg", true));
            sg.setOnCheckedChangeListener((x, on) -> p.edit().putBoolean("sugg", on).apply());
            c.addView(sg);
            note(c, "At most one card, only on the Home tab. Links may earn us a small commission at no cost to you. Nothing is tracked.");
        }

        c = card("About");
        row(c, "Version", BuildConfig.VERSION_NAME);
        row(c, "Licence", "GPL-3.0 (open source)");
        link(c, "View source code on GitHub", Config.REPO);
        link(c, "Report a bug or request a feature", Config.ISSUES);
        link(c, "Need a custom app or overlay? Get in touch", Config.CUSTOM_APP);
        if (!Config.SUPPORT_URL.isEmpty()) link(c, "Support the developer", Config.SUPPORT_URL);
        note(c, "Free forever. No ads, no subscriptions, no tracking.");
    }

    // Android 13+: ask the system to add the pin tile to Quick Settings
    private void addTile() {
        if (Build.VERSION.SDK_INT < 33) return;
        StatusBarManager sbm = getSystemService(StatusBarManager.class);
        sbm.requestAddTileService(new ComponentName(this, PinTile.class), "RAM Watch",
                Icon.createWithResource(this, R.drawable.ic_ram), getMainExecutor(), res -> { });
    }

    // ---------- Live refresh ----------

    private void refresh() {
        if (SystemClock.uptimeMillis() > pinHold) pinSwitch.setChecked(RamService.running);
        switch (current) {
            case 0: refreshHome(); break;
            case 1: refreshHardware(); break;
            case 2: refreshBattery(); break;
            case 3: refreshNetwork(); break;
        }
    }

    private void refreshHome() {
        am.getMemoryInfo(mi);
        int used = (int) ((mi.totalMem - mi.availMem) * 100 / mi.totalMem);
        int rc = t.level(used, 70, 90);
        ramRing.set(used, used + "%", "used", rc);
        ramBig.setText(Stats.gb(mi.availMem));
        ramSub.setText("free of " + Stats.gb(mi.totalMem) + (mi.lowMemory ? " · memory is low" : ""));
        ramSpark.setColor(rc);
        ramSpark.add(used);
        int l = Stats.cpuLoad();
        long f = Stats.avgFreqMHz();
        set(tCpu, l < 0 ? "n/a" : l + "%", f > 0 ? f + " MHz avg" : Stats.cores() + " cores", Math.max(l, 0), t.level(l, 70, 90));
        Intent bi = Stats.battery(this);
        if (bi != null) {
            int pct = Stats.batPct(bi);
            set(tBat, pct + "%", Stats.fmt1(Stats.batTemp(bi)) + "°C" + (Stats.charging(bi) ? " · charging" : ""), pct, batColor(pct));
        }
        net.sample();
        set(tNet, Stats.shortSpeed(net.down) + "/s", "↑ " + Stats.speed(net.up), net.down, t.accent);
        if (sugCard != null) updateSuggestion();
        long[] s = Stats.storage();
        vSto.setText(Stats.gb(s[1]) + " / " + Stats.gb(s[0]));
        vUp.setText(Stats.uptime());
    }

    private void refreshHardware() {
        float ct = Stats.cpuTemp();
        vCpuTemp.setText(ct <= 0 ? "n/a (restricted)" : Stats.fmt1(ct) + " °C");
        int gl = Stats.gpuLoad();
        vGpuLoad.setText(gl < 0 ? "n/a (restricted)" : gl + "%");
        for (int i = 0; i < vCore.length; i++) {
            long f = Stats.curFreq(i);
            vCore[i].setText(f > 0 ? (f / 1000) + " MHz" : "idle/offline");
            barCore[i].setProgress(f > 0 && coreMax[i] > 0 ? (int) (f * 100 / coreMax[i]) : 0);
        }
    }

    private void refreshBattery() {
        Intent bi = Stats.battery(this);
        if (bi == null) return;
        int pct = Stats.batPct(bi);
        float tp = Stats.batTemp(bi);
        boolean chg = Stats.charging(bi);
        int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        batRing.set(pct, pct + "%", st == BatteryManager.BATTERY_STATUS_FULL ? "full" : chg ? "charging"
                : Stats.plugged(bi) ? "plugged in" : "on battery", batColor(pct));
        batTempVal.setText(Stats.fmt1(tp) + " °C");
        batTempSub.setText(tp >= 40 ? "Hot" : tp >= 35 ? "Warm" : "Normal");
        batTempSpark.setColor(t.level(tp, 35, 40));
        batTempSpark.add(tp);

        boolean plugged = Stats.plugged(bi) || chg;
        int ma = Stats.currentMa(bm);
        int left = Drain.counterMah(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER));
        int full = Drain.fullMah(left, pct);
        if (full == 0) { full = Stats.designMah(this); if (full > 0 && pct >= 0) left = full * pct / 100; }
        int plugState = plugged ? 1 : 0;
        if (plugState != lastPlugState) { curSmooth.reset(); lastPlugState = plugState; }
        int sma = ma > 0 ? Math.round(curSmooth.add(ma)) : 0;
        float live = Drain.pctPerHour(sma, full);

        // Time on battery, screen on / off (saved by the service; the time since its last save is added here)
        long now = System.currentTimeMillis();
        boolean sOn = p.getBoolean("ss_on", false);
        long onMs = p.getLong("ss_onms", 0) + (sOn && RamService.running ? Math.max(0, now - p.getLong("ss_at", now)) : 0);
        long offMs = p.getLong("ss_offms", 0);
        int ond = p.getInt("ss_ond", 0), offd = p.getInt("ss_offd", 0);
        float sesRate = sOn ? Drain.Session.rate(ond + offd, onMs + offMs) : 0;
        if (p.getLong("ss_since", 0) == 0) {
            String m = RamService.running ? (plugged ? "Starts when you unplug" : "Starting…") : "Pin RAM Watch to track";
            vSesTot.setText(m); vSesOn.setText("—"); vSesOff.setText("—");
        } else {
            vSesTot.setText(Drain.hm(onMs + offMs) + " · " + (ond + offd) + "% used" + (sOn ? "" : " (last time)"));
            vSesOn.setText(part(onMs, ond));
            vSesOff.setText(part(offMs, offd));
        }
        String lh = p.getString("lh", "");
        if (!lh.equals(histShown)) {
            histShown = lh;
            float[] hv = Drain.parseHistory(lh);
            histSpark.setValues(hv);
            vHistNote.setText(hv.length < 2 ? (RamService.running ? "Recording: a point every 10 minutes." : "Pin RAM Watch to record the level.")
                    : "Lowest " + (int) min(hv) + "%, highest " + (int) max(hv) + "%. A point every 10 minutes while pinned.");
        }

        float avg = p.getFloat("dr", 0);
        boolean recent = System.currentTimeMillis() - p.getLong("dr_at", 0) < 6 * 3_600_000L;
        if (plugged) vAvg.setText("Paused while plugged in");
        else if (avg > 0 && recent) vAvg.setText(Drain.rate(avg));
        else if (RamService.running) vAvg.setText("Measuring…");
        else vAvg.setText("Pin RAM Watch to measure");

        if (chg) {
            vDrain.setText(sma > 0 ? "Charging at " + sma + " mA" : "Charging");
            long ms = Build.VERSION.SDK_INT >= 28 ? bm.computeChargeTimeRemaining() : -1;
            float h = ms > 0 ? ms / 3_600_000f : sma > 0 && full > 0 ? (full - left) / (float) sma : -1;
            vLeft.setText(pct >= 100 ? "Full" : h > 0 ? "Full in " + Drain.duration(h) : "—");
        } else if (plugged) {
            vDrain.setText("Plugged in, not charging");
            vLeft.setText("—");
        } else {
            float r = live > 0 ? live : avg > 0 && recent ? avg : sesRate;
            if (live > 0) vDrain.setText(Drain.rate(live) + " · " + sma + " mA");
            else if (sma > 0) vDrain.setText(sma + " mA");
            else vDrain.setText(r > 0 ? Drain.rate(r) : RamService.running ? "Measuring…" : "Pin RAM Watch to measure");
            vLeft.setText(r > 0 ? Drain.duration(Drain.hoursLeft(pct, r)) : "—");
        }

        vBatStat.setText(Stats.status(bi));
        vBatHealth.setText(Stats.health(bi));
        int mv = Drain.millivolts(bi.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0));
        vBatV.setText(mv > 0 ? mv + " mV" : "n/a");
        String tech = bi.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        vBatTech.setText(tech == null || tech.isEmpty() ? "n/a" : tech);
        vBatCur.setText(ma == 0 ? "n/a" : ma + " mA" + (chg ? " (charging)" : plugged ? "" : " (discharging)"));
        vCap.setText(full > 0 ? full + " mAh" + (left > 0 && pct >= 0 ? " (" + left + " mAh left)" : "") : "n/a");
    }

    private static String part(long ms, int drop) {
        float r = Drain.Session.rate(drop, ms);
        return Drain.hm(ms) + " · " + drop + "%" + (r > 0 ? " · " + Drain.shortRate(r) : "");
    }

    private static float min(float[] a) { float m = Float.MAX_VALUE; for (float x : a) m = Math.min(m, x); return m; }
    private static float max(float[] a) { float m = 0; for (float x : a) m = Math.max(m, x); return m; }

    private void refreshNetwork() {
        net.sample();
        set(tDown, Stats.shortSpeed(net.down) + "/s", Stats.speed(net.down), net.down, t.accent);
        set(tUp, Stats.shortSpeed(net.up) + "/s", Stats.speed(net.up), net.up, t.accent);
        long[] d = Stats.today(p);
        vDayWifi.setText(d == null ? "n/a" : Stats.gb(d[0]));
        vDayMob.setText(d == null ? "n/a" : Stats.gb(d[1]));
        vDayTot.setText(d == null ? "n/a" : Stats.gb(d[0] + d[1]));
        NetworkCapabilities nc = Stats.caps(this);
        vNetType.setText(Stats.netType(nc));
        vBwD.setText(nc == null ? "n/a" : kbps(nc.getLinkDownstreamBandwidthKbps()));
        vBwU.setText(nc == null ? "n/a" : kbps(nc.getLinkUpstreamBandwidthKbps()));
        long rx = TrafficStats.getTotalRxBytes(), tx = TrafficStats.getTotalTxBytes();
        vRx.setText(rx < 0 ? "n/a" : Stats.gb(rx));
        vTx.setText(tx < 0 ? "n/a" : Stats.gb(tx));
        int[] wf = Stats.wifi(this);
        if (wf == null) {
            vWifiSig.setText("Not connected");
            vWifiLink.setText("—");
            vWifiFreq.setText("—");
        } else {
            vWifiSig.setText(wf[0] + " dBm  " + Stats.bars(wf[1]));
            vWifiLink.setText(wf[2] > 0 ? wf[2] + " Mbps" : "n/a");
            vWifiFreq.setText(wf[3] > 4900 ? "5 GHz+ (" + wf[3] + " MHz)" : "2.4 GHz (" + wf[3] + " MHz)");
        }
        int[] ce = Stats.cell(this);
        vCellSig.setText(ce == null ? "n/a" : (ce[1] != Integer.MAX_VALUE ? ce[1] + " dBm  " : "") + Stats.bars(ce[0]));
        String op = Stats.operator(this);
        vOp.setText(op == null || op.isEmpty() ? "n/a" : op);
    }

    private int batColor(int pct) { return pct <= 15 ? t.bad : pct <= 30 ? t.warn : t.good; }

    // ---------- UI helpers ----------

    private void select(int i) {
        current = i;
        for (int j = 0; j < 5; j++) {
            boolean on = j == i;
            scrolls[j].setVisibility(on ? View.VISIBLE : View.GONE);
            tabs[j].setTextColor(on ? t.on : t.dim);
            tabs[j].setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            tabIcons[j].setImageTintList(ColorStateList.valueOf(on ? t.on : t.dim));
            tabIcons[j].setBackground(on ? round(16, t.container) : null);
        }
        p.edit().putInt("tab", i).apply();
        refresh();
    }

    // Rounded surface. The glass theme adds the thin light outline of the original look.
    private GradientDrawable round(int radius, int fill) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        if (t.glass) g.setStroke(dp(1), t.outline);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private void glow(FrameLayout r, int color, int gravity, int mx, int my) {
        View v = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setColors(new int[]{color, color & 0x00FFFFFF});
        g.setGradientRadius(dp(180));
        v.setBackground(g);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(360), dp(360), gravity);
        lp.setMargins(dp(mx), dp(my), dp(mx), dp(my));
        r.addView(v, lp);
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(size);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private TextView single(TextView tv) {
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return tv;
    }

    private TextView label(String s) {
        TextView l = text(s.toUpperCase(), 11, t.accent, true);
        l.setLetterSpacing(0.1f);
        return l;
    }

    private void note(LinearLayout c, String s) {
        TextView n = text(s, 12, t.dim, false);
        n.setPadding(0, dp(4), 0, dp(4));
        c.addView(n);
    }

    private void sub(LinearLayout c, String s) {
        TextView n = text(s, 13, t.on, true);
        n.setPadding(0, dp(12), 0, dp(2));
        c.addView(n);
    }

    private void add(View v, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top);
        page.addView(v, lp);
    }

    private TextView button(String s, View.OnClickListener l) {
        TextView b = text(s, 14, t.on, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(round(22, t.container));
        b.setOnClickListener(l);
        return b;
    }

    private LinearLayout hrow() {
        LinearLayout r = new LinearLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        page.addView(r, lp);
        return r;
    }

    // Live tile. sparkMax > 0: fixed-scale graph; 0: auto-scale graph; < 0: level bar instead of a graph
    private Tile tile(LinearLayout parent, String label, boolean first, float sparkMax) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        c.setBackground(round(24, t.surface));
        c.addView(label(label));
        Tile tl = new Tile();
        tl.val = single(text("…", 24, t.on, true));
        c.addView(tl.val);
        tl.sub = single(text("", 12, t.dim, false));
        c.addView(tl.sub);
        if (sparkMax >= 0) {
            tl.spark = new Spark(this, t.accent, sparkMax);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(36));
            sp.topMargin = dp(8);
            c.addView(tl.spark, sp);
        } else {
            tl.bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            tl.bar.setMax(100);
            tl.bar.setProgressBackgroundTintList(ColorStateList.valueOf(t.track));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(8));
            bp.topMargin = dp(22);
            bp.bottomMargin = dp(14);
            c.addView(tl.bar, bp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        if (!first) lp.leftMargin = dp(12);
        parent.addView(c, lp);
        return tl;
    }

    private void set(Tile tl, String val, String sub, long value, int color) {
        tl.val.setText(val);
        tl.sub.setText(sub);
        if (tl.spark != null) { tl.spark.setColor(color); tl.spark.add(value); }
        if (tl.bar != null) {
            tl.bar.setProgress((int) Math.max(0, Math.min(100, value)));
            if (color != tl.color) tl.bar.setProgressTintList(ColorStateList.valueOf(color));
        }
        tl.color = color;
    }

    // Grouped section: small caps header above a rounded card
    private LinearLayout card(String title) {
        TextView hdr = text(title.toUpperCase(), 12, t.dim, true);
        hdr.setLetterSpacing(0.08f);
        hdr.setPadding(dp(18), dp(20), dp(18), dp(6));
        page.addView(hdr);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(10), dp(18), dp(10));
        c.setBackground(round(24, t.surface));
        page.addView(c, new LinearLayout.LayoutParams(-1, -2));
        if (page == pages[1]) report.add(title);
        return c;
    }

    private TextView row(LinearLayout c, String k) { return row(c, k, "…"); }

    private TextView row(LinearLayout c, String k, String v) {
        divider(c);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(10), 0, dp(10));
        TextView a = text(k, 15, t.dim, false);
        a.setMaxWidth(getResources().getDisplayMetrics().widthPixels / 2);
        TextView b = text(v == null || v.trim().isEmpty() ? "n/a" : v, 15, t.on, false);
        b.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        b.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        r.addView(a, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, -2, 1f);
        bl.leftMargin = dp(16);
        r.addView(b, bl);
        c.addView(r);
        if (page == pages[1]) report.add(new Object[]{k, b});
        return b;
    }

    private void divider(LinearLayout c) {
        if (c.getChildCount() > 0 && c.getChildAt(c.getChildCount() - 1) instanceof LinearLayout) {
            View div = new View(this);
            div.setBackgroundColor(t.outline);
            c.addView(div, new LinearLayout.LayoutParams(-1, 1));
        }
    }

    // Per-core clock: label, small load bar (current / max clock), value
    private void coreRow(LinearLayout c, int i) {
        divider(c);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(9), 0, dp(9));
        r.addView(text("Core " + i, 15, t.dim, false), new LinearLayout.LayoutParams(dp(64), -2));
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgressTintList(ColorStateList.valueOf(t.accent));
        pb.setProgressBackgroundTintList(ColorStateList.valueOf(t.track));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, dp(6), 1f);
        pl.rightMargin = dp(12);
        r.addView(pb, pl);
        TextView v = text("…", 15, t.on, false);
        v.setGravity(Gravity.END);
        r.addView(v, new LinearLayout.LayoutParams(dp(100), -2));
        c.addView(r);
        vCore[i] = v;
        barCore[i] = pb;
        report.add(new Object[]{"Core " + i, v});
    }

    private String report() {
        StringBuilder s = new StringBuilder("RAM Watch device report\n");
        for (Object o : report) {
            if (o instanceof String) s.append("\n").append(((String) o).toUpperCase()).append('\n');
            else { Object[] r = (Object[]) o; s.append(r[0]).append(": ").append(((TextView) r[1]).getText()).append('\n'); }
        }
        return s.toString();
    }

    private ColorStateList checkTint() {
        return new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{t.accent, t.dim});
    }

    private void radios(LinearLayout c, final String key, String[] labels, int def, int[] values, final Runnable after) {
        RadioGroup g = new RadioGroup(this);
        int cur = p.getInt(key, def);
        c.addView(g);
        for (int i = 0; i < labels.length; i++) {
            RadioButton b = new RadioButton(this);
            b.setId(View.generateViewId());
            b.setText(labels[i]);
            b.setTextColor(t.on);
            b.setButtonTintList(checkTint());
            final int v = values == null ? i : values[i];
            b.setOnClickListener(x -> {
                boolean changed = p.getInt(key, def) != v;
                p.edit().putInt(key, v).apply();
                if (changed && after != null) after.run();
            });
            g.addView(b);
            if (v == cur) g.check(b.getId());
        }
    }

    private Switch styledSwitch(String label) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setTextColor(t.on);
        sw.setTextSize(16);
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(st, new int[]{t.onAccent, t.dim}));
        sw.setTrackTintList(new ColorStateList(st, new int[]{t.accent, t.track}));
        sw.setPadding(0, dp(8), 0, dp(8));
        return sw;
    }

    private Switch prefSwitch(String label, final String key, boolean def) {
        Switch sw = styledSwitch(label);
        sw.setChecked(p.getBoolean(key, def));
        sw.setOnCheckedChangeListener((x, on) -> p.edit().putBoolean(key, on).apply());
        return sw;
    }

    // ---------- Helpful suggestions (one card max, only when a real problem is seen) ----------

    private void buildSuggestion() {
        TextView hdr = text("SUGGESTION", 12, t.warn, true);
        hdr.setLetterSpacing(0.08f);
        sugCard = new LinearLayout(this);
        sugCard.setOrientation(LinearLayout.VERTICAL);
        sugCard.setPadding(dp(18), dp(14), dp(18), dp(14));
        sugCard.setBackground(round(24, t.glass ? 0x26FF9F0A : Theme.mix(t.surface, t.warn, 0.14f)));
        sugCard.addView(hdr);
        sugTitle = text("", 16, t.on, true);
        sugText = text("", 13, t.dim, false);
        sugText.setPadding(0, dp(4), 0, dp(10));
        sugCard.addView(sugTitle);
        sugCard.addView(sugText);
        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.CENTER_VERTICAL);
        TextView view = text("View options", 14, t.dark ? Color.BLACK : Color.WHITE, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(16), dp(9), dp(16), dp(9));
        GradientDrawable vb = new GradientDrawable();
        vb.setColor(t.warn);
        vb.setCornerRadius(dp(20));
        view.setBackground(vb);
        view.setOnClickListener(v -> {
            try {
                String url = "https://www.amazon.in/s?k=" + URLEncoder.encode(sugQuery, "UTF-8")
                        + (Config.AMAZON_TAG.isEmpty() ? "" : "&tag=" + Config.AMAZON_TAG);
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
            } catch (Exception ignored) { }
        });
        btns.addView(view);
        TextView no = text("Not useful", 14, t.dim, false);
        no.setPadding(dp(16), dp(8), dp(8), dp(8));
        no.setOnClickListener(v -> { p.edit().putLong("dis_" + sugId, System.currentTimeMillis()).apply(); updateSuggestion(); });
        btns.addView(no);
        TextView off = text("Hide all", 14, t.dim, false);
        off.setPadding(dp(8), dp(8), dp(8), dp(8));
        off.setOnClickListener(v -> { p.edit().putBoolean("sugg", false).apply(); updateSuggestion(); });
        btns.addView(off);
        sugCard.addView(btns);
        TextView disc = text("We may earn a commission from these links.", 11, t.dim, false);
        disc.setPadding(0, dp(8), 0, 0);
        sugCard.addView(disc);
        add(sugCard, 12);
        sugCard.setVisibility(View.GONE);
    }

    private boolean fresh(String id) {
        return System.currentTimeMillis() - p.getLong("dis_" + id, 0) > 30L * 86_400_000L;
    }

    private void updateSuggestion() {
        String id = null, title = null, body = null, q = null;
        if (p.getBoolean("sugg", true)) {
            Intent bi = Stats.battery(this);
            int health = bi == null ? -1 : bi.getIntExtra(BatteryManager.EXTRA_HEALTH, -1);
            int n = p.getInt("sig_n", 0);
            if (System.currentTimeMillis() - p.getLong("sig_hot", 0) < 3L * 86_400_000L && fresh("hot")) {
                id = "hot"; title = "Your phone has been running hot";
                body = "Battery stayed above 42°C for 5+ minutes. A clip-on cooling fan keeps games smooth and protects the battery.";
                q = "mobile cooling fan for gaming";
            } else if ((health == BatteryManager.BATTERY_HEALTH_DEAD || health == BatteryManager.BATTERY_HEALTH_OVERHEAT
                    || health == BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE) && fresh("bat")) {
                id = "bat"; title = "Battery health: " + Stats.health(bi);
                body = "Your battery is reporting a problem. A power bank keeps you going until it is serviced.";
                q = "power bank 20000mah fast charging";
            } else if (n >= 1800 && p.getInt("sig_ram", 0) * 2 >= n && fresh("ram")) {
                id = "ram"; title = "RAM is almost always full";
                body = "Memory was above 90% for most of the time we checked. Closing unused apps helps; for heavy gaming, a phone with more RAM is the real fix.";
                q = "12GB RAM smartphone gaming";
            }
        }
        sugId = id;
        sugQuery = q;
        sugCard.setVisibility(id == null ? View.GONE : View.VISIBLE);
        if (id != null) { sugTitle.setText(title); sugText.setText(body); }
    }

    private void link(LinearLayout c, String label, final String url) {
        TextView tv = text(label + "  ›", 15, t.accent, false);
        tv.setPadding(0, dp(10), 0, dp(10));
        tv.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))); } catch (Exception ignored) { }
        });
        c.addView(tv);
    }

    // Switch that needs "display over other apps"; opens the permission screen when missing
    private Switch overlaySwitch(String label, final String key) {
        Switch sw = styledSwitch(label);
        sw.setChecked(p.getBoolean(key, false) && Overlay.allowed(this));
        sw.setOnCheckedChangeListener((x, on) -> {
            if (on && !Overlay.allowed(this)) {
                p.edit().putString("ov_pending_key", key).apply();
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + getPackageName())));
                x.setChecked(false);
                return;
            }
            p.edit().putBoolean(key, on).apply();
            if (on && !RamService.running) { p.edit().putBoolean("on", true).apply(); RamService.start(this); }
        });
        return sw;
    }

    // Slider for a whole-number setting from min to max
    private void slider(LinearLayout c, final String key, int def, final int min, int max, final String label, final String unit) {
        final TextView l = text("", 13, t.dim, true);
        l.setPadding(0, dp(10), 0, 0);
        c.addView(l);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max, p.getInt(key, def)) - min));
        sb.setProgressTintList(ColorStateList.valueOf(t.accent));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(t.track));
        sb.setThumbTintList(ColorStateList.valueOf(t.accent));
        l.setText(label + ": " + (sb.getProgress() + min) + unit);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean u) {
                l.setText(label + ": " + (v + min) + unit);
                p.edit().putInt(key, v + min).apply();
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        c.addView(sb);
    }

    private void checks(LinearLayout c, String[][] opts) {
        for (int i = 0; i < opts.length; i++) {
            final String key = opts[i][0];
            CheckBox cb = new CheckBox(this);
            cb.setText(opts[i][1]);
            cb.setTextColor(t.on);
            cb.setButtonTintList(checkTint());
            cb.setChecked(Stats.on(p, opts, i));
            cb.setOnCheckedChangeListener((x, on) -> p.edit().putBoolean(key, on).apply());
            c.addView(cb);
        }
    }

    private static String kbps(int k) { return k <= 0 ? "n/a" : k >= 1000 ? (k / 1000) + " Mbps" : k + " kbps"; }

    @Override protected void onResume() {
        super.onResume();
        // The Quick Settings tile may have changed the overlay while we were away
        if (ovSwitch != null && Overlay.allowed(this)) ovSwitch.setChecked(p.getBoolean("ov", false));
        // Returning from the overlay-permission screen: switch it on if granted
        String pk = p.getString("ov_pending_key", null);
        if (pk != null) {
            p.edit().remove("ov_pending_key").apply();
            if (Overlay.allowed(this)) ("sbt".equals(pk) ? sbtSwitch : ovSwitch).setChecked(true);
        }
        h.post(tick);
    }
    @Override protected void onPause() { h.removeCallbacks(tick); super.onPause(); }
}
