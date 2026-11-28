package com.circular.evox;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.*;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

public class CircularStatusView extends View {
    public int batteryLevel = 91;
    public boolean isCharging = false;
    public boolean wifiConnected = true;
    public int wifiLevel = 4;
    // sim1Level: 0~4 表示主卡/当前信号强度（4个点嵌入底边），<0 表示无卡
    public int sim1Level = 0;
    // sim2Level: >=0 表示双卡第二张卡信号强度（4个点嵌入顶边），<0 表示单卡
    public int sim2Level = -1;

    public float widthDp = 45f;
    public float heightDp = 22.5f;
    public int tintColor = Color.WHITE;

    private float chargeAnimFraction = 1f;
    private ValueAnimator chargeAnimator;

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);

    private final Path ccwPath = new Path();
    private final Path progressPath = new Path();
    private final PathMeasure pathMeasure = new PathMeasure();

    public CircularStatusView(Context context) {
        super(context);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);

        fillPaint.setStyle(Paint.Style.FILL);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        textPaint.setFakeBoldText(true);
    }

    private float dp2px(float dp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics());
    }

    public void setChargingState(boolean charging) {
        if (this.isCharging == charging) return;
        this.isCharging = charging;
        if (charging) {
            startChargeAnimationOnce();
        } else {
            stopChargeAnimation();
        }
        invalidate();
    }

    private void startChargeAnimationOnce() {
        stopChargeAnimation();
        chargeAnimFraction = 0f;
        chargeAnimator = ValueAnimator.ofFloat(0f, 1f);
        chargeAnimator.setDuration(1100);
        chargeAnimator.setRepeatCount(0); // 仅执行一次
        chargeAnimator.setInterpolator(new DecelerateInterpolator(1.6f));
        chargeAnimator.addUpdateListener(anim -> {
            chargeAnimFraction = (float) anim.getAnimatedValue();
            invalidate();
        });
        chargeAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                chargeAnimFraction = 1f;
                chargeAnimator = null;
                invalidate();
            }
        });
        chargeAnimator.start();
    }

    private void stopChargeAnimation() {
        if (chargeAnimator != null) {
            chargeAnimator.cancel();
            chargeAnimator = null;
        }
        chargeAnimFraction = 1f;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (isCharging && chargeAnimFraction < 1f && chargeAnimator == null) {
            startChargeAnimationOnce();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (chargeAnimator != null) {
            chargeAnimator.cancel();
            chargeAnimator = null;
        }
        super.onDetachedFromWindow();
    }

    private int resolveMonetColor() {
        Context ctx = getContext();
        Resources res = ctx.getResources();
        String[] monetResNames = new String[]{
            "system_accent1_200",
            "system_accent1_300",
            "system_accent1_100"
        };
        for (String name : monetResNames) {
            int id = res.getIdentifier(name, "color", "android");
            if (id != 0) {
                try {
                    return res.getColor(id, ctx.getTheme());
                } catch (Throwable ignored) {}
            }
        }
        TypedValue tv = new TypedValue();
        if (ctx.getTheme().resolveAttribute(android.R.attr.colorAccent, tv, true)) {
            return tv.data;
        }
        return Color.parseColor("#60A5FA");
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int wPx = (int) dp2px(widthDp);
        int hPx = (int) dp2px(heightDp);
        setMeasuredDimension(wPx, hPx);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;

        float strokeW = h * 0.085f;
        float pad = strokeW * 0.78f;
        float left = pad;
        float top = pad;
        float right = w - pad;
        float bottom = h - pad;
        float radius = (bottom - top) / 2f;
        float cx = (left + right) / 2f;
        float cy = (top + bottom) / 2f;

        float wifiCx = left + radius * 1.05f;
        float textCx = left + (right - left) * 0.75f;

        float dotRadius = Math.max(1.7f, strokeW * 0.70f);
        float dotSpacing = w * 0.095f;
        float dotsCenterX = cx + w * 0.015f;
        float gapHalfWidth = dotSpacing * 1.5f + dotRadius * 3.6f;

        boolean hasBottomDots = (sim1Level >= 0);
        boolean hasTopDots = (sim2Level >= 0);

        float minEdgeX = left + radius * 0.72f;
        float maxEdgeX = right - radius * 0.72f;
        float botGapLeft = Math.max(minEdgeX, dotsCenterX - gapHalfWidth);
        float botGapRight = Math.min(maxEdgeX, dotsCenterX + gapHalfWidth);
        float topGapLeft = Math.max(minEdgeX, dotsCenterX - gapHalfWidth);
        float topGapRight = Math.min(maxEdgeX, dotsCenterX + gapHalfWidth);

        ccwPath.reset();
        ccwPath.moveTo(botGapLeft, bottom);
        if (botGapLeft > left + radius) {
            ccwPath.lineTo(left + radius, bottom);
        }
        ccwPath.arcTo(new RectF(left, top, left + 2f * radius, bottom), 90f, 180f, false);

        if (hasTopDots) {
            if (topGapLeft > left + radius) {
                ccwPath.lineTo(topGapLeft, top);
            }
            ccwPath.moveTo(topGapRight, top);
        }
        if (right - radius > (hasTopDots ? topGapRight : left + radius)) {
            ccwPath.lineTo(right - radius, top);
        }
        ccwPath.arcTo(new RectF(right - 2f * radius, top, right, bottom), -90f, 180f, false);

        if (hasBottomDots) {
            if (right - radius > botGapRight) {
                ccwPath.lineTo(botGapRight, bottom);
            }
        } else {
            ccwPath.lineTo(botGapLeft, bottom);
        }

        strokePaint.setStrokeWidth(strokeW);
        strokePaint.setColor(adjustAlpha(tintColor, 0.25f));
        canvas.drawPath(ccwPath, strokePaint);

        pathMeasure.setPath(ccwPath, false);
        float seg1Len = pathMeasure.getLength();
        float seg2Len = 0f;
        if (pathMeasure.nextContour()) {
            seg2Len = pathMeasure.getLength();
        }
        float totalLen = seg1Len + seg2Len;

        float clampedPct = Math.max(0f, Math.min(1f, batteryLevel / 100f));
        float targetLen = totalLen * clampedPct;
        int activeBarColor = isCharging ? resolveMonetColor() : tintColor;
        // 充电时单次延伸至 targetLen（chargeAnimFraction 到达 1f 后保持不动，后续直接跟随 targetLen 增长）
        float drawLen = isCharging ? (targetLen * chargeAnimFraction) : targetLen;

        if (drawLen > 0f) {
            strokePaint.setColor(activeBarColor);
            pathMeasure.setPath(ccwPath, false);
            progressPath.reset();
            float firstDraw = Math.min(drawLen, seg1Len);
            if (firstDraw > 0f) {
                pathMeasure.getSegment(0f, firstDraw, progressPath, true);
                canvas.drawPath(progressPath, strokePaint);
            }
            if (drawLen > seg1Len && pathMeasure.nextContour()) {
                progressPath.reset();
                float secondDraw = Math.min(drawLen - seg1Len, seg2Len);
                if (secondDraw > 0f) {
                    pathMeasure.getSegment(0f, secondDraw, progressPath, true);
                    canvas.drawPath(progressPath, strokePaint);
                }
            }
        }

        if (hasBottomDots) {
            drawFourDots(canvas, dotsCenterX, bottom, dotRadius, dotSpacing, sim1Level);
        }
        if (hasTopDots) {
            drawFourDots(canvas, dotsCenterX, top, dotRadius, dotSpacing, sim2Level);
        }

        drawWifiIcon(canvas, wifiCx, cy, h * 0.48f, wifiConnected, wifiLevel, strokeW);

        String batText = String.valueOf(batteryLevel);
        textPaint.setColor(tintColor);
        textPaint.setTextSize(batteryLevel >= 100 ? h * 0.44f : h * 0.54f);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textBaseline = cy - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(batText, textCx, textBaseline, textPaint);
    }

    private void drawWifiIcon(Canvas canvas, float cx, float cy, float size, boolean connected, int level, float restoreStrokeW) {
        int activeCol = connected ? tintColor : adjustAlpha(tintColor, 0.22f);
        int dimCol = adjustAlpha(tintColor, 0.22f);

        float dotY = cy + size * 0.34f;
        fillPaint.setColor((connected && level >= 1) ? activeCol : dimCol);
        canvas.drawCircle(cx, dotY, size * 0.145f, fillPaint);

        strokePaint.setStrokeWidth(Math.max(2.0f, size * 0.165f));
        float[] radii = new float[]{size * 0.43f, size * 0.74f};
        int[] reqLevel = new int[]{2, 4};
        for (int i = 0; i < radii.length; i++) {
            float r = radii[i];
            RectF arc = new RectF(cx - r, dotY - r, cx + r, dotY + r);
            strokePaint.setColor((connected && level >= reqLevel[i]) ? activeCol : dimCol);
            canvas.drawArc(arc, -135f, 90f, false, strokePaint);
        }
        strokePaint.setStrokeWidth(restoreStrokeW);
    }

    private void drawFourDots(Canvas canvas, float cx, float cy, float radius, float spacing, int level) {
        float startX = cx - spacing * 1.5f;
        for (int i = 0; i < 4; i++) {
            fillPaint.setColor(level > i ? tintColor : adjustAlpha(tintColor, 0.25f));
            canvas.drawCircle(startX + i * spacing, cy, radius, fillPaint);
        }
    }

    private int adjustAlpha(int color, float factor) {
        int alpha = Math.max(0, Math.min(255, (int) (Color.alpha(color) * factor)));
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }
}
