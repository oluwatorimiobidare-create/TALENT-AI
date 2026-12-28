package com.talent.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** A small glowing line graph of recent values (oldest on the left). */
public class SparkView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] data = new float[40];
    private int count = 0;

    public SparkView(Context context) {
        super(context);
    }

    public void add(float value) {
        if (count < data.length) {
            data[count++] = value;
        } else {
            System.arraycopy(data, 1, data, 0, data.length - 1);
            data[data.length - 1] = value;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();

        // Baseline
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(Color.argb(60, 127, 246, 255));
        canvas.drawLine(0, h - 2f, w, h - 2f, paint);

        if (count < 2) {
            return;
        }

        float max = 1f; // graph never zooms in below 1 Mbps
        for (int i = 0; i < count; i++) {
            max = Math.max(max, data[i]);
        }

        Path line = new Path();
        Path fill = new Path();
        float firstX = 0;
        float lastX = 0;
        for (int i = 0; i < count; i++) {
            float x = w * (data.length - count + i) / (data.length - 1);
            float y = h - 4f - (data[i] / max) * (h - 8f);
            if (i == 0) {
                line.moveTo(x, y);
                fill.moveTo(x, h);
                fill.lineTo(x, y);
                firstX = x;
            } else {
                line.lineTo(x, y);
                fill.lineTo(x, y);
            }
            lastX = x;
        }
        fill.lineTo(lastX, h);
        fill.lineTo(firstX, h);
        fill.close();

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, h,
                Color.argb(90, 0, 229, 255), Color.argb(0, 0, 229, 255),
                Shader.TileMode.CLAMP));
        canvas.drawPath(fill, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(Color.rgb(127, 246, 255));
        canvas.drawPath(line, paint);
    }
}
