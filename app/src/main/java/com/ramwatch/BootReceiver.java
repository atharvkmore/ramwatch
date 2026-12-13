package com.ramwatch;

import android.content.*;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        // Also after an app update, which stops the running service
        String a = i.getAction();
        if ((Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a))
                && c.getSharedPreferences("p", 0).getBoolean("on", false))
            try { RamService.start(c); } catch (Throwable ignored) { } // Android may refuse; the app restarts it when opened
    }
}
