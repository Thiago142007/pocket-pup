package com.furrypet.companion;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * Shared handcrafted 2D vector drawing helpers styled to match the pet's bold rounded ink outlines.
 */
public final class PetGraphics {
    public static final int INK = 0xFF1A0D0A;
    public static final int ROSE = 0xFFEC6F78;
    public static final int GOLD = 0xFFF4B94F;
    public static final int CREAM = 0xFFFFF8EE;
    public static final int SKY = 0xFF70BAEF;

    private static final Path TMP_PATH = new Path();
    private static final RectF TMP_RECT = new RectF();

    private PetGraphics() {}

    public static void drawHeart(Canvas c, float cx, float cy, float size, int color, int alpha, Paint p) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setAlpha(alpha);
        TMP_PATH.reset();
        float s = size;
        TMP_PATH.moveTo(cx, cy + s * 0.42f);
        TMP_PATH.cubicTo(cx - s * 0.85f, cy - s * 0.1f, cx - s * 0.55f, cy - s * 0.82f, cx, cy - s * 0.28f);
        TMP_PATH.cubicTo(cx + s * 0.55f, cy - s * 0.82f, cx + s * 0.85f, cy - s * 0.1f, cx, cy + s * 0.42f);
        TMP_PATH.close();
        c.drawPath(TMP_PATH, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.5f, size * 0.14f));
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(INK);
        p.setAlpha((int) (alpha * 0.85f));
        c.drawPath(TMP_PATH, p);
        p.setAlpha(255);
    }

    public static void drawSparkle(Canvas c, float cx, float cy, float r, int color, int alpha, Paint p) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setAlpha(alpha);
        TMP_PATH.reset();
        float inner = r * 0.28f;
        TMP_PATH.moveTo(cx, cy - r);
        TMP_PATH.lineTo(cx + inner, cy - inner);
        TMP_PATH.lineTo(cx + r, cy);
        TMP_PATH.lineTo(cx + inner, cy + inner);
        TMP_PATH.lineTo(cx, cy + r);
        TMP_PATH.lineTo(cx - inner, cy + inner);
        TMP_PATH.lineTo(cx - r, cy);
        TMP_PATH.lineTo(cx - inner, cy - inner);
        TMP_PATH.close();
        c.drawPath(TMP_PATH, p);
        p.setAlpha(255);
    }

    /** Draws a chunky outlined bone treat matching the bone charm on her choker. */
    public static void drawBone(Canvas c, float cx, float cy, float size, float angleDeg, int alpha, Paint p) {
        c.save();
        c.translate(cx, cy);
        c.rotate(angleDeg);

        float hw = size * 0.48f;
        float hh = size * 0.20f;
        float kr = size * 0.22f;

        // First bold dark ink silhouette
        p.setStyle(Paint.Style.FILL);
        p.setColor(INK);
        p.setAlpha(alpha);
        float pad = Math.max(2f, size * 0.08f);
        c.drawRect(-hw, -hh - pad, hw, hh + pad, p);
        c.drawCircle(-hw, -kr * 0.72f, kr + pad, p);
        c.drawCircle(-hw, kr * 0.72f, kr + pad, p);
        c.drawCircle(hw, -kr * 0.72f, kr + pad, p);
        c.drawCircle(hw, kr * 0.72f, kr + pad, p);

        // Cream inner fill
        p.setColor(0xFFFFFBF4);
        p.setAlpha(alpha);
        c.drawRect(-hw, -hh, hw, hh, p);
        c.drawCircle(-hw, -kr * 0.72f, kr, p);
        c.drawCircle(-hw, kr * 0.72f, kr, p);
        c.drawCircle(hw, -kr * 0.72f, kr, p);
        c.drawCircle(hw, kr * 0.72f, kr, p);

        // Subtle warm highlight
        p.setColor(0xFFF3E2C7);
        p.setAlpha((int) (alpha * 0.7f));
        TMP_RECT.set(-hw * 0.75f, hh * 0.15f, hw * 0.75f, hh * 0.85f);
        c.drawRoundRect(TMP_RECT, hh * 0.4f, hh * 0.4f, p);

        c.restore();
        p.setAlpha(255);
    }

    /** Draws a playful sky-blue & cream striped plush ball. */
    public static void drawToyBall(Canvas c, float cx, float cy, float r, float angleDeg, Paint p) {
        c.save();
        c.translate(cx, cy);
        c.rotate(angleDeg);

        p.setStyle(Paint.Style.FILL);
        p.setColor(SKY);
        c.drawCircle(0, 0, r, p);

        // Curved cream stripe
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(r * 0.34f);
        p.setColor(CREAM);
        TMP_RECT.set(-r * 0.9f, -r * 0.9f, r * 0.9f, r * 0.9f);
        c.drawArc(TMP_RECT, -32, 64, false, p);
        c.drawArc(TMP_RECT, 148, 64, false, p);

        // Little gold dot highlight
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        p.setAlpha(190);
        c.drawCircle(-r * 0.32f, -r * 0.34f, r * 0.22f, p);
        p.setAlpha(255);

        // Bold rounded outline
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2.5f, r * 0.18f));
        p.setColor(INK);
        c.drawCircle(0, 0, r, p);

        c.restore();
    }

    /** Draws a cozy rounded cream speech bubble with a tiny pointer tail. */
    public static void drawSpeechBubble(Canvas c, String text, float cx, float bottomY, float density, float alpha, Paint bgPaint, Paint textPaint) {
        if (text == null || text.isEmpty() || alpha <= 0.02f) return;
        textPaint.setTextSize(12.5f * density);
        float tw = textPaint.measureText(text);
        float padX = 11f * density;
        float padY = 6f * density;
        float bw = tw + padX * 2f;
        float bh = textPaint.getFontMetrics(null) + padY * 1.4f;
        float r = bh * 0.48f;

        float left = cx - bw / 2f;
        float right = cx + bw / 2f;
        float top = bottomY - bh - 5f * density;
        float bot = bottomY - 5f * density;

        int a = Math.max(0, Math.min(255, (int) (alpha * 255)));

        // Shadow
        bgPaint.setStyle(Paint.Style.FILL);
        bgPaint.setColor(0x282B1B17);
        bgPaint.setAlpha((int) (alpha * 42));
        TMP_RECT.set(left, top + 2f * density, right, bot + 2f * density);
        c.drawRoundRect(TMP_RECT, r, r, bgPaint);

        // Cream body
        bgPaint.setColor(0xFFFFFCF6);
        bgPaint.setAlpha(a);
        TMP_RECT.set(left, top, right, bot);
        c.drawRoundRect(TMP_RECT, r, r, bgPaint);

        // Tail
        TMP_PATH.reset();
        TMP_PATH.moveTo(cx - 5f * density, bot - 1f * density);
        TMP_PATH.lineTo(cx, bot + 5f * density);
        TMP_PATH.lineTo(cx + 5f * density, bot - 1f * density);
        TMP_PATH.close();
        c.drawPath(TMP_PATH, bgPaint);

        // Warm cocoa outline
        bgPaint.setStyle(Paint.Style.STROKE);
        bgPaint.setStrokeWidth(1.5f * density);
        bgPaint.setColor(0xFF4A2721);
        bgPaint.setAlpha((int) (a * 0.85f));
        c.drawRoundRect(TMP_RECT, r, r, bgPaint);

        // Text
        textPaint.setColor(0xFF2B1B17);
        textPaint.setAlpha(a);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float ty = (top + bot) / 2f - (fm.ascent + fm.descent) / 2f;
        c.drawText(text, cx, ty, textPaint);
        textPaint.setAlpha(255);
        bgPaint.setAlpha(255);
    }

    public static void drawZzz(Canvas c, float x, float y, float size, int alpha, Paint p) {
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setFakeBoldText(true);
        p.setTextSize(size);
        p.setColor(INK);
        p.setAlpha((int) (alpha * 0.85f));
        c.drawText("Z", x + 1f, y + 1f, p);
        p.setColor(0xFF8CC4F6);
        p.setAlpha(alpha);
        c.drawText("Z", x, y, p);
        p.setFakeBoldText(false);
        p.setAlpha(255);
    }

    public static void drawShadowOval(Canvas c, float cx, float cy, float rx, float ry, int alpha, Paint p) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF3A2319);
        p.setAlpha(alpha);
        TMP_RECT.set(cx - rx, cy - ry, cx + rx, cy + ry);
        c.drawOval(TMP_RECT, p);
        p.setAlpha(255);
    }
}
