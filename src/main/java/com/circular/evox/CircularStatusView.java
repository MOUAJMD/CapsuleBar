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
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;

public class CircularStatusView extends View {
    private static boolean sAliveLogged = false;

    public int batteryLevel = 91;
    public boolean isCharging = false;

    public boolean wifiConnected = false;
    public int wifiLevel = 0;
    public boolean cellularDataActive = false;

    public int sim1Level = -1;
    public int sim2Level = -1;
    public boolean sim1Is5G = false;
    public boolean sim2Is5G = false;
    public boolean sim1Roam = false;
    public boolean sim2Roam = false;
    public String sim1NetGen = "4G";
    public String sim2NetGen = "4G";
    public int dataSlot = -1;

    public boolean isPowerSaveMode = false;
    public int lowBattThreshold = GestureConfig.DEFAULT_LOW_BATT_THRESHOLD;

    public boolean vpnOnWifi = false;
    public int vpnCellularSlot = -1;

    // 外观、缩放与颜色配置（支持热更新）
    public String style = GestureConfig.STYLE_CAPSULE;
    public int scalePercent = 100;
    public int offsetXdp = 0;
    public int offsetYdp = 0;
    public String colorMode = GestureConfig.COLOR_MODE_MONET;
    public boolean chargeColorEnabled = GestureConfig.DEFAULT_BATTERY_STATE_COLOR_ENABLED;
    public boolean powerSaveColorEnabled = GestureConfig.DEFAULT_BATTERY_STATE_COLOR_ENABLED;
    public int customChargeColor = GestureConfig.DEFAULT_CUSTOM_CHARGE_COLOR;
    public int customLowBattColor = GestureConfig.DEFAULT_CUSTOM_LOW_BATT_COLOR;
    public int customPowerSaveColor = GestureConfig.DEFAULT_CUSTOM_POWER_SAVE_COLOR;
    public int customVpnColor = GestureConfig.DEFAULT_CUSTOM_VPN_COLOR;
    public int innerGapDp = 0;
    public String cellDisplayMode = GestureConfig.CELL_DISPLAY_ICON;
    public boolean singleDataSim = false;
    public boolean capsuleFillEnabled = false;
    public int capsuleFillColor = GestureConfig.DEFAULT_CAPSULE_FILL_COLOR;
    public int capsuleFillAlpha = GestureConfig.DEFAULT_CAPSULE_FILL_ALPHA;

    public boolean hapticEnabled = true;
    public boolean hasGestureActive = true;

    public float baseCapsuleWidthDp = 50f;
    public float baseRingWidthDp = 28f;
    public float baseRingHeightDp = 26f;
    public float baseHeightDp = 22.5f;
    public int tintColor = Color.WHITE;

    private float chargeAnimFraction = 1f;
    private ValueAnimator chargeAnimator;

    // 触摸防劫持下拉状态栏：记录按下坐标，一旦检测纵向/大幅滑动即立刻交还状态栏
    private float downRawX = 0f;
    private float downRawY = 0f;
    private boolean passedToShade = false;
    private final int touchSlop;

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);

    private final Path ccwPath = new Path();
    private final Path progressPath = new Path();
    private final PathMeasure pathMeasure = new PathMeasure();

    public CircularStatusView(Context context) {
        super(context);
        touchSlop = Math.max(8, ViewConfiguration.get(context).getScaledTouchSlop());

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);

        fillPaint.setStyle(Paint.Style.FILL);

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        textPaint.setFakeBoldText(true);
    }

    public void applyVisualConfig(GestureConfig cfg) {
        if (cfg == null) return;
        boolean layoutChanged = !cfg.style.equals(this.style) || this.scalePercent != cfg.scalePercent;
        this.style = cfg.style;
        this.scalePercent = GestureConfig.clampScale(cfg.scalePercent);
        this.offsetXdp = GestureConfig.clampOffsetX(cfg.offsetXdp);
        this.offsetYdp = GestureConfig.clampOffsetY(cfg.offsetYdp);
        this.lowBattThreshold = cfg.lowBattThreshold;
        this.colorMode = cfg.colorMode;
        this.chargeColorEnabled = cfg.chargeColorEnabled;
        this.powerSaveColorEnabled = cfg.powerSaveColorEnabled;
        this.customChargeColor = cfg.customChargeColor;
        this.customLowBattColor = cfg.customLowBattColor;
        this.customPowerSaveColor = cfg.customPowerSaveColor;
        this.customVpnColor = cfg.customVpnColor;
        this.innerGapDp = GestureConfig.clampInnerGap(cfg.innerGapDp);
        this.cellDisplayMode = cfg.cellDisplayMode != null ? cfg.cellDisplayMode : GestureConfig.CELL_DISPLAY_ICON;
        this.singleDataSim = cfg.singleDataSim;
        this.capsuleFillEnabled = cfg.capsuleFillEnabled;
        this.capsuleFillColor = cfg.capsuleFillColor;
        this.capsuleFillAlpha = GestureConfig.clampFillAlpha(cfg.capsuleFillAlpha);
        this.hapticEnabled = cfg.hapticEnabled;
        this.hasGestureActive = cfg.hasAnyGesture();

        syncOffsetXLayout();
        setTranslationY(dp2px(this.offsetYdp));
        if (layoutChanged) {
            requestLayout();
        }
        invalidate();
    }

    /**
     * 将水平偏移 (offsetXdp) 优先转换为父容器边距（Compose FrameLayout Wrapper 或常规 LinearLayout），
     * 让父布局真实感知占用宽度，避免负偏移时与左侧闹钟/勿扰/网速图标重叠。
     */
    public void syncOffsetXLayout() {
        android.view.ViewParent parent = getParent();
        android.view.ViewGroup.LayoutParams rawLp = getLayoutParams();
        if (parent instanceof android.widget.FrameLayout
                && "capsulebar_compose_wrapper".equals(((android.widget.FrameLayout) parent).getTag())
                && rawLp instanceof android.widget.FrameLayout.LayoutParams) {
            if (getTranslationX() != edgeClampOffsetPx) setTranslationX(edgeClampOffsetPx);
            android.widget.FrameLayout.LayoutParams flp = (android.widget.FrameLayout.LayoutParams) rawLp;
            int leftM = (this.offsetXdp > 0) ? Math.round(dp2px(this.offsetXdp)) : 0;
            int rightM = (this.offsetXdp < 0) ? Math.round(dp2px(-this.offsetXdp)) : 0;
            if (flp.leftMargin != leftM || flp.rightMargin != rightM) {
                flp.leftMargin = leftM;
                flp.rightMargin = rightM;
                setLayoutParams(flp);
                ((android.view.View) parent).requestLayout();
            }
            post(this::clampToScreenRightEdge);
            return;
        }
        if (parent instanceof android.widget.LinearLayout
                && rawLp instanceof android.widget.LinearLayout.LayoutParams) {
            if (getTranslationX() != 0f) setTranslationX(0f);
            android.widget.LinearLayout.LayoutParams llp = (android.widget.LinearLayout.LayoutParams) rawLp;
            int baseStartM = Math.round(dp2px(2f));
            int baseEndM = Math.round(dp2px(Math.max(2, this.baseEndMarginDp)));
            int leftM = baseStartM + ((this.offsetXdp > 0) ? Math.round(dp2px(this.offsetXdp)) : 0);
            int rightM = baseEndM + ((this.offsetXdp < 0) ? Math.round(dp2px(-this.offsetXdp)) : 0) + edgeClampRightMarginPx;
            if (llp.leftMargin != leftM || llp.rightMargin != rightM) {
                llp.leftMargin = leftM;
                llp.rightMargin = rightM;
                setLayoutParams(llp);
                ((android.view.View) parent).requestLayout();
            }
            post(this::clampToScreenRightEdge);
            return;
        }
        setTranslationX(dp2px(this.offsetXdp) + edgeClampOffsetPx);
        post(this::clampToScreenRightEdge);
    }

    private float edgeClampOffsetPx = 0f;
    public int baseEndMarginDp = 2;
    private int edgeClampRightMarginPx = 0;
    private final int[] screenLocBuf = new int[2];

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        post(this::clampToScreenRightEdge);
    }

    private void clampToScreenRightEdge() {
        int w = getWidth();
        if (w <= 0 || !isAttachedToWindow()) return;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        if (screenW <= 0) return;
        getLocationOnScreen(screenLocBuf);
        float safeRight = screenW - dp2px(12f);
        float currentRight = screenLocBuf[0] + w;
        float overflow = currentRight - safeRight;
        android.view.ViewParent parent = getParent();
        if (parent instanceof android.widget.LinearLayout
                && getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams) {
            // 在 LinearLayout 中通过增加 rightMargin 回拉，推动左侧兄弟视图（如网速）同步左移，绝不发生重叠
            if (overflow > 1.5f) {
                int add = Math.min(Math.round(dp2px(36f)) - edgeClampRightMarginPx, Math.round(overflow));
                if (add > 0) {
                    edgeClampRightMarginPx += add;
                    syncOffsetXLayout();
                }
            }
            return;
        }
        if (overflow > 1.5f) {
            edgeClampOffsetPx -= overflow;
            setTranslationX(getTranslationX() - overflow);
        } else if (edgeClampOffsetPx < 0f && overflow < -4f) {
            float recover = Math.min(-edgeClampOffsetPx, -overflow - 2f);
            if (recover > 1f) {
                edgeClampOffsetPx += recover;
                setTranslationX(getTranslationX() + recover);
            }
        }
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
        syncOffsetXLayout();
        setTranslationY(dp2px(offsetYdp));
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

    private boolean isCustomColorMode() {
        return GestureConfig.COLOR_MODE_CUSTOM.equals(colorMode);
    }

    private boolean isAccentDisabled() {
        return GestureConfig.COLOR_MODE_OFF.equals(colorMode);
    }

    private int resolveMonetAccentColor() {
        if (isAccentDisabled()) return tintColor;
        if (isCustomColorMode()) return customChargeColor;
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

    private int resolveVpnAccentColor() {
        if (isAccentDisabled()) return tintColor;
        if (isCustomColorMode()) return customVpnColor;
        boolean isDarkIcons = isDarkColor(tintColor);
        String[] resNames = isDarkIcons
                ? new String[]{"system_accent1_500", "system_accent1_400", "system_accent1_600"}
                : new String[]{"system_accent1_300", "system_accent1_400", "system_accent1_200"};
        int col = lookupSystemColor(resNames);
        if (col != 0) return col;

        int base = resolveMonetAccentColor();
        float[] hsv = new float[3];
        Color.colorToHSV(base, hsv);
        hsv[1] = Math.min(1f, hsv[1] * 1.15f);
        hsv[2] = Math.max(0.40f, hsv[2] * (isDarkIcons ? 0.78f : 0.88f));
        return Color.HSVToColor(hsv);
    }

    private int resolveLowBattColor() {
        if (isAccentDisabled()) return tintColor;
        if (isCustomColorMode()) return customLowBattColor;
        boolean isDarkIcons = isDarkColor(tintColor);
        String[] resNames = isDarkIcons
                ? new String[]{"system_error_600", "system_error_500"}
                : new String[]{"system_error_300", "system_error_200"};
        int col = lookupSystemColor(resNames);
        if (col != 0) return col;
        return isDarkIcons ? Color.parseColor("#BA1A1A") : Color.parseColor("#FF897D");
    }

    private int resolvePowerSaveColor() {
        if (customPowerSaveColor == GestureConfig.DEFAULT_CUSTOM_POWER_SAVE_COLOR && isDarkColor(tintColor)) {
            return 0xFFB87D00;
        }
        return customPowerSaveColor;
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
        float scale = scalePercent / 100f;
        boolean isRing = GestureConfig.STYLE_RING.equals(style);
        float baseW = isRing ? baseRingWidthDp : baseCapsuleWidthDp;
        float baseH = isRing ? baseRingHeightDp : baseHeightDp;
        int wPx = Math.max(1, Math.round(dp2px(baseW * scale)));
        int hPx = Math.max(1, Math.round(dp2px(baseH * scale)));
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
            HookBridge.log("CapsuleBar ALIVE v74 (v6.0 · API 101) style=" + style + " w=" + (int) w + " h=" + (int) h);
        }

        try {
            if (GestureConfig.STYLE_RING.equals(style)) {
                drawRingStyle(canvas, w, h);
            } else {
                drawCapsuleStyle(canvas, w, h);
            }
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar onDraw err: " + t);
        }
    }

    private int resolveActiveBatteryBarColor() {
        if (isCharging) {
            if (!chargeColorEnabled) return tintColor;
            if (customChargeColor == GestureConfig.DEFAULT_CUSTOM_CHARGE_COLOR && isDarkColor(tintColor)) {
                return 0xFF087F4E;
            }
            return customChargeColor;
        }
        if (isPowerSaveMode && powerSaveColorEnabled) return resolvePowerSaveColor();
        if (lowBattThreshold > 0 && batteryLevel <= lowBattThreshold) return resolveLowBattColor();
        return tintColor;
    }

    /**
     * 新增环形样式：上方开放底口圆环电量进度 + 中央 Wi-Fi/流量图标 + 底部开口单卡单行/双卡双行点阵（上 SIM1 下 SIM2）。
     */
    private int singleSignalSlot() {
        if (dataSlot == 0 || dataSlot == 1) return dataSlot;
        if (sim1Level >= 0) return 0;
        if (sim2Level >= 0) return 1;
        return -1;
    }

    private void drawRingStyle(Canvas canvas, float w, float h) {
        float minDim = Math.min(w, h);
        float strokeW = minDim * 0.072f;
        float pad = strokeW * 0.85f;
        float cx = w / 2f;
        float radius = (minDim - pad * 2f) / 2f;
        float cy = pad + radius;

        RectF arcRect = new RectF(cx - radius, cy - radius, cx + radius, cy + radius);
        if (capsuleFillEnabled) {
            drawInteriorFill(canvas, arcRect, radius, true);
        }
        // 开放底口圆弧：左下 148° 顺时针扫过顶部到右下 32°（总扫角 244°，底部留出宽敞 116° 开口）
        float startAngle = 148f;
        float totalSweep = 244f;

        strokePaint.setStrokeWidth(strokeW);
        strokePaint.setColor(adjustAlpha(tintColor, 0.25f));
        canvas.drawArc(arcRect, startAngle, totalSweep, false, strokePaint);

        float clampedPct = Math.max(0f, Math.min(1f, batteryLevel / 100f));
        float sweep = totalSweep * clampedPct * (isCharging ? chargeAnimFraction : 1f);
        if (sweep > 0f) {
            strokePaint.setColor(resolveActiveBatteryBarColor());
            canvas.drawArc(arcRect, startAngle, sweep, false, strokePaint);
        }

        int vpnAccentColor = (vpnOnWifi || vpnCellularSlot >= 0) ? resolveVpnAccentColor() : tintColor;

        // 中央网络图标：尺寸适中并略微上移，与底部信号点阵拉开清晰间距
        float iconSize = radius * 0.78f;
        float iconCy = cy - radius * 0.16f;
        if (wifiConnected) {
            drawWifiIcon(canvas, cx, iconCy, iconSize, true, wifiLevel, vpnAccentColor, strokeW);
        } else if (cellularDataActive) {
            boolean vpnOnData = (vpnCellularSlot >= 0 && !vpnOnWifi);
            int cellCol = vpnOnData ? vpnAccentColor : tintColor;
            if (GestureConfig.CELL_DISPLAY_GEN.equals(cellDisplayMode)) {
                drawCellularGenText(canvas, cx, iconCy, radius * 0.72f, resolveActiveCellularGen(), cellCol);
            } else {
                drawCellularDataIcon(canvas, cx, iconCy, iconSize * 0.88f, cellCol, strokeW);
            }
        } else {
            drawWifiIcon(canvas, cx, iconCy, iconSize, false, 0, vpnAccentColor, strokeW);
        }

        // 底部开口信号点阵：单卡模式将上网卡居中显示。
        int selectedSlot = singleSignalSlot();
        boolean hasSim1 = sim1Level >= 0 && (!singleDataSim || selectedSlot == 0);
        boolean hasSim2 = sim2Level >= 0 && (!singleDataSim || selectedSlot == 1);
        boolean dualSim = hasSim1 && hasSim2;

        float dotRadius = Math.max(1.2f, minDim * 0.040f);
        float maxSpanW = radius * 1.34f;

        if (dualSim) {
            float topRowY = cy + radius * 0.46f;
            float botRowY = Math.min(h - dotRadius * 1.3f, topRowY + dotRadius * 3.0f);
            drawCenteredRingDots(canvas, cx, topRowY, maxSpanW, sim1Level, sim1Is5G ? 5 : 4,
                    vpnCellularSlot == 0 && !vpnOnWifi, vpnAccentColor, dotRadius);
            drawCenteredRingDots(canvas, cx, botRowY, maxSpanW, sim2Level, sim2Is5G ? 5 : 4,
                    vpnCellularSlot == 1 && !vpnOnWifi, vpnAccentColor, dotRadius);
        } else {
            float singleRowY = Math.min(h - dotRadius * 1.3f, cy + radius * 0.62f);
            int lvl = hasSim1 ? sim1Level : (hasSim2 ? sim2Level : 0);
            int cnt = hasSim1 ? (sim1Is5G ? 5 : 4) : (hasSim2 ? (sim2Is5G ? 5 : 4) : 4);
            boolean vpn = (hasSim1 && vpnCellularSlot == 0 && !vpnOnWifi)
                    || (hasSim2 && vpnCellularSlot == 1 && !vpnOnWifi);
            drawCenteredRingDots(canvas, cx, singleRowY, maxSpanW, lvl, cnt, vpn, vpnAccentColor, dotRadius);
        }
    }

    private void drawCenteredRingDots(Canvas canvas, float cx, float rowY, float maxSpanW,
                                      int level, int dotCount, boolean vpnActive, int vpnAccentColor, float dotRadius) {
        float spacing = (dotCount > 1) ? Math.min(dotRadius * 4.2f, maxSpanW / (dotCount - 1)) : 0f;
        float totalSpan = (dotCount - 1) * spacing;
        float startX = cx - totalSpan / 2f;
        int litColor = vpnActive ? vpnAccentColor : tintColor;
        int litCount = (dotCount == 5)
                ? Math.round(Math.max(0, Math.min(4, level)) * 5f / 4f)
                : Math.max(0, Math.min(4, level));

        for (int i = 0; i < dotCount; i++) {
            fillPaint.setColor(i < litCount ? litColor : adjustAlpha(tintColor, 0.25f));
            canvas.drawCircle(startX + i * spacing, rowY, dotRadius, fillPaint);
        }
    }

    /**
     * 经典三合一胶囊样式。
     */
    private void drawCapsuleStyle(Canvas canvas, float w, float h) {
        float strokeW = h * 0.085f;
        float pad = strokeW * 0.78f;
        float left = pad;
        float top = pad;
        float right = w - pad;
        float bottom = h - pad;
        float radius = (bottom - top) / 2f;
        float cx = (left + right) / 2f;
        float cy = (top + bottom) / 2f;

        if (capsuleFillEnabled) {
            drawInteriorFill(canvas, new RectF(left, top, right, bottom), radius, false);
        }

        float dotRadius = Math.max(1.5f, strokeW * 0.70f);
        float dotSpacing = w * 0.092f;
        float metaTextSize = h * 0.24f;
        float straightLeft = left + radius;
        float straightRight = right - radius;

        int selectedSlot = singleSignalSlot();
        boolean hasSim1 = sim1Level >= 0 && (!singleDataSim || selectedSlot == 0);
        boolean hasSim2 = sim2Level >= 0 && (!singleDataSim || selectedSlot == 1);
        boolean dualSim = hasSim1 && hasSim2;

        boolean hasTopDots = dualSim;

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
            botLevel = sim1Level;
            botDotCount = sim1Is5G ? 5 : 4;
            botRoam = sim1Roam;
            botVpn = (vpnCellularSlot == 0 && !vpnOnWifi);
        } else if (hasSim2) {
            botLevel = sim2Level;
            botDotCount = sim2Is5G ? 5 : 4;
            botRoam = sim2Roam;
            botVpn = (vpnCellularSlot == 1 && !vpnOnWifi);
        } else {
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

        if (right - radius > botGapRight) {
            ccwPath.lineTo(botGapRight, bottom);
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
        int activeBarColor = resolveActiveBatteryBarColor();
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

        int vpnAccentColor = (vpnOnWifi || vpnCellularSlot >= 0) ? resolveVpnAccentColor() : tintColor;

        if (hasTopDots) {
            drawSignalDots(canvas, top, topGroup, topLevel, topDotCount,
                    topVpn, vpnAccentColor, topRoam, dotSpacing, dotRadius, metaTextSize);
        }
        drawSignalDots(canvas, bottom, botGroup, botLevel, botDotCount,
                botVpn, vpnAccentColor, botRoam, dotSpacing, dotRadius, metaTextSize);

        String batText = String.valueOf(batteryLevel);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(batteryLevel >= 100 ? h * 0.43f : h * 0.49f);
        Rect inkR = new Rect();
        try { textPaint.getTextBounds(batText, 0, batText.length(), inkR); }
        catch (Throwable ignored) { inkR.set(0, 0, 0, 0); }
        float batW = textPaint.measureText(batText);
        float batHalfW = (inkR.width() > 0 ? inkR.width() : batW) * 0.5f;

        boolean useGenText = !wifiConnected && cellularDataActive
                && GestureConfig.CELL_DISPLAY_GEN.equals(cellDisplayMode);
        String genText = useGenText ? resolveActiveCellularGen() : null;
        float iconHalfW;
        if (useGenText) {
            textPaint.setTextSize(h * 0.49f);
            iconHalfW = textPaint.measureText(genText) * 0.5f;
        } else {
            iconHalfW = h * 0.24f;
        }

        // 左右两侧元素相对胶囊水平中心 cx 严格等距（halfDist），支持用户自定义间距微调
        float baseHalfDist = (right - left) * 0.235f;
        float deltaHalf = dp2px(innerGapDp * (scalePercent / 100f)) * 0.5f;
        float maxElemHalf = Math.max(iconHalfW, batHalfW);
        float minHalfDist = maxElemHalf + dp2px(0.6f);
        float maxHalfDist = Math.max(minHalfDist, (right - left) * 0.5f - maxElemHalf - strokeW * 1.15f);
        float halfDist = Math.max(minHalfDist, Math.min(maxHalfDist, baseHalfDist + deltaHalf));

        float netIconCx = cx - halfDist;
        float batCenterX = cx + halfDist;

        if (wifiConnected) {
            drawWifiIcon(canvas, netIconCx, cy, h * 0.48f, true, wifiLevel, vpnAccentColor, strokeW);
        } else if (cellularDataActive) {
            boolean vpnOnData = (vpnCellularSlot >= 0 && !vpnOnWifi);
            int cellCol = vpnOnData ? vpnAccentColor : tintColor;
            if (useGenText) {
                drawCellularGenText(canvas, netIconCx, cy, h * 0.49f, genText, cellCol);
            } else {
                drawCellularDataIcon(canvas, netIconCx, cy, h * 0.44f, cellCol, strokeW);
            }
        } else {
            drawWifiIcon(canvas, netIconCx, cy, h * 0.48f, false, 0, vpnAccentColor, strokeW);
        }

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(tintColor);
        textPaint.setTextSize(batteryLevel >= 100 ? h * 0.43f : h * 0.49f);
        float batX = (inkR.width() > 0)
                ? (batCenterX - (inkR.left + inkR.right) * 0.5f)
                : (batCenterX - batW * 0.5f);

        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textBaseline = cy - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(batText, batX, textBaseline, textPaint);
    }

    private String resolveActiveCellularGen() {
        String g = null;
        if (dataSlot == 0) {
            g = (sim1NetGen != null && !sim1NetGen.isEmpty()) ? sim1NetGen : (sim1Is5G ? "5G" : "4G");
        } else if (dataSlot == 1) {
            g = (sim2NetGen != null && !sim2NetGen.isEmpty()) ? sim2NetGen : (sim2Is5G ? "5G" : "4G");
        } else if (sim1Level >= 0) {
            g = (sim1NetGen != null && !sim1NetGen.isEmpty()) ? sim1NetGen : (sim1Is5G ? "5G" : "4G");
        } else if (sim2Level >= 0) {
            g = (sim2NetGen != null && !sim2NetGen.isEmpty()) ? sim2NetGen : (sim2Is5G ? "5G" : "4G");
        }
        return (g != null && !g.isEmpty()) ? g : "4G";
    }

    private void drawCellularGenText(Canvas canvas, float cx, float cy, float textSize, String genText, int color) {
        if (genText == null || genText.isEmpty()) genText = "4G";
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(color);
        textPaint.setTextSize(textSize);
        textPaint.setStyle(Paint.Style.FILL);
        Rect r = new Rect();
        try { textPaint.getTextBounds(genText, 0, genText.length(), r); }
        catch (Throwable ignored) { r.set(0, 0, 0, 0); }
        float tw = textPaint.measureText(genText);
        float x = (r.width() > 0) ? (cx - (r.left + r.right) * 0.5f) : (cx - tw * 0.5f);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(genText, x, baseline, textPaint);
    }

    private void drawWifiIcon(Canvas canvas, float cx, float cy, float size,
                              boolean connected, int level, int vpnAccentColor, float restoreStrokeW) {
        int activeCol = connected ? (vpnOnWifi ? vpnAccentColor : tintColor)
                : adjustAlpha(tintColor, 0.38f);
        int dimCol = adjustAlpha(tintColor, 0.38f);

        float dotY = cy + size * 0.34f;
        fillPaint.setColor((connected && level >= 1) ? activeCol : dimCol);
        canvas.drawCircle(cx, dotY, size * 0.145f, fillPaint);

        strokePaint.setStrokeWidth(Math.max(1.8f, size * 0.165f));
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

    private void drawCellularDataIcon(Canvas canvas, float cx, float cy, float size,
                                      int color, float restoreStrokeW) {
        float sw = Math.max(1.8f, size * 0.165f);
        strokePaint.setStrokeWidth(sw);
        strokePaint.setColor(color);

        float dx = size * 0.28f;
        float topY = cy - size * 0.38f;
        float botY = cy + size * 0.38f;
        float head = size * 0.22f;

        float lx = cx - dx;
        canvas.drawLine(lx, botY, lx, topY, strokePaint);
        canvas.drawLine(lx - head, topY + head, lx, topY, strokePaint);
        canvas.drawLine(lx + head, topY + head, lx, topY, strokePaint);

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

    /**
     * 修复部分机型在胶囊处无法下拉状态栏：
     * - 无手势时直接穿透；
     * - 有手势时，一旦检测到纵向或超过阈值的滑动，立即取消点击/长按并返回 false 交还状态栏下拉。
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (!hasGestureActive) return false;
        int act = ev.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            downRawX = ev.getRawX();
            downRawY = ev.getRawY();
            passedToShade = false;
            ViewParent p = getParent();
            if (p != null) p.requestDisallowInterceptTouchEvent(false);
        } else if (act == MotionEvent.ACTION_MOVE && !passedToShade) {
            float dx = Math.abs(ev.getRawX() - downRawX);
            float dy = Math.abs(ev.getRawY() - downRawY);
            if (dy > touchSlop || dx > touchSlop) {
                passedToShade = true;
                cancelLongPress();
                setPressed(false);
                MotionEvent cancel = MotionEvent.obtain(ev);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(false);
                return false;
            }
        } else if (passedToShade) {
            return false;
        }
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
        if (passedToShade) return false;
        triggerHaptic(false);
        return super.performClick();
    }

    @Override
    public boolean performLongClick() {
        if (passedToShade) return false;
        triggerHaptic(true);
        return super.performLongClick();
    }

    private void drawInteriorFill(Canvas canvas, RectF rect, float radius, boolean isCircle) {
        int baseAlpha = Math.max(0, Math.min(255, Math.round(255f * (capsuleFillAlpha / 100f))));
        if (baseAlpha <= 0) return;
        fillPaint.setColor(Color.argb(
                baseAlpha,
                Color.red(capsuleFillColor),
                Color.green(capsuleFillColor),
                Color.blue(capsuleFillColor)));
        if (isCircle) {
            canvas.drawCircle(rect.centerX(), rect.centerY(), radius, fillPaint);
        } else {
            canvas.drawRoundRect(rect, radius, radius, fillPaint);
        }
    }

    private int adjustAlpha(int color, float factor) {
        int alpha = Math.max(0, Math.min(255, (int) (Color.alpha(color) * factor)));
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }
}
