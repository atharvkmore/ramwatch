package com.ramwatch;

import android.content.Context;
import android.graphics.*;
import android.view.View;

// Circular gauge with a big value and a small label in the middle.
final class Ring extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG),
            big = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float pct;
    private String value = "…", label = "";

    Ring(Context c, int trackColor, int textColor, int dimColor) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        for (Paint p : new Paint[]{track, arc}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(12 * d);
            p.setStrokeCap(Paint.Cap.ROUND);
        }
        track.setColor(trackColor);
        big.setColor(textColor);
        big.setTypeface(Typeface.DEFAULT_BOLD);
        big.setTextAlign(Paint.Align.CENTER);
        big.setFontFeatureSettings("tnum");
        small.setColor(dimColor);
        small.setTextAlign(Paint.Align.CENTER);
    }

    void set(float pct, String value, String label, int color) {
        this.pct = Math.max(0, Math.min(100, pct));
        this.value = value;
        this.label = label;
        arc.setColor(color);
        invalidate();
    }

    @Override protected void onDraw(Canvas cv) {
        float s = Math.min(getWidth(), getHeight()), sw = track.getStrokeWidth();
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        r.set(cx - s / 2 + sw / 2, cy - s / 2 + sw / 2, cx + s / 2 - sw / 2, cy + s / 2 - sw / 2);
        cv.drawArc(r, 135, 270, false, track);
        if (pct > 0) cv.drawArc(r, 135, 270 * pct / 100f, false, arc);
        big.setTextSize(s * 0.24f);
        small.setTextSize(s * 0.1f);
        cv.drawText(value, cx, cy + s * 0.07f, big);
        cv.drawText(label, cx, cy + s * 0.22f, small);
    }
}
