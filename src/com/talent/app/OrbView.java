package com.talent.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * The glowing Jarvis-style orb, drawn entirely in code.
 * Idle: slow pulse. Listening: fast pulse, ripples, and sound bars that
 * follow your voice level. flash() plays a ring when a command runs.
 */
public class OrbView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private boolean listening = false;
    private float targetLevel = 0f; // latest voice level, 0 to 1
    private float level = 0f;       // smoothed voice level
    private long flashStart = -1;

    public OrbView(Context context) {
        super(context);
        setClickable(true);
        setContentDescription("Talent orb. Tap to speak.");
    }

    public void setListening(boolean value) {
        listening = value;
        if (!value) {
            targetLevel = 0f;
        }
        invalidate();
    }

    /** Voice loudness from 0 (quiet) to 1 (loud). */
    public void setLevel(float value) {
        targetLevel = Math.max(0f, Math.min(1f, value));
    }

    /** Plays a bright ring (used when a command runs). */
    public void flash() {
        flashStart = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        long now = SystemClock.uptimeMillis();
        float t = now / 1000f;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float base = Math.min(getWidth(), getHeight()) / 2f;

        level += (targetLevel - level) * 0.25f; // smooth it out
        float pulse = 0.5f + 0.5f * (float) Math.sin(t * (listening ? 7f : 2f));
        float spin = (t * (listening ? 200f : 60f)) % 360f;
        float strength = listening ? 1f : 0.7f;

        // 1) Soft outer glow (grows with your voice)
        float glowR = base * (0.78f + 0.14f * pulse + 0.12f * level);
        int glowAlpha = Math.min(255,
                (int) (200 * strength * (0.6f + 0.4f * pulse) + 40 * level));
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, glowR,
                new int[]{Color.argb(glowAlpha, 0, 229, 255), Color.argb(0, 0, 229, 255)},
                null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, glowR, paint);
        paint.setShader(null);

        // 2) Ripples spreading outward while listening
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        if (listening) {
            paint.setStrokeWidth(base * 0.015f);
            for (int i = 0; i < 2; i++) {
                float phase = (t * 0.7f + i * 0.5f) % 1f;
                paint.setColor(Color.argb((int) (130 * (1f - phase)), 0, 229, 255));
                canvas.drawCircle(cx, cy, base * (0.55f + 0.40f * phase), paint);
            }
        }

        // 3) Bright ring when a command runs
        if (flashStart >= 0) {
            float p = (now - flashStart) / 700f;
            if (p >= 1f) {
                flashStart = -1;
            } else {
                paint.setStrokeWidth(base * 0.035f * (1f - p) + 1f);
                paint.setColor(Color.argb((int) (230 * (1f - p)), 200, 255, 255));
                canvas.drawCircle(cx, cy, base * (0.45f + 0.5f * p), paint);
            }
        }

        // 4) Slowly rotating tick ring (like a dial)
        paint.setStrokeWidth(base * 0.012f);
        paint.setColor(Color.argb(90, 127, 246, 255));
        canvas.save();
        canvas.rotate(spin * 0.3f, cx, cy);
        float tickOuter = base * 0.82f;
        for (int i = 0; i < 60; i++) {
            float len = base * ((i % 5 == 0) ? 0.05f : 0.025f);
            canvas.drawLine(cx, cy - tickOuter, cx, cy - tickOuter + len, paint);
            canvas.rotate(6f, cx, cy);
        }
        canvas.restore();

        // 5) Sound bars around the orb (follow your voice while listening)
        float lv = listening ? (0.2f + 0.8f * level) : 0f;
        paint.setStrokeWidth(base * 0.018f);
        paint.setColor(Color.argb(210, 0, 229, 255));
        canvas.save();
        canvas.rotate(-spin * 0.2f, cx, cy);
        float barStart = base * 0.60f;
        for (int i = 0; i < 48; i++) {
            float wave = (float) Math.abs(
                    Math.sin(t * (listening ? 9f : 2.5f) + i * 1.7f)
                            * Math.sin(t * (listening ? 5f : 1.3f) + i * 0.7f));
            float len = base * (0.015f + 0.13f * lv * wave + (listening ? 0f : 0.02f * wave));
            canvas.drawLine(cx, cy - barStart, cx, cy - barStart - len, paint);
            canvas.rotate(7.5f, cx, cy);
        }
        canvas.restore();

        // 6) Main ring
        paint.setStrokeWidth(base * 0.025f);
        paint.setColor(Color.argb(150, 127, 246, 255));
        canvas.drawCircle(cx, cy, base * 0.55f, paint);

        // 7) Spinning bright arcs on the main ring
        float r1 = base * 0.55f;
        rect.set(cx - r1, cy - r1, cx + r1, cy + r1);
        paint.setStrokeWidth(base * 0.05f);
        paint.setColor(Color.argb((int) (255 * strength), 127, 246, 255));
        for (int i = 0; i < 3; i++) {
            canvas.drawArc(rect, spin + i * 120f, 50f, false, paint);
        }

        // 8) Inner arcs spinning the other way
        float r2 = base * 0.40f;
        rect.set(cx - r2, cy - r2, cx + r2, cy + r2);
        paint.setStrokeWidth(base * 0.03f);
        paint.setColor(Color.argb(200, 0, 229, 255));
        for (int i = 0; i < 4; i++) {
            canvas.drawArc(rect, -spin * 1.5f + i * 90f, 30f, false, paint);
        }

        // 9) Three small dots orbiting the outside
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(220, 200, 255, 255));
        for (int i = 0; i < 3; i++) {
            double angle = Math.toRadians(spin * 1.3f + i * 120f);
            float x = cx + (float) Math.cos(angle) * base * 0.90f;
            float y = cy + (float) Math.sin(angle) * base * 0.90f;
            canvas.drawCircle(x, y, base * 0.018f, paint);
        }

        // 10) Bright core (swells with your voice)
        float coreR = base * 0.20f * (0.9f + 0.1f * pulse + 0.15f * level);
        paint.setShader(new RadialGradient(cx, cy, coreR,
                new int[]{Color.WHITE, Color.argb(255, 0, 229, 255)},
                null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, coreR, paint);
        paint.setShader(null);

        postInvalidateOnAnimation(); // draw the next frame
    }
}
