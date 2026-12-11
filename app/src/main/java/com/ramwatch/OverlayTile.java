package com.ramwatch;

import android.content.SharedPreferences;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

// Quick Settings tile: show or hide the game overlay.
public class OverlayTile extends TileService {
    @Override public void onStartListening() { show(isOn()); }

    private boolean isOn() {
        return RamService.running && Overlay.allowed(this) && getSharedPreferences("p", 0).getBoolean("ov", false);
    }

    @Override public void onClick() {
        if (!Overlay.allowed(this)) { PinTile.openApp(this); return; } // permission is granted from the app
        SharedPreferences p = getSharedPreferences("p", 0);
        boolean on = !isOn();
        p.edit().putBoolean("ov", on).apply();
        if (on && !RamService.running) {
            p.edit().putBoolean("on", true).apply();
            try { RamService.start(this); } catch (Throwable e) { PinTile.openApp(this); return; }
        }
        show(on);
    }

    private void show(boolean on) {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }
}
