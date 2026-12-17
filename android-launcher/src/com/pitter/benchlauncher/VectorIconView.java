package com.pitter.benchlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Lightweight vector icon view drawn with Canvas primitives (API 15 compatible). */
public class VectorIconView extends View {
    public static final int ICON_PC = 1;
    public static final int ICON_FILE = 2;
    public static final int ICON_READ = 3;
    public static final int ICON_VIDEO = 4;
    public static final int ICON_IMAGE = 5;
    public static final int ICON_TV = 6;
    public static final int ICON_GEAR = 7;
    public static final int ICON_BACK = 8;
    public static final int ICON_WIFI = 9;
    public static final int ICON_BATTERY = 10;
    public static final int ICON_BOOK_DOC = 11;
    public static final int ICON_PLAY_CIRCLE = 12;

    private final int iconType;
    private int color;
    private int accentColor;
    private boolean stateActive = true;
    private int batteryLevel = 100;
    private boolean batteryCharging = false;

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rectF = new RectF();
    private final Path path = new Path();

    public VectorIconView(Context context, int iconType, int color, int accentColor) {
        super(context);
        this.iconType = iconType;
        this.color = color;
        this.accentColor = accentColor;
    }

    public void setIconColor(int color) {
        this.color = color;
        invalidate();
    }

    public void setAccentColor(int accentColor) {
        this.accentColor = accentColor;
        invalidate();
    }

    public void setWifiConnected(boolean connected) {
        this.stateActive = connected;
        invalidate();
    }

    public void setBatteryState(int level, boolean charging) {
        this.batteryLevel = Math.max(0, Math.min(100, level));
        this.batteryCharging = charging;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float s = Math.min(w, h);
        float cx = w * 0.5f;
        float cy = h * 0.5f;

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setColor(color);

        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(color);

        switch (iconType) {
            case ICON_PC:
                drawPc(canvas, cx, cy, s);
                break;
            case ICON_FILE:
                drawFile(canvas, cx, cy, s);
                break;
            case ICON_READ:
                drawRead(canvas, cx, cy, s);
                break;
            case ICON_VIDEO:
                drawVideo(canvas, cx, cy, s);
                break;
            case ICON_IMAGE:
                drawImage(canvas, cx, cy, s);
                break;
            case ICON_TV:
                drawTv(canvas, cx, cy, s);
                break;
            case ICON_GEAR:
                drawGear(canvas, cx, cy, s);
                break;
            case ICON_BACK:
                drawBack(canvas, cx, cy, s);
                break;
            case ICON_WIFI:
                drawWifi(canvas, cx, cy, s);
                break;
            case ICON_BATTERY:
                drawBattery(canvas, cx, cy, s);
                break;
            case ICON_BOOK_DOC:
                drawBookDoc(canvas, cx, cy, s);
                break;
            case ICON_PLAY_CIRCLE:
                drawPlayCircle(canvas, cx, cy, s);
                break;
            default:
                break;
        }
    }

    private void drawPc(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(2.5f, s * 0.065f);
        strokePaint.setStrokeWidth(sw);

        float rw = s * 0.78f;
        float rh = s * 0.54f;
        float left = cx - rw * 0.5f;
        float top = cy - s * 0.34f;
        rectF.set(left, top, left + rw, top + rh);
        canvas.drawRoundRect(rectF, s * 0.08f, s * 0.08f, strokePaint);

        // Live telemetry wave inside monitor
        strokePaint.setColor(accentColor);
        strokePaint.setStrokeWidth(Math.max(2.2f, s * 0.055f));
        path.reset();
        path.moveTo(left + rw * 0.12f, top + rh * 0.60f);
        path.lineTo(left + rw * 0.30f, top + rh * 0.60f);
        path.lineTo(left + rw * 0.42f, top + rh * 0.30f);
        path.lineTo(left + rw * 0.56f, top + rh * 0.72f);
        path.lineTo(left + rw * 0.70f, top + rh * 0.42f);
        path.lineTo(left + rw * 0.88f, top + rh * 0.42f);
        canvas.drawPath(path, strokePaint);

        // Stand neck and base
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(sw);
        canvas.drawLine(cx, top + rh, cx, top + rh + s * 0.15f, strokePaint);
        canvas.drawLine(cx - s * 0.22f, top + rh + s * 0.16f, cx + s * 0.22f, top + rh + s * 0.16f, strokePaint);
    }

    private void drawFile(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(2.5f, s * 0.065f);
        strokePaint.setStrokeWidth(sw);

        float fw = s * 0.78f;
        float fh = s * 0.58f;
        float left = cx - fw * 0.5f;
        float top = cy - fh * 0.45f;

        path.reset();
        path.moveTo(left, top + fh * 0.14f);
        path.lineTo(left, top + s * 0.05f);
        path.lineTo(left + fw * 0.34f, top + s * 0.05f);
        path.lineTo(left + fw * 0.44f, top + fh * 0.18f);
        path.lineTo(left + fw, top + fh * 0.18f);
        path.lineTo(left + fw, top + fh);
        path.lineTo(left, top + fh);
        path.close();
        canvas.drawPath(path, strokePaint);

        strokePaint.setColor(accentColor);
        canvas.drawLine(left + fw * 0.20f, top + fh * 0.50f, left + fw * 0.78f, top + fh * 0.50f, strokePaint);
        canvas.drawLine(left + fw * 0.20f, top + fh * 0.70f, left + fw * 0.58f, top + fh * 0.70f, strokePaint);
    }

    private void drawRead(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(2.4f, s * 0.06f);
        strokePaint.setStrokeWidth(sw);

        float bw = s * 0.78f;
        float bh = s * 0.58f;
        float left = cx - bw * 0.5f;
        float top = cy - bh * 0.5f;

        // Open book outline
        path.reset();
        path.moveTo(cx, top + bh * 0.14f);
        path.lineTo(left + bw * 0.08f, top);
        path.lineTo(left, top + bh * 0.08f);
        path.lineTo(left, top + bh);
        path.lineTo(cx, top + bh * 0.88f);
        path.lineTo(left + bw, top + bh);
        path.lineTo(left + bw, top + bh * 0.08f);
        path.lineTo(left + bw * 0.92f, top);
        path.close();
        canvas.drawPath(path, strokePaint);
        canvas.drawLine(cx, top + bh * 0.14f, cx, top + bh * 0.88f, strokePaint);

        // Page text lines
        strokePaint.setColor(accentColor);
        strokePaint.setStrokeWidth(Math.max(2.0f, s * 0.045f));
        canvas.drawLine(left + bw * 0.14f, top + bh * 0.34f, cx - bw * 0.10f, top + bh * 0.38f, strokePaint);
        canvas.drawLine(left + bw * 0.14f, top + bh * 0.54f, cx - bw * 0.10f, top + bh * 0.58f, strokePaint);
        canvas.drawLine(cx + bw * 0.10f, top + bh * 0.38f, left + bw * 0.86f, top + bh * 0.34f, strokePaint);
        canvas.drawLine(cx + bw * 0.10f, top + bh * 0.58f, left + bw * 0.86f, top + bh * 0.54f, strokePaint);
    }

    private void drawVideo(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(2.5f, s * 0.06f);
        strokePaint.setStrokeWidth(sw);

        float vw = s * 0.78f;
        float vh = s * 0.58f;
        float left = cx - vw * 0.5f;
        float top = cy - vh * 0.5f;
        rectF.set(left, top, left + vw, top + vh);
        canvas.drawRoundRect(rectF, s * 0.10f, s * 0.10f, strokePaint);

        fillPaint.setColor(accentColor);
        float pr = s * 0.15f;
        path.reset();
        path.moveTo(cx - pr * 0.55f, cy - pr * 0.85f);
        path.lineTo(cx + pr * 0.95f, cy);
        path.lineTo(cx - pr * 0.55f, cy + pr * 0.85f);
        path.close();
        canvas.drawPath(path, fillPaint);
    }

    private void drawImage(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(2.5f, s * 0.06f);
        strokePaint.setStrokeWidth(sw);

        float iw = s * 0.76f;
        float ih = s * 0.60f;
        float left = cx - iw * 0.5f;
        float top = cy - ih * 0.5f;
        rectF.set(left, top, left + iw, top + ih);
        canvas.drawRoundRect(rectF, s * 0.09f, s * 0.09f, strokePaint);

        fillPaint.setColor(accentColor);
        canvas.drawCircle(left + iw * 0.27f, top + ih * 0.30f, s * 0.07f, fillPaint);

        strokePaint.setColor(accentColor);
        path.reset();
        path.moveTo(left + iw * 0.12f, top + ih * 0.82f);
        path.lineTo(left + iw * 0.38f, top + ih * 0.50f);
        path.lineTo(left + iw * 0.56f, top + ih * 0.70f);
        path.lineTo(left + iw * 0.72f, top + ih * 0.42f);
        path.lineTo(left + iw * 0.88f, top + ih * 0.82f);
        canvas.drawPath(path, strokePaint);
    }

    private void drawTv(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(2.5f, s * 0.06f);
        strokePaint.setStrokeWidth(sw);

        float tw = s * 0.76f;
        float th = s * 0.50f;
        float left = cx - tw * 0.5f;
        float top = cy - s * 0.12f;

        // Antennas
        canvas.drawLine(cx, top, cx - s * 0.18f, top - s * 0.22f, strokePaint);
        canvas.drawLine(cx, top, cx + s * 0.18f, top - s * 0.22f, strokePaint);

        rectF.set(left, top, left + tw, top + th);
        canvas.drawRoundRect(rectF, s * 0.09f, s * 0.09f, strokePaint);

        strokePaint.setColor(accentColor);
        rectF.set(left + tw * 0.10f, top + th * 0.16f, left + tw * 0.70f, top + th * 0.84f);
        canvas.drawRoundRect(rectF, s * 0.04f, s * 0.04f, strokePaint);

        fillPaint.setColor(accentColor);
        canvas.drawCircle(left + tw * 0.83f, top + th * 0.36f, s * 0.045f, fillPaint);
        canvas.drawCircle(left + tw * 0.83f, top + th * 0.64f, s * 0.045f, fillPaint);
    }

    private void drawGear(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(2.0f, s * 0.085f);
        strokePaint.setStrokeWidth(sw);
        float rOuter = s * 0.34f;
        float rInner = s * 0.23f;

        canvas.drawCircle(cx, cy, rInner, strokePaint);
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4.0;
            float x1 = cx + (float) Math.cos(ang) * rInner;
            float y1 = cy + (float) Math.sin(ang) * rInner;
            float x2 = cx + (float) Math.cos(ang) * rOuter;
            float y2 = cy + (float) Math.sin(ang) * rOuter;
            canvas.drawLine(x1, y1, x2, y2, strokePaint);
        }
    }

    private void drawBack(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(2.2f, s * 0.10f);
        strokePaint.setStrokeWidth(sw);
        float r = s * 0.28f;
        path.reset();
        path.moveTo(cx + r, cy);
        path.lineTo(cx - r, cy);
        path.moveTo(cx - r * 0.15f, cy - r * 0.85f);
        path.lineTo(cx - r, cy);
        path.lineTo(cx - r * 0.15f, cy + r * 0.85f);
        canvas.drawPath(path, strokePaint);
    }

    private void drawWifi(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(1.8f, s * 0.09f);
        strokePaint.setStrokeWidth(sw);
        int drawCol = stateActive ? accentColor : 0xFF64748B;
        strokePaint.setColor(drawCol);
        fillPaint.setColor(drawCol);

        float baseY = cy + s * 0.24f;
        canvas.drawCircle(cx, baseY, s * 0.07f, fillPaint);

        float[] radii = new float[] { s * 0.22f, s * 0.38f, s * 0.54f };
        for (int i = 0; i < radii.length; i++) {
            float r = radii[i];
            rectF.set(cx - r, baseY - r, cx + r, baseY + r);
            canvas.drawArc(rectF, 225f, 90f, false, strokePaint);
        }

        if (!stateActive) {
            strokePaint.setColor(0xFFEF4444);
            canvas.drawLine(cx - s * 0.32f, cy - s * 0.28f, cx + s * 0.32f, cy + s * 0.32f, strokePaint);
        }
    }

    private void drawBattery(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(1.5f, s * 0.07f);
        strokePaint.setStrokeWidth(sw);

        float bw = s * 0.72f;
        float bh = s * 0.44f;
        float left = cx - bw * 0.52f;
        float top = cy - bh * 0.5f;

        rectF.set(left, top, left + bw, top + bh);
        canvas.drawRoundRect(rectF, s * 0.06f, s * 0.06f, strokePaint);

        // Positive tip
        fillPaint.setColor(color);
        rectF.set(left + bw, cy - bh * 0.22f, left + bw + s * 0.08f, cy + bh * 0.22f);
        canvas.drawRect(rectF, fillPaint);

        // Charge fill
        int fillCol = batteryLevel <= 15 ? 0xFFEF4444 : (batteryCharging ? 0xFF22C55E : accentColor);
        fillPaint.setColor(fillCol);
        float pad = sw * 1.1f;
        float availW = bw - pad * 2f;
        float fillW = availW * (batteryLevel / 100.0f);
        if (fillW > 1f) {
            rectF.set(left + pad, top + pad, left + pad + fillW, top + bh - pad);
            canvas.drawRect(rectF, fillPaint);
        }

        if (batteryCharging) {
            strokePaint.setColor(0xFFFFFFFF);
            strokePaint.setStrokeWidth(Math.max(1.5f, s * 0.065f));
            path.reset();
            path.moveTo(cx + s * 0.04f, cy - bh * 0.30f);
            path.lineTo(cx - s * 0.06f, cy + s * 0.02f);
            path.lineTo(cx + s * 0.05f, cy + s * 0.02f);
            path.lineTo(cx - s * 0.04f, cy + bh * 0.30f);
            canvas.drawPath(path, strokePaint);
        }
    }

    private void drawBookDoc(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(2.2f, s * 0.06f);
        strokePaint.setStrokeWidth(sw);

        float dw = s * 0.62f;
        float dh = s * 0.78f;
        float left = cx - dw * 0.5f;
        float top = cy - dh * 0.5f;
        float fold = dw * 0.28f;

        path.reset();
        path.moveTo(left, top);
        path.lineTo(left + dw - fold, top);
        path.lineTo(left + dw, top + fold);
        path.lineTo(left + dw, top + dh);
        path.lineTo(left, top + dh);
        path.close();
        canvas.drawPath(path, strokePaint);

        strokePaint.setColor(accentColor);
        canvas.drawLine(left + dw * 0.18f, top + dh * 0.42f, left + dw * 0.82f, top + dh * 0.42f, strokePaint);
        canvas.drawLine(left + dw * 0.18f, top + dh * 0.60f, left + dw * 0.82f, top + dh * 0.60f, strokePaint);
        canvas.drawLine(left + dw * 0.18f, top + dh * 0.78f, left + dw * 0.62f, top + dh * 0.78f, strokePaint);
    }

    private void drawPlayCircle(Canvas canvas, float cx, float cy, float s) {
        float sw = Math.max(2.2f, s * 0.06f);
        strokePaint.setStrokeWidth(sw);
        float r = s * 0.36f;
        canvas.drawCircle(cx, cy, r, strokePaint);

        fillPaint.setColor(accentColor);
        float pr = r * 0.46f;
        path.reset();
        path.moveTo(cx - pr * 0.55f, cy - pr * 0.85f);
        path.lineTo(cx + pr * 0.95f, cy);
        path.lineTo(cx - pr * 0.55f, cy + pr * 0.85f);
        path.close();
        canvas.drawPath(path, fillPaint);
    }
}
