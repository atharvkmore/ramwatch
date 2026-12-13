package com.ramwatch;

import java.util.Locale;

// Battery drain maths. No Android classes here, so it can be tested on a PC.
final class Drain {
    private Drain() { }

    // BATTERY_PROPERTY_CURRENT_NOW is in µA by spec, but some phones report mA.
    // Returns the size of the current in mA, or 0 when the phone does not report it.
    static int currentMa(int raw) {
        if (raw == Integer.MIN_VALUE || raw == Integer.MAX_VALUE || raw == 0) return 0;
        long a = Math.abs((long) raw);
        return (int) (a >= 10_000 ? a / 1000 : a);
    }

    // Charge counter (µAh by spec, mAh on some phones) in mAh, or 0 when unknown
    static int counterMah(long raw) {
        if (raw <= 0 || raw == Integer.MIN_VALUE || raw == Long.MIN_VALUE) return 0;
        return (int) (raw >= 200_000 ? raw / 1000 : raw);
    }

    // Full capacity in mAh worked out from the charge left and the level, or 0 when it can't be trusted
    static int fullMah(int remainingMah, int pct) {
        if (remainingMah <= 0 || pct < 5 || pct > 100) return 0;
        long full = (long) remainingMah * 100 / pct;
        return full >= 500 && full <= 40_000 ? (int) full : 0;
    }

    // Voltage in mV (some phones report volts)
    static int millivolts(int raw) { return raw > 0 && raw < 100 ? raw * 1000 : raw; }

    // % of a full battery used per hour at this current
    static float pctPerHour(int ma, int fullMah) { return ma <= 0 || fullMah <= 0 ? 0 : ma * 100f / fullMah; }

    // Hours until empty at this rate (% per hour)
    static float hoursLeft(int pct, float rate) { return rate <= 0 || pct < 0 ? -1 : pct / rate; }

    static String duration(float hours) {
        if (hours < 0 || Float.isNaN(hours) || Float.isInfinite(hours)) return "—";
        long m = Math.round(hours * 60);
        if (m < 1) return "under a minute";
        if (m >= 7 * 24 * 60) return "over a week";
        if (m >= 48 * 60) return String.format(Locale.US, "about %d days %d h", m / 1440, m % 1440 / 60);
        if (m < 60) return "about " + m + " min";
        return "about " + (m / 60) + " h " + (m % 60) + " min";
    }

    // Elapsed time, e.g. "3 h 10 min" or "25 min"
    static String hm(long ms) {
        long m = Math.max(0, ms) / 60_000L;
        return m < 60 ? m + " min" : (m / 60) + " h " + (m % 60) + " min";
    }

    static String shortRate(float r) { return String.format(Locale.US, r < 10 ? "%.1f%%/h" : "%.0f%%/h", r); }

    static String rate(float r) { return String.format(Locale.US, r < 10 ? "%.1f%% per hour" : "%.0f%% per hour", r); }

    // Smooths a noisy reading (exponential moving average)
    static final class Smooth {
        private float v;
        private boolean has;
        private final float k;
        Smooth(float k) { this.k = k; }
        float add(float x) { v = has ? v + k * (x - v) : x; has = true; return v; }
        void reset() { has = false; v = 0; }
    }

    // Time on battery since the last unplug, split by screen on and screen off.
    // Each 1% the level drops is counted against whatever the screen was doing at the time.
    static final class Session {
        boolean on;            // true while unplugged and tracking
        boolean screenOn = true;
        long since, lastT, onMs, offMs;
        int startPct = -1, lastPct = -1, onDrop, offDrop;

        void start(int pct, long now) {
            on = true; since = now; lastT = now; startPct = pct; lastPct = pct;
            onMs = 0; offMs = 0; onDrop = 0; offDrop = 0;
        }

        // Charging ends the session; its numbers are kept to show as "last time on battery"
        void stop(long now) { if (on) { accrue(now); on = false; } }

        private void accrue(long now) {
            if (on && now > lastT) { if (screenOn) onMs += now - lastT; else offMs += now - lastT; }
            lastT = now;
        }

        void screen(boolean isOn, long now) { accrue(now); screenOn = isOn; }

        // Feed the battery level. Returns true when something worth saving changed.
        boolean level(int pct, boolean plugged, long now) {
            if (pct < 0) return false;
            if (plugged) { boolean was = on; stop(now); return was; }
            if (!on || pct > lastPct + 1) { start(pct, now); return true; } // new unplug, or it charged while we weren't looking
            accrue(now);
            if (pct >= lastPct) return false;
            if (screenOn) onDrop += lastPct - pct; else offDrop += lastPct - pct;
            lastPct = pct;
            return true;
        }

        long onMs(long now) { return onMs + (on && screenOn && now > lastT ? now - lastT : 0); }
        long offMs(long now) { return offMs + (on && !screenOn && now > lastT ? now - lastT : 0); }
        int used() { return onDrop + offDrop; }

        // Average % per hour over the whole session; 0 until at least 2% has gone
        float rate(long now) {
            long ms = onMs(now) + offMs(now);
            return used() < 2 || ms < 60_000L ? 0 : used() * 3_600_000f / ms;
        }

        static float rate(int drop, long ms) { return drop <= 0 || ms < 60_000L ? 0 : drop * 3_600_000f / ms; }
    }

    // Battery level history as comma-separated values, oldest first, at most max entries
    static String appendHistory(String csv, int pct, int max) {
        String s = csv == null || csv.isEmpty() ? String.valueOf(pct) : csv + "," + pct;
        int n = 1;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == ',') n++;
        while (n-- > max) s = s.substring(s.indexOf(',') + 1);
        return s;
    }

    static float[] parseHistory(String csv) {
        if (csv == null || csv.isEmpty()) return new float[0];
        String[] a = csv.split(",");
        float[] f = new float[a.length];
        int k = 0;
        for (String x : a) { try { f[k] = Integer.parseInt(x.trim()); k++; } catch (NumberFormatException ignored) { } }
        return k == f.length ? f : java.util.Arrays.copyOf(f, k);
    }

    // Measured drain: % lost per hour while unplugged, over a window of at least 10 minutes and 2%.
    // The window restarts on charging, when the level goes up, or 2 hours after it opened.
    static final class Window {
        static final long MIN_MS = 10 * 60_000L, MAX_MS = 2 * 3_600_000L;
        int l0 = -1;
        long t0;
        float rate;   // last measured % per hour (0 = none yet)
        long at;      // when it was measured

        // Returns true when a new rate was measured
        boolean update(int pct, boolean plugged, long now) {
            if (pct < 0) return false;
            if (plugged) { l0 = -1; return false; }
            if (l0 < 0 || pct > l0 || now < t0) { l0 = pct; t0 = now; return false; }
            if (l0 - pct >= 2 && now - t0 >= MIN_MS) {
                rate = (l0 - pct) * 3_600_000f / (now - t0);
                at = now;
                if (now - t0 > MAX_MS) { l0 = pct; t0 = now; }
                return true;
            }
            return false;
        }
    }
}
