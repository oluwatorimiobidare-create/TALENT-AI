package com.talent.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Glowing analog clock with a digital display inside it. */
public class ClockView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final SimpleDateFormat dateFormat =
            new SimpleDateFormat("EEE d MMM", Locale.getDefault());

    public ClockView(Context context) {
        super(context);
        setContentDescription("Clock");
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) / 2f * 0.92f;

        Calendar cal = Calendar.getInstance();
        int h = cal.get(Calendar.HOUR_OF_DAY);
        int m = cal.get(Calendar.MINUTE);
        int s = cal.get(Calendar.SECOND);
        float secFrac = s + cal.get(Calendar.MILLISECOND) / 1000f;
        float minFrac = m + secFrac / 60f;
        float hourFrac = (h % 12) + minFrac / 60f;

        // Soft glow around the face
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, r * 1.08f,
                new int[]{Color.argb(0, 0, 229, 255), Color.argb(60, 0, 229, 255),
                        Color.argb(0, 0, 229, 255)},
                new float[]{0.65f, 0.92f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r * 1.08f, paint);
        paint.setShader(null);

        // Outer ring
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(r * 0.02f);
        paint.setColor(Color.argb(170, 127, 246, 255));
        canvas.drawCircle(cx, cy, r * 0.97f, paint);

        // Seconds progress arc (fills up as the minute goes by)
        paint.setStrokeWidth(r * 0.03f);
        paint.setColor(Color.argb(60, 0, 229, 255));
        canvas.drawCircle(cx, cy, r * 0.80f, paint);
        rect.set(cx - r * 0.80f, cy - r * 0.80f, cx + r * 0.80f, cy + r * 0.80f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(Color.argb(230, 0, 229, 255));
        canvas.drawArc(rect, -90f, secFrac * 6f, false, paint);

        // 60 tick marks (bigger every 5)
        canvas.save();
        for (int i = 0; i < 60; i++) {
            boolean hourMark = i % 5 == 0;
            paint.setStrokeWidth(hourMark ? r * 0.03f : r * 0.012f);
            paint.setColor(hourMark ? Color.argb(255, 127, 246, 255)
                    : Color.argb(110, 127, 246, 255));
            float len = hourMark ? r * 0.08f : r * 0.04f;
            canvas.drawLine(cx, cy - r * 0.92f, cx, cy - r * 0.92f + len, paint);
            canvas.rotate(6f, cx, cy);
        }
        canvas.restore();

        // Hands
        drawHand(canvas, cx, cy, hourFrac * 30f, r * 0.42f, r * 0.035f,
                Color.rgb(127, 246, 255));
        drawHand(canvas, cx, cy, minFrac * 6f, r * 0.62f, r * 0.025f,
                Color.rgb(127, 246, 255));
        drawHand(canvas, cx, cy, secFrac * 6f, r * 0.74f, r * 0.012f,
                Color.rgb(255, 82, 82));

        // Center hub
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(232, 255, 255));
        canvas.drawCircle(cx, cy, r * 0.03f, paint);

        // Digital display inside the clock
        rect.set(cx - r * 0.50f, cy + r * 0.16f, cx + r * 0.50f, cy + r * 0.62f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(200, 5, 8, 15));
        canvas.drawRoundRect(rect, r * 0.06f, r * 0.06f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(r * 0.012f);
        paint.setColor(Color.argb(150, 127, 246, 255));
        canvas.drawRoundRect(rect, r * 0.06f, r * 0.06f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        paint.setTextSize(r * 0.19f);
        paint.setColor(Color.WHITE);
        paint.setShadowLayer(r * 0.05f, 0, 0, Color.rgb(0, 229, 255));
        canvas.drawText(String.format(Locale.US, "%02d:%02d:%02d", h, m, s),
                cx, cy + r * 0.36f, paint);
        paint.clearShadowLayer();

        paint.setTypeface(Typeface.MONOSPACE);
        paint.setTextSize(r * 0.075f);
        paint.setColor(Color.argb(210, 127, 246, 255));
        canvas.drawText(dateFormat.format(cal.getTime()).toUpperCase(Locale.getDefault()),
                cx, cy + r * 0.54f, paint);

        postInvalidateDelayed(50); // about 20 frames per second
    }

    private void drawHand(Canvas canvas, float cx, float cy, float angle,
                          float length, float width, int color) {
        canvas.save();
        canvas.rotate(angle, cx, cy);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        // glow layer, then the bright thin hand on top
        paint.setStrokeWidth(width * 3f);
        paint.setColor(Color.argb(60, Color.red(color), Color.green(color),
                Color.blue(color)));
        canvas.drawLine(cx, cy, cx, cy - length, paint);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        canvas.drawLine(cx, cy, cx, cy - length, paint);
        canvas.restore();
    }
}
