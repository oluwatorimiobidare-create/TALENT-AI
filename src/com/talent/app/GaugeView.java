package com.talent.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * A glowing ring gauge: big value in the middle, small text under it, and a
 * label at the bottom. fraction is 0 to 1, or -1 when there is no data.
 */
public class GaugeView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private String label = "";
    private String value = "--";
    private String sub = "";
    private float fraction = -1f;
    private int accent = Color.rgb(0, 229, 255);

    public GaugeView(Context context) {
        super(context);
    }

    public void set(String newLabel, String newValue, String newSub, float newFraction) {
        label = newLabel;
        value = newValue;
        sub = newSub;
        fraction = newFraction;
        invalidate();
    }

    public void setAccent(int color) {
        accent = color;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float w = getWidth();
        float h = getHeight();
        float size = Math.min(w, h);
        float cx = w / 2f;
        float cy = h * 0.43f;
        float r = size * 0.30f;

        // Faint tick ring
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStrokeWidth(size * 0.008f);
        paint.setColor(Color.argb(70, 127, 246, 255));
        canvas.save();
        for (int i = 0; i < 36; i++) {
            canvas.drawLine(cx, cy - r * 1.20f, cx, cy - r * 1.12f, paint);
            canvas.rotate(10f, cx, cy);
        }
        canvas.restore();

        // Track
        paint.setStrokeWidth(size * 0.045f);
        paint.setColor(Color.argb(45, 127, 246, 255));
        canvas.drawCircle(cx, cy, r, paint);

        // Progress (glow, then bright)
        if (fraction >= 0f) {
            float sweep = 360f * Math.min(1f, fraction);
            rect.set(cx - r, cy - r, cx + r, cy + r);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(size * 0.09f);
            paint.setColor(Color.argb(60, Color.red(accent), Color.green(accent),
                    Color.blue(accent)));
            canvas.drawArc(rect, -90f, sweep, false, paint);
            paint.setStrokeWidth(size * 0.045f);
            paint.setColor(accent);
            canvas.drawArc(rect, -90f, sweep, false, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
        }

        // Text
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));

        paint.setColor(Color.WHITE);
        fit(value, r * 1.5f, size * 0.20f);
        float valueY = cy + paint.getTextSize() * 0.15f;
        if (sub.isEmpty()) {
            valueY = cy + paint.getTextSize() * 0.35f;
        }
        canvas.drawText(value, cx, valueY, paint);

        paint.setTypeface(Typeface.MONOSPACE);
        if (!sub.isEmpty()) {
            paint.setColor(Color.argb(210, 127, 246, 255));
            fit(sub, r * 1.5f, size * 0.075f);
            canvas.drawText(sub, cx, cy + r * 0.58f, paint);
        }

        paint.setColor(Color.argb(235, 127, 246, 255));
        fit(label, w * 0.9f, size * 0.085f);
        canvas.drawText(label, cx, h * 0.93f, paint);
    }

    /** Shrinks the text size until it fits in maxWidth. */
    private void fit(String text, float maxWidth, float startSize) {
        paint.setTextSize(startSize);
        float textWidth = paint.measureText(text);
        if (textWidth > maxWidth && textWidth > 0) {
            paint.setTextSize(startSize * maxWidth / textWidth);
        }
    }
}
