package com.talent.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * The HUD background: dark panel, faint grid, a scan line that sweeps down
 * the screen, and glowing corner brackets. Drawn entirely in code.
 */
public class HudBackgroundView extends View {

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bandPaint = new Paint();
    private final Paint bracketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private float bandHeight;

    public HudBackgroundView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        bandHeight = 90 * density;

        gridPaint.setColor(Color.argb(18, 127, 246, 255));
        gridPaint.setStrokeWidth(1f);

        bracketPaint.setColor(Color.argb(170, 127, 246, 255));
        bracketPaint.setStrokeWidth(2f * density);
        bracketPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        // A soft horizontal band: transparent, bright in the middle, transparent.
        bandPaint.setShader(new LinearGradient(0, 0, 0, bandHeight,
                new int[]{Color.argb(0, 0, 229, 255), Color.argb(40, 0, 229, 255),
                        Color.argb(0, 0, 229, 255)},
                null, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float t = SystemClock.uptimeMillis() / 1000f;


        // Faint grid
        float step = 32 * density;
        for (float x = 0; x < w; x += step) {
            canvas.drawLine(x, 0, x, h, gridPaint);
        }
        for (float y = 0; y < h; y += step) {
            canvas.drawLine(0, y, w, y, gridPaint);
        }

        // Scan line sweeping from top to bottom, then repeating
        float y = ((t * 0.10f) % 1f) * (h + bandHeight) - bandHeight;
        canvas.save();
        canvas.translate(0, y);
        canvas.drawRect(0, 0, w, bandHeight, bandPaint);
        canvas.restore();

        // Corner brackets
        float inset = 12 * density;
        float len = 28 * density;
        // top-left
        canvas.drawLine(inset, inset, inset + len, inset, bracketPaint);
        canvas.drawLine(inset, inset, inset, inset + len, bracketPaint);
        // top-right
        canvas.drawLine(w - inset, inset, w - inset - len, inset, bracketPaint);
        canvas.drawLine(w - inset, inset, w - inset, inset + len, bracketPaint);
        // bottom-left
        canvas.drawLine(inset, h - inset, inset + len, h - inset, bracketPaint);
        canvas.drawLine(inset, h - inset, inset, h - inset - len, bracketPaint);
        // bottom-right
        canvas.drawLine(w - inset, h - inset, w - inset - len, h - inset, bracketPaint);
        canvas.drawLine(w - inset, h - inset, w - inset, h - inset - len, bracketPaint);

        postInvalidateOnAnimation();
    }
}
