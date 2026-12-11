package com.ramwatch;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

// Quick Settings tile: pin or unpin RAM Watch from the notification shade.
public class PinTile extends TileService {
    @Override public void onStartListening() { show(RamService.running); }

    @Override public void onClick() {
        boolean on = !RamService.running;
        getSharedPreferences("p", 0).edit().putBoolean("on", on).apply();
        if (on) {
            try { RamService.start(this); } catch (Throwable e) { openApp(this); return; }
        } else stopService(new Intent(this, RamService.class));
        show(on);
    }

    private void show(boolean on) {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }

    // Fallback when Android won't let a tile start the service: open the app instead
    @SuppressWarnings("deprecation")
    static void openApp(TileService s) {
        Intent i = new Intent(s, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34)
            s.startActivityAndCollapse(PendingIntent.getActivity(s, 0, i, PendingIntent.FLAG_IMMUTABLE));
        else s.startActivityAndCollapse(i);
    }
}
