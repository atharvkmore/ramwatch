package com.ramwatch;

import android.content.Context;
import android.graphics.*;
import android.view.View;

// Tiny live graph of the last 60 samples. Drawn with a Path; no libraries.
final class Spark extends View {
    private static final int N = 60;
    private final float[] v = new float[N];
    private int n, head;
    private final float fixedMax;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path(), area = new Path();
    private int color;

    Spark(Context c, int color, float fixedMax) {
        super(c);
        this.fixedMax = fixedMax;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2f * c.getResources().getDisplayMetrics().density);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        setColor(color);
    }

    void setColor(int c) {
        if (c == color) return;
        color = c;
        line.setColor(c);
        fill.setShader(null);
        invalidate();
    }

    void add(float x) {
        v[head] = Math.max(0, x);
        head = (head + 1) % N;
        if (n < N) n++;
        invalidate();
    }

    @Override protected void onDraw(Canvas cv) {
        if (n < 2) return;
        float w = getWidth(), h = getHeight(), pad = line.getStrokeWidth();
        float max = fixedMax;
        if (max <= 0) { for (int i = 0; i < n; i++) max = Math.max(max, v[i]); max = Math.max(1, max * 1.2f); }
        if (fill.getShader() == null)
            fill.setShader(new LinearGradient(0, 0, 0, h, (color & 0x00FFFFFF) | 0x55000000, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        path.reset();
        float step = w / (N - 1), x0 = w - (n - 1) * step;
        for (int i = 0; i < n; i++) {
            float val = v[(head - n + i + N) % N];
            float x = x0 + i * step, y = pad + (h - 2 * pad) * (1 - Math.min(1, val / max));
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        area.set(path);
        area.lineTo(w, h);
        area.lineTo(x0, h);
        area.close();
        cv.drawPath(area, fill);
        cv.drawPath(path, line);
    }
}
