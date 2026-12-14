package com.moyun.ink;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * 悬浮球。纯绘制，无资源依赖。
 *
 * 外观参考：深色磨砂胶囊 + 极简线性笔迹图标 + 蓝色微光。
 */
public final class BubbleView extends View {

    /** 拖动结束时回调最终位置，用于持久化。 */
    public interface OnPos {
        void changed(float x, float y);
    }

    private static final int BG = 0xE6151618;
    private static final int RING = 0x33FFFFFF;
    private static final int INK = 0xFFEDEFF2;
    private static final int GLOW = 0xFF6FA8FF;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path ink = new Path();
    private final RectF rect = new RectF();

    private final Runnable onClick;
    private final OnPos onPos;
    private boolean busy;
    private float spin;
    private ValueAnimator animator;

    private float downX;
    private float downY;
    private float startX;
    private float startY;
    private boolean dragging;

    public BubbleView(Context ctx, Runnable onClick, OnPos onPos) {
        super(ctx);
        this.onClick = onClick;
        this.onPos = onPos;
        setClickable(true);
        setFocusable(false);

        bgPaint.setColor(BG);
        bgPaint.setStyle(Paint.Style.FILL);

        ringPaint.setColor(RING);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(dp(1f));

        inkPaint.setColor(INK);
        inkPaint.setStyle(Paint.Style.STROKE);
        inkPaint.setStrokeWidth(dp(1.6f));
        inkPaint.setStrokeCap(Paint.Cap.ROUND);
        inkPaint.setStrokeJoin(Paint.Join.ROUND);

        glowPaint.setColor(GLOW);
        glowPaint.setStyle(Paint.Style.FILL);
    }

    public void setBusy(boolean b) {
        if (busy == b) {
            return;
        }
        busy = b;
        if (b) {
            startSpin();
        } else {
            stopSpin();
        }
    }

    private void startSpin() {
        stopSpin();
        animator = ValueAnimator.ofFloat(0f, 360f);
        animator.setDuration(1100);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                spin = (float) a.getAnimatedValue();
                invalidate();
            }
        });
        animator.start();
    }

    private void stopSpin() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        spin = 0f;
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopSpin();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        float pad = dp(2f);
        rect.set(pad, pad, w - pad, h - pad);
        float r = Math.min(rect.width(), rect.height()) / 2f;

        c.drawRoundRect(rect, r, r, bgPaint);
        c.drawRoundRect(rect, r, r, ringPaint);

        float cx = w / 2f;
        float cy = h / 2f;

        if (busy) {
            // 旋转弧线表示生成中
            c.save();
            c.rotate(spin, cx, cy);
            RectF arc = new RectF(cx - r * 0.5f, cy - r * 0.5f, cx + r * 0.5f, cy + r * 0.5f);
            c.drawArc(arc, -40, 250, false, inkPaint);
            c.restore();
            c.drawCircle(cx, cy, dp(2.4f), glowPaint);
        } else {
            // 墨滴 + 笔锋：一个水滴轮廓与一段斜线
            ink.reset();
            float s = r * 0.52f;
            ink.moveTo(cx, cy - s);
            ink.cubicTo(cx + s * 0.92f, cy - s * 0.1f, cx + s * 0.62f, cy + s * 0.86f, cx, cy + s * 0.86f);
            ink.cubicTo(cx - s * 0.62f, cy + s * 0.86f, cx - s * 0.92f, cy - s * 0.1f, cx, cy - s);
            c.drawPath(ink, inkPaint);
            c.drawCircle(cx, cy + s * 0.18f, dp(1.9f), glowPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                startX = getX();
                startY = getY();
                dragging = false;
                animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getRawX() - downX;
                float dy = e.getRawY() - downY;
                if (!dragging && Math.hypot(dx, dy) > dp(6f)) {
                    dragging = true;
                }
                if (dragging) {
                    setX(startX + dx);
                    setY(startY + dy);
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                if (!dragging) {
                    if (busy) {
                        return true;
                    }
                    if (onClick != null) {
                        onClick.run();
                    }
                } else {
                    snapIntoParent();
                }
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    /** 拖动结束后保证不完全跑出父容器，并把最终位置回传持久化。 */
    private void snapIntoParent() {
        if (!(getParent() instanceof View)) {
            return;
        }
        View p = (View) getParent();
        float maxX = Math.max(0, p.getWidth() - getWidth());
        float maxY = Math.max(0, p.getHeight() - getHeight());
        final float x = Math.max(0, Math.min(getX(), maxX));
        final float y = Math.max(0, Math.min(getY(), maxY));
        animate().x(x).y(y).setDuration(160).withEndAction(new Runnable() {
            @Override
            public void run() {
                if (onPos != null) {
                    onPos.changed(x, y);
                }
            }
        }).start();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @SuppressWarnings("unused")
    private static int alpha(int color, int a) {
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }
}
