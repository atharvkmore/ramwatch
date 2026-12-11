package com.ramwatch;

import android.app.ActivityManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.*;
import android.widget.RemoteViews;

// Home-screen widget: RAM, CPU and battery. Refreshed by the service every ~15 updates while pinned.
public class Widget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { push(c, -1, 0, 0, -1, null); }

    static void push(Context c, int usedPct, long avail, long total, int cpu, Intent bat) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, Widget.class));
        if (ids == null || ids.length == 0) return;
        if (usedPct < 0 || total <= 0) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(mi);
            avail = mi.availMem;
            total = mi.totalMem;
            usedPct = (int) ((total - avail) * 100 / total);
        }
        if (cpu < 0) cpu = Stats.cpuLoad();
        if (bat == null) bat = Stats.battery(c);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.w_pct, usedPct + "% used");
        v.setTextViewText(R.id.w_free, Stats.gb(avail) + " free");
        v.setProgressBar(R.id.w_bar, 100, usedPct, false);
        v.setTextViewText(R.id.w_cpu, "CPU " + (cpu < 0 ? "--" : cpu + "%"));
        v.setTextViewText(R.id.w_bat, bat == null ? "" : "Battery " + Stats.batPct(bat) + "%");
        v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(ids, v);
    }
}
