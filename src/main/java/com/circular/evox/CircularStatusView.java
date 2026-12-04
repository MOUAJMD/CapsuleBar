package com.circular.evox;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.*;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

public class CircularStatusView extends View {
    private boolean geoLogged = false;
    private static boolean sAliveLogged = false;

    public int batteryLevel = 91;
    public boolean isCharging = false;

    // 左侧网络图标状态：
    // wifiConnected == true -> 显示 Wi-Fi 图标
    // !wifiConnected && cellularDataActive -> 显示移动数据流量图标（上下双箭头）
    // 两者均未连接 -> 显示变暗的 Wi-Fi 图标
    public boolean wifiConnected = false;
    public int wifiLevel = 0;
    public boolean cellularDataActive = false;

    // sim1Level / sim2Level: 0~4 表示信号强度，<0 表示未启用该卡
    // 排版规则：
    // - 双卡均启用：上方 SIM1，下方 SIM2
    // - 仅启用单卡（无论 SIM1 还是 SIM2）：统一仅显示在下方，顶边闭合
    // - 无卡：顶边闭合，下方保留 4 颗暗点
    public int sim1Level = -1;
    public int sim2Level = -1;
    public boolean sim1Is5G = false;
    public boolean sim2Is5G = false;
    public boolean sim1Roam = false;
    public boolean sim2Roam = false;

    // 省电模式标记（开启省电模式时，电量条变为符合莫奈规范的黄色）
    public boolean isPowerSaveMode = false;
    // 低电量红条阈值（低于或等于该值且未充电时，电量条变为莫奈规范红；0 表示关闭）
    public int lowBattThreshold = GestureConfig.DEFAULT_LOW_BATT_THRESHOLD;

    // 虚拟专用网络路径指示
    public boolean vpnOnWifi = false;
    public int vpnCellularSlot = -1;

    // 手势交互开关
    public boolean hapticEnabled = true;
    public boolean hasGestureActive = true;

    public float widthDp = 50f;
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

        textPaint.setTextAlign(Paint.Align.LEFT);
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
        chargeAnimator.setRepeatCount(0);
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
        int col = lookupSystemColor(new String[]{
                "system_accent1_200",
                "system_accent1_300",
                "system_accent1_100"
        });
        if (col != 0) return col;
        Context ctx = getContext();
        TypedValue tv = new TypedValue();
        if (ctx.getTheme().resolveAttribute(android.R.attr.colorAccent, tv, true)) {
            return tv.data;
        }
        return Color.parseColor("#60A5FA");
    }

    private int resolveVpnMonetColor() {
        boolean isDarkIcons = isDarkColor(tintColor);
        String[] resNames = isDarkIcons
                ? new String[]{"system_accent1_500", "system_accent1_400", "system_accent1_600"}
                : new String[]{"system_accent1_300", "system_accent1_400", "system_accent1_200"};
        int col = lookupSystemColor(resNames);
        if (col != 0) return col;

        int base = resolveMonetColor();
        float[] hsv = new float[3];
        Color.colorToHSV(base, hsv);
        hsv[1] = Math.min(1f, hsv[1] * 1.15f);
        hsv[2] = Math.max(0.40f, hsv[2] * (isDarkIcons ? 0.78f : 0.88f));
        return Color.HSVToColor(hsv);
    }

    private int resolveMonetErrorRed() {
        boolean isDarkIcons = isDarkColor(tintColor);
        String[] resNames = isDarkIcons
                ? new String[]{"system_error_600", "system_error_500"}
                : new String[]{"system_error_300", "system_error_200"};
        int col = lookupSystemColor(resNames);
        if (col != 0) return col;
        return isDarkIcons ? Color.parseColor("#BA1A1A") : Color.parseColor("#FF897D");
    }

    /**
     * 省电模式电量条使用的 Material 3 / 莫奈规范警示黄：
     * 深色状态栏使用柔和明亮的 Tone 80 (#FDD663)，浅色状态栏使用高对比 Tone 40 (#B87D00)。
     */
    private int resolveMonetPowerSaveYellow() {
        boolean isDarkIcons = isDarkColor(tintColor);
        return isDarkIcons ? Color.parseColor("#B87D00") : Color.parseColor("#FDD663");
    }

    private int lookupSystemColor(String[] names) {
        Context ctx = getContext();
        Resources res = ctx.getResources();
        for (String name : names) {
            int id = res.getIdentifier(name, "color", "android");
            if (id != 0) {
                try {
                    return res.getColor(id, ctx.getTheme());
                } catch (Throwable ignored) {}
            }
        }
        return 0;
    }

    private boolean isDarkColor(int color) {
        double lum = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return lum < 128.0;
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

        if (!sAliveLogged) {
            sAliveLogged = true;
            HookBridge.log("CapsuleBar ALIVE v50 (API 101) w=" + (int) w + " h=" + (int) h);
        }

        float strokeW = h * 0.085f;
        float pad = strokeW * 0.78f;
        float left = pad;
        float top = pad;
        float right = w - pad;
        float bottom = h - pad;
        float radius = (bottom - top) / 2f;
        float cy = (top + bottom) / 2f;

        float netIconCx = left + radius * 1.15f;

        float dotRadius = Math.max(1.5f, strokeW * 0.70f);
        float dotSpacing = w * 0.092f;
        float metaTextSize = h * 0.24f;
        float straightLeft = left + radius;
        float straightRight = right - radius;

        // 单/双卡与无卡行分配：
        // - 双卡均启用：上方 SIM1，下方 SIM2
        // - 仅单卡启用（无论 SIM1 还是 SIM2）：上方闭合，仅下方显示该卡
        // - 无卡：上方闭合，下方显示 4 颗暗点
        boolean hasSim1 = (sim1Level >= 0);
        boolean hasSim2 = (sim2Level >= 0);
        boolean dualSim = hasSim1 && hasSim2;

        boolean hasTopDots = dualSim;
        boolean hasBottomDots = true; // 单卡、双卡、无卡均保留底边点阵

        int topLevel = sim1Level;
        int topDotCount = sim1Is5G ? 5 : 4;
        boolean topRoam = sim1Roam;
        boolean topVpn = dualSim && (vpnCellularSlot == 0 && !vpnOnWifi);

        int botLevel;
        int botDotCount;
        boolean botRoam;
        boolean botVpn;
        if (dualSim) {
            botLevel = sim2Level;
            botDotCount = sim2Is5G ? 5 : 4;
            botRoam = sim2Roam;
            botVpn = (vpnCellularSlot == 1 && !vpnOnWifi);
        } else if (hasSim1) {
            // 仅启用 SIM1 -> 统一放在底边
            botLevel = sim1Level;
            botDotCount = sim1Is5G ? 5 : 4;
            botRoam = sim1Roam;
            botVpn = (vpnCellularSlot == 0 && !vpnOnWifi);
        } else if (hasSim2) {
            // 仅启用 SIM2 -> 统一放在底边
            botLevel = sim2Level;
            botDotCount = sim2Is5G ? 5 : 4;
            botRoam = sim2Roam;
            botVpn = (vpnCellularSlot == 1 && !vpnOnWifi);
        } else {
            // 无卡 -> 底边 4 颗暗点
            botLevel = 0;
            botDotCount = 4;
            botRoam = false;
            botVpn = false;
        }

        float[] topGroup = hasTopDots
                ? rowGroup(straightLeft, straightRight, topDotCount, topRoam, dotSpacing, dotRadius, metaTextSize)
                : null;
        float[] botGroup = rowGroup(straightLeft, straightRight, botDotCount, botRoam, dotSpacing, dotRadius, metaTextSize);

        float botGapLeft = botGroup[0];
        float botGapRight = botGroup[1];
        float topGapLeft = hasTopDots ? topGroup[0] : straightLeft;
        float topGapRight = hasTopDots ? topGroup[1] : straightRight;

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
        // 电量条颜色优先级：充电莫奈浅色 > 低于自定义阈值莫奈红 > 省电模式莫奈黄 > 默认前景色
        boolean isLowBattRed = (lowBattThreshold > 0 && batteryLevel <= lowBattThreshold);
        int activeBarColor = isCharging
                ? resolveMonetColor()
                : (isLowBattRed
                        ? resolveMonetErrorRed()
                        : (isPowerSaveMode ? resolveMonetPowerSaveYellow() : tintColor));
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

        int vpnAccentColor = (vpnOnWifi || vpnCellularSlot >= 0) ? resolveVpnMonetColor() : tintColor;

        if (hasTopDots) {
            drawSignalDots(canvas, top, topGroup, topLevel, topDotCount,
                    topVpn, vpnAccentColor, topRoam, dotSpacing, dotRadius, metaTextSize);
        }
        drawSignalDots(canvas, bottom, botGroup, botLevel, botDotCount,
                botVpn, vpnAccentColor, botRoam, dotSpacing, dotRadius, metaTextSize);

        // 左侧网络图标：
        // - 连 Wi-Fi -> Wi-Fi 图标
        // - 实际使用移动数据流量 -> 流量上下双箭头图标（虚拟专用网络走蜂窝时同逻辑变莫奈色）
        // - 两者都未连接 -> 暗下去的 Wi-Fi 图标
        if (wifiConnected) {
            drawWifiIcon(canvas, netIconCx, cy, h * 0.48f, true, wifiLevel, vpnAccentColor, strokeW);
        } else if (cellularDataActive) {
            boolean vpnOnData = (vpnCellularSlot >= 0 && !vpnOnWifi);
            drawCellularDataIcon(canvas, netIconCx, cy, h * 0.44f,
                    vpnOnData ? vpnAccentColor : tintColor, strokeW);
        } else {
            drawWifiIcon(canvas, netIconCx, cy, h * 0.48f, false, 0, vpnAccentColor, strokeW);
        }

        // 电量数字：仅跟随状态栏黑白反色（tintColor），右缘精确对称锚定
        String batText = String.valueOf(batteryLevel);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(tintColor);
        textPaint.setTextSize(batteryLevel >= 100 ? h * 0.43f : h * 0.49f);

        Rect inkR = new Rect();
        try { textPaint.getTextBounds(batText, 0, batText.length(), inkR); }
        catch (Throwable ignored) { inkR.set(0, 0, 0, 0); }
        float batW = textPaint.measureText(batText);
        float rightMargin = (batteryLevel >= 100) ? (radius * 0.48f) : (radius * 0.58f);
        float targetRightEdge = right - rightMargin;
        float batX = (inkR.width() > 0)
                ? (targetRightEdge - inkR.right)
                : (targetRightEdge - batW);

        if (!geoLogged) {
            geoLogged = true;
            HookBridge.log("CapsuleBar GEO w=" + (int) w + " h=" + (int) h
                    + " netCx=" + (int) netIconCx + " batX=" + (int) batX);
        }
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textBaseline = cy - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(batText, batX, textBaseline, textPaint);
    }

    private void drawWifiIcon(Canvas canvas, float cx, float cy, float size,
                              boolean connected, int level, int vpnAccentColor, float restoreStrokeW) {
        int activeCol = connected ? (vpnOnWifi ? vpnAccentColor : tintColor)
                : adjustAlpha(tintColor, 0.38f);
        int dimCol = adjustAlpha(tintColor, 0.38f);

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

    /**
     * 移动数据流量图标：简洁清晰的上行/下行双箭头（↑ ↓），居中于左侧图标位。
     */
    private void drawCellularDataIcon(Canvas canvas, float cx, float cy, float size,
                                      int color, float restoreStrokeW) {
        float sw = Math.max(1.8f, size * 0.165f);
        strokePaint.setStrokeWidth(sw);
        strokePaint.setColor(color);

        float dx = size * 0.28f;
        float topY = cy - size * 0.38f;
        float botY = cy + size * 0.38f;
        float head = size * 0.22f;

        // 左箭头：向上（↑）
        float lx = cx - dx;
        canvas.drawLine(lx, botY, lx, topY, strokePaint);
        canvas.drawLine(lx - head, topY + head, lx, topY, strokePaint);
        canvas.drawLine(lx + head, topY + head, lx, topY, strokePaint);

        // 右箭头：向下（↓）
        float rx = cx + dx;
        canvas.drawLine(rx, topY, rx, botY, strokePaint);
        canvas.drawLine(rx - head, botY - head, rx, botY, strokePaint);
        canvas.drawLine(rx + head, botY - head, rx, botY, strokePaint);

        strokePaint.setStrokeWidth(restoreStrokeW);
    }

    private float[] rowGroup(float straightLeft, float straightRight, int dotCount, boolean roam,
                             float spacing, float dotRadius, float metaTextSize) {
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(metaTextSize);
        float rW = roam ? textPaint.measureText("R") : 0f;
        float rGapMin = dotRadius * 1.8f;
        float edgePad = dotRadius * 1.9f;
        float dotsSpan = (dotCount - 1) * spacing;
        float availW = straightRight - straightLeft;

        float totalNeed = dotsSpan + dotRadius * 2f + (roam ? (rGapMin + rW) : 0f) + edgePad * 2f;
        float effSpacing = spacing;
        if (totalNeed > availW && dotCount > 1) {
            float maxSpan = Math.max(dotRadius * 2f, availW - dotRadius * 2f - (roam ? (rGapMin + rW) : 0f) - edgePad * 2f);
            effSpacing = maxSpan / (dotCount - 1);
            dotsSpan = (dotCount - 1) * effSpacing;
        }

        float center = (straightLeft + straightRight) / 2f;
        float groupW = dotsSpan + dotRadius * 2f + (roam ? (rGapMin + rW) : 0f);
        float startX = center - groupW / 2f;
        float dotsStart = startX + dotRadius;
        float rLeftX = roam ? (dotsStart + dotsSpan + dotRadius + rGapMin) : -1f;

        float gapLeft = Math.max(straightLeft, startX - edgePad);
        float gapRight = Math.min(straightRight, startX + groupW + edgePad);
        return new float[]{gapLeft, gapRight, dotsStart, rLeftX, effSpacing};
    }

    private void drawSignalDots(Canvas canvas, float rowY, float[] group, int level, int dotCount,
                                boolean vpnActive, int vpnAccentColor,
                                boolean roam, float fallbackSpacing, float dotRadius, float metaTextSize) {
        int litColor = vpnActive ? vpnAccentColor : tintColor;
        float dotsStartX = group[2];
        float spacing = (group.length > 4) ? group[4] : fallbackSpacing;

        int litCount = (dotCount == 5)
                ? Math.round(Math.max(0, Math.min(4, level)) * 5f / 4f)
                : Math.max(0, Math.min(4, level));

        for (int i = 0; i < dotCount; i++) {
            fillPaint.setColor(i < litCount ? litColor : adjustAlpha(tintColor, 0.25f));
            canvas.drawCircle(dotsStartX + i * spacing, rowY, dotRadius, fillPaint);
        }
        if (roam && group[3] >= 0f) {
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(metaTextSize);
            Paint.FontMetrics mfm = textPaint.getFontMetrics();
            float metaBaseline = rowY - (mfm.ascent + mfm.descent) / 2f;
            textPaint.setColor(adjustAlpha(tintColor, 0.75f));
            canvas.drawText("R", group[3], metaBaseline, textPaint);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (!hasGestureActive) return false;
        return super.dispatchTouchEvent(ev);
    }

    private void triggerHaptic(boolean isLongPress) {
        if (!hapticEnabled) return;
        try {
            int code = isLongPress
                    ? HapticFeedbackConstants.LONG_PRESS
                    : HapticFeedbackConstants.CLOCK_TICK;
            if (!performHapticFeedback(code)) {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public boolean performClick() {
        triggerHaptic(false);
        return super.performClick();
    }

    @Override
    public boolean performLongClick() {
        triggerHaptic(true);
        return super.performLongClick();
    }

    private int adjustAlpha(int color, float factor) {
        int alpha = Math.max(0, Math.min(255, (int) (Color.alpha(color) * factor)));
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }
}
