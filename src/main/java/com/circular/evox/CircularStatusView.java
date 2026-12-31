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
    public int sim1MaxLevel = 4;
    public int sim2MaxLevel = 4;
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

    public boolean btOn = false;
    public boolean btConnected = false;
    public boolean nfcOn = false;
    public int ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL;
    public float powerWatts = 0f;
    public boolean alarmOn = false;
    public boolean locationOn = false;
    public boolean dndOn = false;
    public boolean hotspotOn = false;
    public float batteryTempC = 0f;
    public boolean airplaneOn = false;
    public long rxBps = 0L;
    public long txBps = 0L;

    // 外观、缩放与颜色配置（支持热更新）
    public String style = GestureConfig.STYLE_CAPSULE;
    public int scalePercent = 100;
    public int offsetXdp = 0;
    public int offsetYdp = 0;
    public String colorMode = GestureConfig.COLOR_MODE_MONET;
    public int customChargeColor = GestureConfig.DEFAULT_CUSTOM_CHARGE_COLOR;
    public int customFastChargeColor = GestureConfig.DEFAULT_CUSTOM_FAST_CHARGE_COLOR;
    public int customLowBattColor = GestureConfig.DEFAULT_CUSTOM_LOW_BATT_COLOR;
    public int customPowerSaveColor = GestureConfig.DEFAULT_CUSTOM_POWER_SAVE_COLOR;
    public int customVpnColor = GestureConfig.DEFAULT_CUSTOM_VPN_COLOR;
    public int innerGapDp = 0;
    public String cellDisplayMode = GestureConfig.CELL_DISPLAY_ICON;
    public boolean capsuleFillEnabled = false;
    public int capsuleFillColor = GestureConfig.DEFAULT_CAPSULE_FILL_COLOR;
    public int capsuleFillAlpha = GestureConfig.DEFAULT_CAPSULE_FILL_ALPHA;
    public boolean adaptiveWidth = true;
    public String capsuleItems = GestureConfig.DEFAULT_CAPSULE_ITEMS;
    public int capsuleMaxItems = GestureConfig.DEFAULT_CAPSULE_MAX_ITEMS;
    public String ringCenterItem = GestureConfig.DEFAULT_RING_CENTER_ITEM;
    public boolean antiBurnIn = true;
    public boolean chargingWavyProgress = false;
    public boolean capsuleSeparatorDot = true;
    public boolean showWifiIcon = true;
    public boolean showSignalDots = true;
    public boolean noSimBottomBattery = false;
    public boolean christmasSnowBadge = false;
    public boolean ringChargeLightning = true;
    public String ringBoltPos = GestureConfig.RING_BOLT_TOP;
    public String ringOuterInfo = GestureConfig.RING_OUTER_INFO_NONE;
    public String ringOuterSide = GestureConfig.RING_OUTER_SIDE_LEFT;
    public boolean isPreviewMode = false;
    public boolean previewMode = false;
    public float previewZoomScale = 1f;
    private boolean isInPreview() { return isPreviewMode || previewMode; }

    // 防烧屏微移周期（12 步轨道错开 + 轻微宽高形变，不动 LayoutParams）
    private static final float[][] BURN_IN_ORBIT = new float[][]{
            {0f, 0f, 0f, 0f},
            {1.1f, -0.7f, -0.6f, -0.5f},
            {-1.0f, 0.8f, 0.6f, -0.4f},
            {0.8f, 0.9f, -0.5f, 0.5f},
            {-1.1f, -0.8f, 0.5f, 0.4f},
            {1.3f, 0.0f, -0.7f, 0.0f},
            {-0.6f, 1.0f, 0.4f, -0.6f},
            {0.6f, -1.0f, -0.4f, 0.6f},
            {-1.3f, 0.2f, 0.7f, -0.2f},
            {0.9f, -0.5f, -0.5f, 0.5f},
            {-0.7f, -0.9f, 0.4f, 0.5f},
            {0.4f, 0.8f, -0.3f, -0.5f}
    };
    public float baseVisualScale = 1f;
    public float restingTranslationX = 0f;
    public boolean isTransitionOverlay = false;
    public boolean suppressDrawForGlide = false;
    private int burnInStepOffset = 0;
    private int lastVisibleCapsuleCount = -1;
    private int lastDesiredWidthPx = 0;
    private boolean desiredWidthDirty = false;
    private BurnInTicker burnInTicker;

    private static final class BurnInTicker implements Runnable {
        private final java.lang.ref.WeakReference<CircularStatusView> ref;

        BurnInTicker(CircularStatusView v) {
            this.ref = new java.lang.ref.WeakReference<>(v);
        }

        @Override
        public void run() {
            CircularStatusView v = ref.get();
            if (v == null || !v.isAttachedToWindow()) return;
            if (v.antiBurnIn && v.isShown()) {
                v.postInvalidate();
            }
            v.postDelayed(this, 60_000L);
        }
    }

    public boolean singleDataSim = false;
    public int contentScalePercent = 100;
    public int iconScalePercent = 100;
    public int fontWeight = GestureConfig.DEFAULT_FONT_WEIGHT;
    public String ringShapeMode = GestureConfig.RING_SHAPE_OPEN;
    public boolean hapticEnabled = true;
    public boolean hasGestureActive = true;

    public float baseCapsuleWidthDp = 50f;
    public float baseRingWidthDp = 28f;
    public float baseRingHeightDp = 26f;
    public float baseHeightDp = 22.5f;
    public int tintColor = Color.WHITE;

    private float chargeAnimFraction = 1f;
    private ValueAnimator chargeAnimator;
    private float wavePhase = 0f;
    private ValueAnimator waveAnimator;
    private final Path wavePath = new Path();
    private float ringFlowPhase = 0f;
    private ValueAnimator ringFlowAnimator;
    private final Path boltPath = new Path();
    private final float[] wavePos = new float[2];
    private final float[] waveTan = new float[2];

    // 触摸防劫持下拉状态栏：记录按下坐标，一旦检测纵向/大幅滑动即立刻交还状态栏
    private float downRawX = 0f;
    private float downRawY = 0f;
    private boolean passedToShade = false;
    private final int touchSlop;

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private Typeface cachedCellularGenTypeface = null;
    private Typeface cachedClockBaseRef = null;
    private String cachedClockVarRef = null;
    private String cachedResolvedVariation = null;
    private static final float CUSTOM_WEIGHT_STROKE_STEP = 0.025f;
    private int cachedCellularGenWeightAdj = Integer.MIN_VALUE;
    private int cachedCustomFontWeight = Integer.MIN_VALUE;
    private static volatile Typeface capturedClockBaseTypeface = null;
    private static volatile String capturedClockFontVariation = null;
    private boolean clockFontCaptureAttempted = false;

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
        applyCurrentTextTypeface();
        textPaint.setFakeBoldText(false);
        textPaint.setFontFeatureSettings("pnum");
    }

    public void applyVisualConfig(GestureConfig cfg) {
        if (cfg == null) return;
        boolean layoutChanged = !cfg.style.equals(this.style)
                || this.scalePercent != cfg.scalePercent
                || this.contentScalePercent != GestureConfig.clampContentScale(cfg.contentScalePercent)
                || this.iconScalePercent != GestureConfig.clampContentScale(cfg.iconScalePercent)
                || !GestureConfig.RING_SHAPE_OPEN.equals(this.ringShapeMode) != !GestureConfig.RING_SHAPE_OPEN.equals(cfg.ringShapeMode)
                || this.adaptiveWidth != cfg.adaptiveWidth
                || this.capsuleSeparatorDot != cfg.capsuleSeparatorDot
                || this.showWifiIcon != cfg.showWifiIcon
                || this.capsuleMaxItems != cfg.capsuleMaxItems
                || !cfg.capsuleItems.equals(this.capsuleItems)
                || !String.valueOf(this.ringOuterInfo).equals(String.valueOf(cfg.ringOuterInfo))
                || !String.valueOf(this.ringOuterSide).equals(String.valueOf(cfg.ringOuterSide))
                || this.innerGapDp != GestureConfig.clampInnerGap(cfg.innerGapDp)
                || !String.valueOf(this.cellDisplayMode).equals(String.valueOf(cfg.cellDisplayMode != null ? cfg.cellDisplayMode : GestureConfig.CELL_DISPLAY_ICON));
        this.style = cfg.style;
        this.scalePercent = GestureConfig.clampScale(cfg.scalePercent);
        this.offsetXdp = GestureConfig.clampOffsetX(cfg.offsetXdp);
        this.offsetYdp = GestureConfig.clampOffsetY(cfg.offsetYdp);
        this.lowBattThreshold = cfg.lowBattThreshold;
        this.colorMode = cfg.colorMode;
        this.customChargeColor = cfg.customChargeColor;
        this.customFastChargeColor = cfg.customFastChargeColor;
        this.customLowBattColor = cfg.customLowBattColor;
        this.customPowerSaveColor = cfg.customPowerSaveColor;
        this.customVpnColor = cfg.customVpnColor;
        this.innerGapDp = GestureConfig.clampInnerGap(cfg.innerGapDp);
        this.cellDisplayMode = cfg.cellDisplayMode != null ? cfg.cellDisplayMode : GestureConfig.CELL_DISPLAY_ICON;
        this.capsuleFillEnabled = cfg.capsuleFillEnabled;
        this.capsuleFillColor = cfg.capsuleFillColor;
        this.capsuleFillAlpha = GestureConfig.clampFillAlpha(cfg.capsuleFillAlpha);
        this.adaptiveWidth = cfg.adaptiveWidth;
        this.capsuleMaxItems = GestureConfig.clampMaxItems(cfg.capsuleMaxItems);
        this.capsuleItems = GestureConfig.joinCapsuleItems(GestureConfig.parseCapsuleItems(cfg.capsuleItems, this.capsuleMaxItems));
        this.ringCenterItem = cfg.ringCenterItem != null ? cfg.ringCenterItem : GestureConfig.DEFAULT_RING_CENTER_ITEM;
        this.antiBurnIn = cfg.antiBurnIn;
        this.chargingWavyProgress = cfg.chargingWavyProgress;
        this.capsuleSeparatorDot = cfg.capsuleSeparatorDot;
        this.singleDataSim = cfg.singleDataSim;
        this.contentScalePercent = GestureConfig.clampContentScale(cfg.contentScalePercent);
        this.iconScalePercent = GestureConfig.clampContentScale(cfg.iconScalePercent);
        int newFontWeight = GestureConfig.clampFontWeight(cfg.fontWeight);
        if (this.fontWeight != newFontWeight) layoutChanged = true;
        this.fontWeight = newFontWeight;
        this.ringShapeMode = cfg.ringShapeMode != null ? cfg.ringShapeMode : GestureConfig.RING_SHAPE_OPEN;
        this.showWifiIcon = cfg.showWifiIcon;
        this.showSignalDots = cfg.showSignalDots;
        this.noSimBottomBattery = cfg.noSimBottomBattery;
        this.christmasSnowBadge = cfg.christmasSnowBadge;
        this.ringChargeLightning = cfg.ringChargeLightning;
        this.ringBoltPos = cfg.ringBoltPos != null ? cfg.ringBoltPos : GestureConfig.RING_BOLT_TOP;
        this.ringOuterInfo = cfg.ringOuterInfo != null ? cfg.ringOuterInfo : GestureConfig.RING_OUTER_INFO_NONE;
        this.ringOuterSide = cfg.ringOuterSide != null ? cfg.ringOuterSide : GestureConfig.RING_OUTER_SIDE_LEFT;
        applyCurrentTextTypeface();
        syncWaveAnimator();
        syncRingFlowAnimator();
        this.hapticEnabled = cfg.hapticEnabled;
        if (isInPreview()) {
            this.hasGestureActive = false;
            setClickable(false);
            setLongClickable(false);
            setTranslationX(0f);
            setTranslationY(0f);
        } else {
            this.hasGestureActive = cfg.hasAnyGesture();
            setClickable(this.hasGestureActive);
            setLongClickable(this.hasGestureActive);
            syncOffsetXLayout();
            setTranslationY(dp2px(this.offsetYdp));
        }
        if (layoutChanged) {
            this.desiredWidthDirty = true;
            requestHierarchyRelayout();
        }
        invalidate();
    }

    /**
     * 将水平偏移 (offsetXdp) 转换为真实布局占位（负偏移增加右侧 margin 或自身右侧占位宽度，
     * 推动左侧勿扰/静音/蓝牙/网速图标同步左移，绝不重叠；正偏移不增大 leftMargin，
     * 先消耗 baseEndMargin 再用 translationX 真正右移胶囊，避免反推左侧图标产生空隙）。
     */
    public void syncOffsetXLayout() {
        if (isTransitionOverlay) return;
        if (isInPreview()) {
            setLayoutRightPadPx(0);
            this.restingTranslationX = 0f;
            if (getTranslationX() != 0f) setTranslationX(0f);
            return;
        }
        android.view.ViewParent parent = getParent();
        android.view.ViewGroup.LayoutParams rawLp = getLayoutParams();
        if (parent instanceof android.widget.FrameLayout
                && "capsulebar_compose_wrapper".equals(((android.widget.FrameLayout) parent).getTag())
                && rawLp instanceof android.widget.FrameLayout.LayoutParams) {
            setLayoutRightPadPx(0);
            android.widget.FrameLayout.LayoutParams flp = (android.widget.FrameLayout.LayoutParams) rawLp;
            int rightM = (this.offsetXdp < 0) ? Math.round(dp2px(-this.offsetXdp)) : 0;
            float tx = ((this.offsetXdp > 0) ? dp2px(this.offsetXdp) : 0f) + edgeClampOffsetPx;
            this.restingTranslationX = tx;
            if (getTranslationX() != tx) setTranslationX(tx);
            if (flp.leftMargin != 0 || flp.rightMargin != rightM) {
                flp.leftMargin = 0;
                flp.rightMargin = rightM;
                setLayoutParams(flp);
                ((android.view.View) parent).requestLayout();
            }
            post(this::clampToScreenRightEdge);
            return;
        }
        if (parent instanceof android.widget.LinearLayout
                && rawLp instanceof android.widget.LinearLayout.LayoutParams) {
            setLayoutRightPadPx(0);
            android.widget.LinearLayout.LayoutParams llp = (android.widget.LinearLayout.LayoutParams) rawLp;
            int baseStartM = Math.round(dp2px(2f));
            int baseEndM = Math.round(dp2px(Math.max(2, this.baseEndMarginDp)));
            int rightM;
            float tx;
            if (this.offsetXdp <= 0) {
                rightM = baseEndM + Math.round(dp2px(-this.offsetXdp)) + edgeClampRightMarginPx;
                tx = 0f;
            } else {
                int posPx = Math.round(dp2px(this.offsetXdp));
                int usedMargin = Math.min(baseEndM, posPx);
                rightM = Math.max(0, baseEndM - usedMargin) + edgeClampRightMarginPx;
                tx = (posPx - usedMargin) + edgeClampOffsetPx;
            }
            this.restingTranslationX = tx;
            if (getTranslationX() != tx) setTranslationX(tx);
            if (llp.leftMargin != baseStartM || llp.rightMargin != rightM) {
                llp.leftMargin = baseStartM;
                llp.rightMargin = rightM;
                setLayoutParams(llp);
                ((android.view.View) parent).requestLayout();
            }
            post(this::clampToScreenRightEdge);
            return;
        }
        // 非 LinearLayout 容器（如 HyperOS 4 MiuiStatusBatteryContainer / RelativeLayout / ConstraintLayout / FrameLayout）：
        // 负偏移通过自身右侧占位宽度 (layoutRightPadPx) 让父布局自然将左侧勿扰/静音/蓝牙/网速图标同步左推，避免 translationX 覆盖左侧图标
        if (this.offsetXdp < 0) {
            int padPx = Math.round(dp2px(-this.offsetXdp));
            setLayoutRightPadPx(padPx);
            this.restingTranslationX = edgeClampOffsetPx;
            if (getTranslationX() != edgeClampOffsetPx) setTranslationX(edgeClampOffsetPx);
        } else {
            setLayoutRightPadPx(0);
            float tx = dp2px(this.offsetXdp) + edgeClampOffsetPx;
            this.restingTranslationX = tx;
            if (getTranslationX() != tx) setTranslationX(tx);
        }
        post(this::clampToScreenRightEdge);
    }

    private void setLayoutRightPadPx(int padPx) {
        int clamped = Math.max(0, padPx);
        if (this.layoutRightPadPx != clamped) {
            this.layoutRightPadPx = clamped;
            requestLayout();
            android.view.ViewParent p = getParent();
            if (p instanceof android.view.View) {
                ((android.view.View) p).requestLayout();
            }
        }
    }

    private float edgeClampOffsetPx = 0f;
    public int baseEndMarginDp = 2;
    private int edgeClampRightMarginPx = 0;
    private int layoutRightPadPx = 0;
    private int lastClampedScreenW = 0;
    private final int[] screenLocBuf = new int[2];

    @Override
    protected void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        cachedCellularGenTypeface = null;
        cachedCellularGenWeightAdj = Integer.MIN_VALUE;
        // 横竖屏切换或锁屏旋转切回竖屏时立即复位右缘防溢出补偿，防止旧方向补偿残留导致偏左不贴边
        if (edgeClampRightMarginPx != 0 || edgeClampOffsetPx != 0f) {
            edgeClampRightMarginPx = 0;
            edgeClampOffsetPx = 0f;
            syncOffsetXLayout();
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (!isInPreview()) post(this::clampToScreenRightEdge);
    }

    private void clampToScreenRightEdge() {
        if (isTransitionOverlay || isInPreview()) return;
        int w = getWidth();
        if (w <= 0 || !isAttachedToWindow() || !isShown()) return;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        if (screenW <= 0) return;
        // 屏幕宽度变化（横竖屏切换 / 横屏锁屏后亮屏转竖屏）：先清零补偿，等待新方向稳定布局后再判定
        if (lastClampedScreenW != 0 && lastClampedScreenW != screenW) {
            lastClampedScreenW = screenW;
            if (edgeClampRightMarginPx != 0 || edgeClampOffsetPx != 0f) {
                edgeClampRightMarginPx = 0;
                edgeClampOffsetPx = 0f;
                syncOffsetXLayout();
            }
            return;
        }
        lastClampedScreenW = screenW;
        // 旋转过渡帧拦截：StatusBar 根容器尚未完成新方向布局时（rootW != screenW），绝不根据旧坐标累加补偿
        android.view.View root = getRootView();
        int rootW = root != null ? root.getWidth() : 0;
        if (rootW > 0 && Math.abs(rootW - screenW) > 4) return;

        getLocationOnScreen(screenLocBuf);
        if (screenLocBuf[0] < 0 || screenLocBuf[0] >= screenW) return;
        // 仅在真正超出物理屏幕右缘（保留 2dp 安全边）时介入，不覆盖系统自身的圆角/状态栏 paddingEnd
        int contentW = Math.max(1, w - Math.max(0, layoutRightPadPx));
        float safeRight = screenW - dp2px(2f);
        float visualExtraRight = Math.max(0f, (baseVisualScale - 1f) * contentW * 0.5f);
        float currentRight = screenLocBuf[0] + contentW + visualExtraRight;
        float overflow = currentRight - safeRight;
        android.view.ViewParent parent = getParent();
        if (parent instanceof android.widget.LinearLayout
                && getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams
                && this.offsetXdp <= 0) {
            // 在 LinearLayout 中通过调整 rightMargin 回拉/恢复，推动左侧兄弟视图同步移动且避免永久残留偏左
            if (overflow > 1.5f) {
                int add = Math.min(Math.round(dp2px(36f)) - edgeClampRightMarginPx, Math.round(overflow));
                if (add > 0) {
                    edgeClampRightMarginPx += add;
                    syncOffsetXLayout();
                }
            } else if (edgeClampRightMarginPx > 0 && overflow < -1.5f) {
                int sub = Math.min(edgeClampRightMarginPx, Math.round(-overflow));
                if (sub > 0) {
                    edgeClampRightMarginPx -= sub;
                    syncOffsetXLayout();
                }
            }
            return;
        }
        if (overflow > 1.5f) {
            edgeClampOffsetPx -= overflow;
            restingTranslationX -= overflow;
            setTranslationX(restingTranslationX);
        } else if (edgeClampOffsetPx < 0f && overflow < -4f) {
            float recover = Math.min(-edgeClampOffsetPx, -overflow - 2f);
            if (recover > 1f) {
                edgeClampOffsetPx += recover;
                restingTranslationX += recover;
                setTranslationX(restingTranslationX);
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
        syncWaveAnimator();
        syncRingFlowAnimator();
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


    private void syncWaveAnimator() {
        if (isCharging && chargingWavyProgress && !GestureConfig.STYLE_RING.equals(style) && isAttachedToWindow()) {
            if (waveAnimator == null) {
                waveAnimator = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2.0));
                waveAnimator.setDuration(1600);
                waveAnimator.setRepeatCount(ValueAnimator.INFINITE);
                waveAnimator.setInterpolator(new android.view.animation.LinearInterpolator());
                waveAnimator.addUpdateListener(anim -> {
                    wavePhase = (float) anim.getAnimatedValue();
                    invalidate();
                });
                waveAnimator.start();
            }
        } else {
            stopWaveAnimator();
        }
    }

    private void stopWaveAnimator() {
        if (waveAnimator != null) {
            waveAnimator.cancel();
            waveAnimator = null;
        }
        wavePhase = 0f;
    }

    private void syncRingFlowAnimator() {
        if (isCharging && GestureConfig.STYLE_RING.equals(style) && isAttachedToWindow()) {
            if (ringFlowAnimator == null) {
                ringFlowAnimator = ValueAnimator.ofFloat(0f, 1f);
                ringFlowAnimator.setDuration(1800);
                ringFlowAnimator.setRepeatCount(ValueAnimator.INFINITE);
                ringFlowAnimator.setInterpolator(new android.view.animation.LinearInterpolator());
                ringFlowAnimator.addUpdateListener(anim -> {
                    ringFlowPhase = (float) anim.getAnimatedValue();
                    invalidate();
                });
                ringFlowAnimator.start();
            }
        } else {
            stopRingFlowAnimator();
        }
    }

    private void stopRingFlowAnimator() {
        if (ringFlowAnimator != null) {
            ringFlowAnimator.cancel();
            ringFlowAnimator = null;
        }
        ringFlowPhase = 0f;
    }



    /**
     * MD3E 风格波浪进度条：沿 PathMeasure 的切线法向叠加平滑正弦波。
     */
    private void drawWavySegment(Canvas canvas, PathMeasure pm, float startDist, float drawLen, float strokeW) {
        if (drawLen <= 1f) return;
        wavePath.reset();
        float step = Math.max(1.8f, strokeW * 0.65f);
        float amp = strokeW * 0.52f;
        float freq = (float) (Math.PI * 2.0 / Math.max(10f, strokeW * 3.8f));
        boolean first = true;
        for (float d = 0f; d <= drawLen; d += step) {
            float sample = Math.min(startDist + d, startDist + drawLen);
            if (!pm.getPosTan(sample, wavePos, waveTan)) continue;
            float nx = -waveTan[1];
            float ny = waveTan[0];
            float off = (float) Math.sin(d * freq - wavePhase) * amp;
            float px = wavePos[0] + nx * off;
            float py = wavePos[1] + ny * off;
            if (first) {
                wavePath.moveTo(px, py);
                first = false;
            } else {
                wavePath.lineTo(px, py);
            }
        }
        if (pm.getPosTan(startDist + drawLen, wavePos, waveTan)) {
            float nx = -waveTan[1];
            float ny = waveTan[0];
            float off = (float) Math.sin(drawLen * freq - wavePhase) * amp;
            wavePath.lineTo(wavePos[0] + nx * off, wavePos[1] + ny * off);
        }
        canvas.drawPath(wavePath, strokePaint);
    }

    /**
     * MD3 Expressive 分段式未充满浅灰底轨（圆环模式）：
     * 在波浪进度前端留出 10° 安全断口后绘制剩余未充满平滑浅灰弧段，闭合 360° 圆环时首尾均留断口。
     */
    private void drawUnfilledRingTrack(Canvas canvas, RectF arcRect, float startAngle, float totalSweep, float filledSweep) {
        float tipGapDeg = (filledSweep > 0.5f) ? 10f : 0f;
        float endGapDeg = (totalSweep >= 359f && filledSweep > 0.5f) ? 10f : 0f;
        float unfilledStart = startAngle + filledSweep + tipGapDeg;
        float unfilledSweep = totalSweep - filledSweep - tipGapDeg - endGapDeg;
        if (unfilledSweep > 4f) {
            strokePaint.setColor(adjustAlpha(tintColor, 0.25f));
            canvas.drawArc(arcRect, unfilledStart, unfilledSweep, false, strokePaint);
        }
    }

    /**
     * MD3 Expressive 分段式未充满浅灰底轨（胶囊模式）：
     * 在波浪末端留出 1.4x 线宽安全断口后，沿 ccwPath 剩余路径绘制平滑浅灰底轨，
     * 兼容单段与双卡双段轮廓，并自动处理闭合底边时的首尾防撞断口。
     */
    private void drawUnfilledSmoothTrack(Canvas canvas, float seg1Len, float seg2Len,
                                         float filledLen, float strokeW, boolean closedLoop) {
        float totalLen = seg1Len + seg2Len;
        float startGap = (filledLen > 0.5f) ? (strokeW * 1.4f) : 0f;
        float endGap = (closedLoop && filledLen > 0.5f) ? (strokeW * 1.4f) : 0f;
        float unfilledStart = filledLen + startGap;
        float unfilledEnd = totalLen - endGap;
        if (unfilledEnd - unfilledStart <= strokeW * 0.5f) return;

        strokePaint.setColor(adjustAlpha(tintColor, 0.25f));
        pathMeasure.setPath(ccwPath, false);
        if (unfilledStart < seg1Len) {
            float s1 = Math.max(0f, unfilledStart);
            float e1 = Math.min(seg1Len, unfilledEnd);
            if (e1 - s1 > 1f) {
                progressPath.reset();
                if (pathMeasure.getSegment(s1, e1, progressPath, true)) {
                    canvas.drawPath(progressPath, strokePaint);
                }
            }
        }
        if (seg2Len > 0f && unfilledEnd > seg1Len && pathMeasure.nextContour()) {
            float s2 = Math.max(0f, unfilledStart - seg1Len);
            float e2 = Math.min(seg2Len, unfilledEnd - seg1Len);
            if (e2 - s2 > 1f) {
                progressPath.reset();
                if (pathMeasure.getSegment(s2, e2, progressPath, true)) {
                    canvas.drawPath(progressPath, strokePaint);
                }
            }
        }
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
        captureStatusBarClockFontIfNeeded();
        if (isInPreview()) {
            syncWaveAnimator();
            syncRingFlowAnimator();
            return;
        }
        disableParentClipping(8);
        syncOffsetXLayout();
        setTranslationY(dp2px(offsetYdp));
        burnInStepOffset = (burnInStepOffset + 1) % BURN_IN_ORBIT.length;
        if (isCharging && chargeAnimFraction < 1f && chargeAnimator == null) {
            startChargeAnimationOnce();
        }
        syncWaveAnimator();
        syncRingFlowAnimator();
        if (burnInTicker == null) {
            burnInTicker = new BurnInTicker(this);
        }
        removeCallbacks(burnInTicker);
        postDelayed(burnInTicker, 60_000L);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (burnInTicker != null) {
            removeCallbacks(burnInTicker);
        }
        if (chargeAnimator != null) {
            chargeAnimator.cancel();
            chargeAnimator = null;
        }
        stopWaveAnimator();
        stopRingFlowAnimator();
        super.onDetachedFromWindow();
    }

    private boolean isCustomColorMode() {
        return GestureConfig.COLOR_MODE_CUSTOM.equals(colorMode);
    }

    private boolean isPixelMonetMode() {
        return GestureConfig.COLOR_MODE_PIXEL_MONET.equals(colorMode);
    }

    private boolean isAccentDisabled() {
        return GestureConfig.COLOR_MODE_OFF.equals(colorMode);
    }

    private int ensureReadableMonetColor(int color, boolean lightBg) {
        int a = Color.alpha(color);
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        int y = (299 * r + 587 * g + 114 * b) / 1000;
        if (lightBg && y > 112) {
            float[] hsv = new float[3];
            Color.colorToHSV(color, hsv);
            for (int i = 0; i < 6 && y > 112; i++) {
                hsv[2] = Math.max(0.18f, hsv[2] * 0.82f);
                hsv[1] = Math.min(1f, hsv[1] * 1.08f);
                int c = Color.HSVToColor(a, hsv);
                y = (299 * Color.red(c) + 587 * Color.green(c) + 114 * Color.blue(c)) / 1000;
                color = c;
            }
        } else if (!lightBg && y < 156) {
            float[] hsv = new float[3];
            Color.colorToHSV(color, hsv);
            for (int i = 0; i < 6 && y < 156; i++) {
                hsv[2] = Math.min(1f, hsv[2] + (1f - hsv[2]) * 0.35f);
                hsv[1] = Math.max(0.25f, hsv[1] * 0.92f);
                int c = Color.HSVToColor(a, hsv);
                y = (299 * Color.red(c) + 587 * Color.green(c) + 114 * Color.blue(c)) / 1000;
                color = c;
            }
        }
        return color;
    }

    private int resolveChargeBarColor() {
        if (isAccentDisabled()) return tintColor;
        if (isCustomColorMode()) return customChargeColor;
        if (isPixelMonetMode()) return Color.parseColor("#18CC47");
        boolean lightBg = isDarkColor(tintColor);
        // 纯莫奈方案 C：普通充电使用主种子色 system_accent1
        String[] names = lightBg
                ? new String[]{"system_accent1_600", "system_accent1_500", "system_accent1_700"}
                : new String[]{"system_accent1_200", "system_accent1_300", "system_accent1_100"};
        int col = lookupSystemColor(names);
        if (col != 0) return ensureReadableMonetColor(col, lightBg);
        Context ctx = getContext();
        TypedValue tv = new TypedValue();
        if (ctx.getTheme().resolveAttribute(android.R.attr.colorAccent, tv, true)) {
            return ensureReadableMonetColor(tv.data, lightBg);
        }
        return ensureReadableMonetColor(Color.parseColor("#60A5FA"), lightBg);
    }

    private int resolveFastChargeBarColor() {
        if (isAccentDisabled()) return tintColor;
        if (isCustomColorMode()) return customFastChargeColor;
        boolean lightBg = isDarkColor(tintColor);
        // Pixel 原生融合：快充取 system_accent1；纯莫奈方案 C：快充跨色相切至 system_accent3
        String[] names = isPixelMonetMode()
                ? (lightBg
                        ? new String[]{"system_accent1_600", "system_accent1_700", "system_accent1_500"}
                        : new String[]{"system_accent1_200", "system_accent1_300", "system_accent1_100"})
                : (lightBg
                        ? new String[]{"system_accent3_600", "system_accent3_500", "system_accent3_700", "system_accent1_700"}
                        : new String[]{"system_accent3_200", "system_accent3_300", "system_accent3_400", "system_accent1_300"});
        int col = lookupSystemColor(names);
        if (col != 0) return ensureReadableMonetColor(col, lightBg);
        int base = resolveChargeBarColor();
        float[] hsv = new float[3];
        Color.colorToHSV(base, hsv);
        hsv[1] = Math.min(1f, hsv[1] * 1.18f);
        hsv[2] = Math.max(0.28f, hsv[2] * 0.72f);
        return ensureReadableMonetColor(Color.HSVToColor(hsv), lightBg);
    }

    private int resolveVpnAccentColor() {
        if (isAccentDisabled()) return tintColor;
        if (isCustomColorMode()) return customVpnColor;
        boolean lightBg = isDarkColor(tintColor);
        // Pixel 原生融合：VPN 取 system_accent3（回退 accent2）；纯莫奈方案 C：VPN 取低饱和次种子色 system_accent2
        String[] resNames = isPixelMonetMode()
                ? (lightBg
                        ? new String[]{"system_accent3_600", "system_accent3_500", "system_accent3_700", "system_accent2_600"}
                        : new String[]{"system_accent3_200", "system_accent3_300", "system_accent3_400", "system_accent2_200"})
                : (lightBg
                        ? new String[]{"system_accent2_600", "system_accent2_500", "system_accent2_700", "system_accent1_600"}
                        : new String[]{"system_accent2_200", "system_accent2_300", "system_accent2_400", "system_accent1_200"});
        int col = lookupSystemColor(resNames);
        if (col != 0) return ensureReadableMonetColor(col, lightBg);

        int base = resolveChargeBarColor();
        float[] hsv = new float[3];
        Color.colorToHSV(base, hsv);
        hsv[1] = Math.min(1f, hsv[1] * 1.15f);
        hsv[2] = Math.max(0.40f, hsv[2] * (lightBg ? 0.78f : 0.88f));
        return ensureReadableMonetColor(Color.HSVToColor(hsv), lightBg);
    }

    private int resolveLowBattColor() {
        if (isAccentDisabled()) return tintColor;
        if (isCustomColorMode()) return customLowBattColor;
        if (isPixelMonetMode()) return Color.parseColor("#FF0E01");
        boolean isDarkIcons = isDarkColor(tintColor);
        String[] resNames = isDarkIcons
                ? new String[]{"system_error_600", "system_error_500"}
                : new String[]{"system_error_300", "system_error_200"};
        int col = lookupSystemColor(resNames);
        if (col != 0) return col;
        return isDarkIcons ? Color.parseColor("#BA1A1A") : Color.parseColor("#FF897D");
    }

    private int resolvePowerSaveColor() {
        if (isAccentDisabled()) return tintColor;
        if (isCustomColorMode()) return customPowerSaveColor;
        if (isPixelMonetMode()) return Color.parseColor("#FFC917");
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

    /**
     * 修复填充深色时内部图标/数字不反色：启用背景填充且不透明度 >= 15% 时，
     * 按填充色与底色合成后的真实亮度计算前景反色，而不是单纯跟随系统状态栏 tintColor。
     */
    private int resolveInnerForegroundColor() {
        if (capsuleFillEnabled && capsuleFillAlpha >= 15) {
            int bgBase = isDarkColor(tintColor) ? Color.WHITE : Color.BLACK;
            float a = Math.max(0f, Math.min(1f, capsuleFillAlpha / 100f));
            int r = Math.round(Color.red(capsuleFillColor) * a + Color.red(bgBase) * (1f - a));
            int g = Math.round(Color.green(capsuleFillColor) * a + Color.green(bgBase) * (1f - a));
            int b = Math.round(Color.blue(capsuleFillColor) * a + Color.blue(bgBase) * (1f - a));
            int composited = Color.rgb(r, g, b);
            return isDarkColor(composited) ? Color.WHITE : Color.parseColor("#1C1B1F");
        }
        return tintColor;
    }

    private float[] getBurnInShiftPx() {
        if (isInPreview() || !antiBurnIn) return new float[]{0f, 0f, 0f, 0f};
        int step = (int) (((System.currentTimeMillis() / 60_000L) + burnInStepOffset) % BURN_IN_ORBIT.length);
        float[] raw = BURN_IN_ORBIT[step];
        float d = getResources().getDisplayMetrics().density;
        float unit = Math.max(1f, d * 0.85f);
        return new float[]{raw[0] * unit, raw[1] * unit, raw[2] * unit, raw[3] * unit};
    }

    private boolean isNetSlotHiddenByWifiToggle() {
        return !showWifiIcon && (wifiConnected || !cellularDataActive);
    }

    private boolean isSlotActive(String itemId) {
        if (GestureConfig.SLOT_NET.equals(itemId)) return !isNetSlotHiddenByWifiToggle();
        if (GestureConfig.SLOT_BLUETOOTH.equals(itemId)) return btOn;
        if (GestureConfig.SLOT_NFC.equals(itemId)) return nfcOn;
        if (GestureConfig.SLOT_WATTAGE.equals(itemId)) return powerWatts >= 0f || isCharging;
        if (GestureConfig.SLOT_RINGER.equals(itemId)) return ringerMode != android.media.AudioManager.RINGER_MODE_NORMAL;
        if (GestureConfig.SLOT_ALARM.equals(itemId)) return alarmOn;
        if (GestureConfig.SLOT_LOCATION.equals(itemId)) return locationOn;
        if (GestureConfig.SLOT_DND.equals(itemId)) return dndOn;
        if (GestureConfig.SLOT_HOTSPOT.equals(itemId)) return hotspotOn;
        if (GestureConfig.SLOT_AIRPLANE.equals(itemId)) return airplaneOn;
        return true;
    }

    private java.util.List<String> resolveVisibleCapsuleItems() {
        java.util.List<String> configured = GestureConfig.parseCapsuleItems(capsuleItems, capsuleMaxItems);
        boolean hideNet = isNetSlotHiddenByWifiToggle();
        if (configured.size() <= 2 && !hideNet) {
            return configured;
        }
        java.util.List<String> visible = new java.util.ArrayList<>(configured.size());
        for (String id : configured) {
            if (isSlotActive(id)) {
                visible.add(id);
            }
        }
        int minVisible = hideNet ? 1 : 2;
        if (visible.size() < minVisible) {
            for (String id : configured) {
                if (hideNet && GestureConfig.SLOT_NET.equals(id)) continue;
                if (!visible.contains(id)) {
                    visible.add(id);
                    if (visible.size() >= minVisible) break;
                }
            }
        }
        if (visible.isEmpty() && !configured.isEmpty()) {
            visible.add(configured.get(0));
        }
        java.util.List<String> ordered = new java.util.ArrayList<>(visible.size());
        for (String id : configured) {
            if (visible.contains(id)) {
                ordered.add(id);
            }
        }
        return ordered;
    }

    private float computeEffectiveCapsuleWidthDp() {
        int maxScalePct = Math.max(contentScalePercent, iconScalePercent);
        float cFactor = 1f + Math.max(0f, (maxScalePct - 100) / 100f) * 0.55f;
        if (!adaptiveWidth) return baseCapsuleWidthDp * cFactor;
        java.util.List<String> items = resolveVisibleCapsuleItems();
        int count = items.size();
        if (count == 0) return baseCapsuleWidthDp * cFactor;

        float density = Math.max(1f, getResources().getDisplayMetrics().density);
        float refH = dp2px(baseHeightDp);
        float textScale = contentScalePercent / 100f;
        float iScale = iconScalePercent / 100f;
        float contentH = refH * textScale;
        float iconSize = refH * (count <= 2 ? 0.48f : 0.44f) * iScale;

        float sumItemPx = 0f;
        for (int i = 0; i < count; i++) {
            sumItemPx += measureSlotItemWidth(items.get(i), contentH, iconSize);
        }

        float baseGapPx = Math.max(refH * 0.08f, refH * 0.14f + dp2px(innerGapDp) * 0.25f);
        float sumGapPx = 0f;
        for (int i = 0; i < count - 1; i++) {
            boolean bothText = isTextLikeSlot(items.get(i)) && isTextLikeSlot(items.get(i + 1));
            float g = baseGapPx + (capsuleSeparatorDot ? refH * 0.24f : (bothText ? refH * 0.12f : 0f));
            sumGapPx += g;
        }

        float strokeW = refH * 0.085f;
        float endCapPadPx = strokeW * 2.8f + refH * 0.62f;
        float measuredDp = (sumItemPx + sumGapPx + endCapPadPx) / density;

        float minFloorDp = (count == 1) ? 34f : (capsuleSeparatorDot ? (baseCapsuleWidthDp * cFactor) : (43f * cFactor));
        return Math.max(minFloorDp, measuredDp);
    }

    private int computeDesiredWidthPx(int availableHeightPx) {
        float scale = scalePercent / 100f;
        boolean isRing = GestureConfig.STYLE_RING.equals(style);
        boolean isRoundRing = isRing && GestureConfig.RING_SHAPE_ROUND.equals(ringShapeMode);
        float ringBaseW = isRoundRing ? 27f : baseRingWidthDp;
        float baseW = isRing ? (ringBaseW + computeRingOuterInfoWidthDp()) : computeEffectiveCapsuleWidthDp();
        float baseH = isRing ? (isRoundRing ? 27f : baseRingHeightDp) : baseHeightDp;
        int desiredW = Math.max(1, Math.round(dp2px(baseW * scale)));
        int desiredH = Math.max(1, Math.round(dp2px(baseH * scale)));
        if (availableHeightPx > 0 && desiredH > availableHeightPx) {
            return Math.max(1, Math.round(availableHeightPx * (baseW / baseH)));
        }
        return desiredW;
    }

    private void requestHierarchyRelayout() {
        forceLayout();
        requestLayout();
        if (isInPreview()) return;
        try {
            ViewParent p = getParent();
            int depth = 0;
            while (p instanceof android.view.View && depth < 4) {
                android.view.View pv = (android.view.View) p;
                pv.forceLayout();
                pv.requestLayout();
                p = pv.getParent();
                depth++;
            }
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float scale = scalePercent / 100f;
        boolean isRing = GestureConfig.STYLE_RING.equals(style);
        boolean isRoundRing = isRing && GestureConfig.RING_SHAPE_ROUND.equals(ringShapeMode);
        float ringBaseW = isRoundRing ? 27f : baseRingWidthDp;
        float baseW = isRing ? (ringBaseW + computeRingOuterInfoWidthDp()) : computeEffectiveCapsuleWidthDp();
        float baseH = isRing ? (isRoundRing ? 27f : baseRingHeightDp) : baseHeightDp;
        int desiredW = Math.max(1, Math.round(dp2px(baseW * scale)));
        int desiredH = Math.max(1, Math.round(dp2px(baseH * scale)));

        int hMode = MeasureSpec.getMode(heightMeasureSpec);
        int hLimit = MeasureSpec.getSize(heightMeasureSpec);
        int measuredW = desiredW;
        int measuredH = desiredH;
        float visualScale = 1f;
        if ((hMode == MeasureSpec.AT_MOST || hMode == MeasureSpec.EXACTLY) && hLimit > 0 && desiredH > hLimit) {
            // 父容器（如 MIUI 14 状态栏行）锁死行高时，保持胶囊严格等比测量，超出部分用等比 scaleX/scaleY 视觉放大，避免压扁拉长
            measuredH = hLimit;
            measuredW = Math.max(1, Math.round(measuredH * (baseW / baseH)));
            visualScale = Math.min(1.6f, (float) desiredH / Math.max(1, measuredH));
        }
        this.lastDesiredWidthPx = measuredW;
        this.desiredWidthDirty = false;
        this.baseVisualScale = visualScale;
        float effectiveScale = isInPreview() ? (visualScale * previewZoomScale) : visualScale;
        if (Math.abs(getScaleX() - effectiveScale) > 0.005f || Math.abs(getScaleY() - effectiveScale) > 0.005f) {
            setScaleX(effectiveScale);
            setScaleY(effectiveScale);
        }
        if (!isInPreview() && effectiveScale > 1.005f) {
            disableParentClipping(8);
        }
        if (isInPreview()) {
            int minPreviewPx = Math.max(1, Math.round(dp2px(24f)));
            int finalW = Math.max(minPreviewPx, measuredW + Math.max(0, layoutRightPadPx));
            int finalH = Math.max(minPreviewPx, measuredH);
            setPivotX(finalW / 2f);
            setPivotY(finalH / 2f);
            setMeasuredDimension(finalW, finalH);
        } else {
            setPivotX(measuredW / 2f);
            setPivotY(measuredH / 2f);
            setMeasuredDimension(measuredW + Math.max(0, layoutRightPadPx), measuredH);
        }
    }

    public void disableParentClipping(int levels) {
        if (isInPreview()) return;
        try {
            ViewParent p = getParent();
            int depth = 0;
            while (p instanceof android.view.ViewGroup && depth < levels) {
                android.view.ViewGroup vg = (android.view.ViewGroup) p;
                if (vg.getClipChildren()) vg.setClipChildren(false);
                if (vg.getClipToPadding()) vg.setClipToPadding(false);
                if (vg.getBackground() == null && vg.getClipToOutline()) vg.setClipToOutline(false);
                p = vg.getParent();
                depth++;
            }
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (suppressDrawForGlide) return;
        super.onDraw(canvas);
        float w = Math.max(1f, getWidth() - Math.max(0, layoutRightPadPx));
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;

        if (!isInPreview() && !sAliveLogged) {
            sAliveLogged = true;
            HookBridge.log("CapsuleBar ALIVE v117 (v9.0 · API 101) style=" + style + " w=" + (int) w + " h=" + (int) h);
        }

        if (!isInPreview() && desiredWidthDirty) {
            this.lastDesiredWidthPx = computeDesiredWidthPx(Math.round(h));
            this.desiredWidthDirty = false;
        }
        boolean rightAlignedDraw = !isInPreview()
                && lastDesiredWidthPx > 0
                && w > lastDesiredWidthPx + 2f;
        float drawW = rightAlignedDraw ? lastDesiredWidthPx : w;
        if (rightAlignedDraw) {
            canvas.save();
            canvas.translate(w - drawW, 0f);
        }
        try {
            if (GestureConfig.STYLE_RING.equals(style)) {
                drawRingStyle(canvas, drawW, h);
            } else {
                drawCapsuleStyle(canvas, drawW, h);
            }
        } catch (Throwable t) {
            if (!isInPreview()) HookBridge.log("CapsuleBar onDraw err: " + t);
        } finally {
            if (rightAlignedDraw) {
                canvas.restore();
            }
        }
    }

    private int resolveActiveBatteryBarColor() {
        boolean isLowBattRed = (lowBattThreshold > 0 && batteryLevel <= lowBattThreshold);
        return isCharging
                ? (powerWatts > 10f ? resolveFastChargeBarColor() : resolveChargeBarColor())
                : (isLowBattRed
                        ? resolveLowBattColor()
                        : (isPowerSaveMode ? resolvePowerSaveColor() : tintColor));
    }

    /**
     * 圆环样式：顶部连通的粗圆环电量进度 + 居中放大图标/文字（受「内部图标与文字缩放」与「文字粗细」控制）
     * + 底部宽开口弧形信号点阵（单卡单弧 / 双卡内外双弧，4G/5G/VPN 与数据卡逻辑同胶囊一致）。
     */
    private boolean hasRingOuterInfo() {
        return ringOuterInfo != null
                && !ringOuterInfo.isEmpty()
                && !GestureConfig.RING_OUTER_INFO_NONE.equals(ringOuterInfo);
    }

    private float computeRingOuterInfoWidthDp() {
        if (!hasRingOuterInfo()) return 0f;
        float cScale = Math.max(0.82f, Math.min(1.22f, contentScalePercent / 100f));
        float base = GestureConfig.RING_OUTER_INFO_TEMP.equals(ringOuterInfo) ? 18.5f : 23.5f;
        return base * cScale;
    }

    private void drawRingStyle(Canvas canvas, float w, float h) {
        strokePaint.setStyle(Paint.Style.STROKE);
        fillPaint.setStyle(Paint.Style.FILL);
        boolean hasOuter = hasRingOuterInfo();
        boolean isRound = GestureConfig.RING_SHAPE_ROUND.equals(ringShapeMode);
        float ringRegionW = w;
        float ringLeft = 0f;
        if (hasOuter) {
            float ringAspect = isRound ? 1f : (baseRingWidthDp / baseRingHeightDp);
            ringRegionW = Math.min(w * 0.60f, Math.max(h * 0.92f, h * ringAspect));
            float outerW = Math.max(0f, w - ringRegionW);
            boolean outerOnRight = GestureConfig.RING_OUTER_SIDE_RIGHT.equals(ringOuterSide);
            ringLeft = outerOnRight ? 0f : outerW;
            float outerLeft = outerOnRight ? ringRegionW : 0f;
            if (outerW > 2f) {
                drawRingOuterInfo(canvas, outerLeft, outerW, h, outerOnRight);
            }
        }
        float minDim = Math.min(ringRegionW, h);
        float strokeW = Math.max(2.4f, minDim * 0.112f);
        float[] bi = isInPreview() ? new float[]{0f, 0f, 0f, 0f} : getBurnInShiftPx();
        float cx = ringLeft + ringRegionW / 2f + bi[0] * 0.55f;
        float cy = h / 2f + bi[1] * 0.45f;
        float radius = Math.max(4f, (minDim - strokeW * 1.12f) / 2f - Math.abs(bi[2]) * 0.35f);

        RectF arcRect = new RectF(cx - radius, cy - radius, cx + radius, cy + radius);
        if (capsuleFillEnabled) {
            drawInteriorFill(canvas, arcRect, radius, true);
        }

        boolean hasSim1Pre = (sim1Level >= 0);
        boolean hasSim2Pre = (sim2Level >= 0);
        boolean hasAnySimPre = hasSim1Pre || hasSim2Pre;
        boolean ringNoSimBatt = (!hasAnySimPre && noSimBottomBattery);
        boolean ringShowBottom = showSignalDots || ringNoSimBatt;

        // 底部无信号点且不显示无卡电量时自动闭合为 360° 完整圆环
        float startAngle = ringShowBottom ? 148f : -90f;
        float totalSweep = ringShowBottom ? 244f : 360f;

        strokePaint.setStrokeWidth(strokeW);
        strokePaint.setColor(adjustAlpha(tintColor, 0.25f));
        canvas.drawArc(arcRect, startAngle, totalSweep, false, strokePaint);

        float clampedPct = Math.max(0f, Math.min(1f, batteryLevel / 100f));
        float sweep = totalSweep * clampedPct * (isCharging ? chargeAnimFraction : 1f);
        int activeBarColor = resolveActiveBatteryBarColor();
        if (sweep > 0f) {
            strokePaint.setColor(activeBarColor);
            canvas.drawArc(arcRect, startAngle, sweep, false, strokePaint);
            if (isCharging && sweep > 8f) {
                drawRingChargeFlowGlow(canvas, arcRect, startAngle, sweep, strokeW, activeBarColor);
            }
        }

        int innerFg = resolveInnerForegroundColor();
        int vpnAccentColor = (vpnOnWifi || vpnCellularSlot >= 0) ? resolveVpnAccentColor() : innerFg;

        boolean hasSim1 = (sim1Level >= 0);
        boolean hasSim2 = (sim2Level >= 0);
        boolean dualSim = hasSim1 && hasSim2;
        boolean showDualRows = showSignalDots && dualSim && !singleDataSim;

        float textScale = contentScalePercent / 100f;
        float iScale = iconScalePercent / 100f;
        // 中央显示项：文字与图标独立缩放，确保电量数字/Wi-Fi 图标在圆环内饱满清晰
        float slotH = radius * (showDualRows ? 1.85f : 2.18f) * textScale;
        float iconSize = radius * (showDualRows ? 0.78f : 0.92f) * iScale;
        float iconCy = showDualRows ? (cy - radius * 0.17f) : (cy - radius * 0.02f);
        String centerId = (ringCenterItem != null && !ringCenterItem.isEmpty())
                ? ringCenterItem : GestureConfig.SLOT_NET;
        if (!GestureConfig.SLOT_NONE.equals(centerId)) {
            drawSlotItem(canvas, centerId, cx, iconCy, slotH, iconSize, strokeW, innerFg, vpnAccentColor);
        }

        // 底部宽开口：无卡且开启无卡底部电量时显示百分比；否则按开关显示弧形信号点阵
        if (ringNoSimBatt) {
            drawBottomBatteryPercent(canvas, cx, cy + radius * 0.92f, minDim * 0.25f, tintColor);
        } else if (!showSignalDots) {
            // 信号点已关闭，底部闭合
        } else if (showDualRows) {
            boolean distinguishDataSim = !wifiConnected && cellularDataActive && (dataSlot == 0 || dataSlot == 1);
            float baseDotR = Math.max(1.2f, minDim * 0.040f);
            float innerDotR = baseDotR * 0.92f;
            float outerDotR = baseDotR;
            int sim1Cnt = sim1Is5G ? 5 : 4;
            int sim2Cnt = sim2Is5G ? 5 : 4;
            float innerSpanDeg = (sim1Cnt == 5) ? 78f : 68f;
            float outerSpanDeg = (sim2Cnt == 5) ? 74f : 66f;
            if (distinguishDataSim) {
                float activeR = baseDotR * 1.06f;
                float idleR = Math.max(1.05f, baseDotR * 0.84f);
                if (dataSlot == 0) {
                    innerDotR = activeR * 0.94f;
                    outerDotR = idleR;
                    outerSpanDeg = (sim2Cnt == 5) ? 66f : 58f;
                } else {
                    innerDotR = idleR * 0.94f;
                    innerSpanDeg = (sim1Cnt == 5) ? 70f : 60f;
                    outerDotR = activeR;
                }
            }
            float radialGap = Math.max(baseDotR * 3.35f, (innerDotR + outerDotR) * 1.75f);
            float innerArcR = Math.max(radius * 0.56f, radius - radialGap);
            drawCurvedRingDots(canvas, cx, cy, innerArcR, innerSpanDeg, sim1Level, sim1MaxLevel, sim1Cnt,
                    vpnCellularSlot == 0 && !vpnOnWifi, vpnAccentColor, innerDotR);
            drawCurvedRingDots(canvas, cx, cy, radius, outerSpanDeg, sim2Level, sim2MaxLevel, sim2Cnt,
                    vpnCellularSlot == 1 && !vpnOnWifi, vpnAccentColor, outerDotR);
        } else {
            int singleSlot = resolveSingleSignalSlot(hasSim1, hasSim2);
            int lvl = (singleSlot == 0) ? sim1Level : ((singleSlot == 1) ? sim2Level : 0);
            int maxLvl = (singleSlot == 0) ? sim1MaxLevel : ((singleSlot == 1) ? sim2MaxLevel : 4);
            int cnt = (singleSlot == 0) ? (sim1Is5G ? 5 : 4) : ((singleSlot == 1) ? (sim2Is5G ? 5 : 4) : 4);
            boolean vpn = (singleSlot == 0 && vpnCellularSlot == 0 && !vpnOnWifi)
                    || (singleSlot == 1 && vpnCellularSlot == 1 && !vpnOnWifi);
            float dotR = Math.max(1.25f, minDim * (cnt == 5 ? 0.044f : 0.052f));
            float spanDeg = (cnt == 5) ? 76f : 68f;
            drawCurvedRingDots(canvas, cx, cy, radius, spanDeg, lvl, maxLvl, cnt, vpn, vpnAccentColor, dotR);
        }
        if (isCharging && ringChargeLightning) {
            float boltSize = Math.max(dp2px(7.4f), strokeW * 2.85f);
            float bx = cx;
            float by = cy - radius;
            if (GestureConfig.RING_BOLT_LEFT.equals(ringBoltPos)) {
                bx = cx - radius;
                by = cy;
            } else if (GestureConfig.RING_BOLT_RIGHT.equals(ringBoltPos)) {
                bx = cx + radius;
                by = cy;
            }
            drawRingChargingBolt(canvas, bx, by, boltSize, activeBarColor);
        }
        if (christmasSnowBadge) {
            drawChristmasSantaHat(canvas, cx + radius * 0.62f, cy - radius * 0.66f, Math.max(dp2px(6.2f), minDim * 0.34f));
        }
    }

    private void drawRingChargeFlowGlow(Canvas canvas, RectF arcRect, float startAngle, float sweep,
                                        float strokeW, int baseBarColor) {
        float t = ringFlowPhase;
        float envelope = (float) Math.sin(Math.PI * t);
        if (envelope <= 0.03f) return;

        // 在浅色莫奈色上也保持高辨识度：先叠加柔和暗底衬托，再扫过纯白高光核心
        float maxTrail = Math.min(sweep * 0.58f, 92f);
        float headAngle = startAngle + sweep * t;
        int darkContrast = isDarkColor(baseBarColor) ? Color.WHITE : Color.parseColor("#1A1C24");
        float troughStart = Math.max(startAngle, headAngle - maxTrail * 1.15f);
        float troughSweep = Math.min(startAngle + sweep, headAngle - maxTrail * 0.18f) - troughStart;
        if (troughSweep > 1f) {
            strokePaint.setStrokeWidth(strokeW * 1.02f);
            strokePaint.setColor(adjustAlpha(darkContrast, 0.18f * envelope));
            canvas.drawArc(arcRect, troughStart, troughSweep, false, strokePaint);
        }

        int brightCol = Color.WHITE;
        float[] segFracs = new float[]{1.0f, 0.65f, 0.36f, 0.15f};
        float[] segAlphas = new float[]{0.28f, 0.52f, 0.78f, 0.98f};
        float[] segWidths = new float[]{strokeW * 1.16f, strokeW * 1.02f, strokeW * 0.88f, strokeW * 0.72f};
        for (int i = 0; i < 4; i++) {
            float segLen = Math.max(3f, maxTrail * segFracs[i]);
            float segStart = Math.max(startAngle, headAngle - segLen);
            float segSweep = Math.min(startAngle + sweep, headAngle) - segStart;
            if (segSweep <= 0.5f) continue;
            strokePaint.setStrokeWidth(segWidths[i]);
            strokePaint.setColor(adjustAlpha(brightCol, segAlphas[i] * envelope));
            canvas.drawArc(arcRect, segStart, segSweep, false, strokePaint);
        }
        strokePaint.setStrokeWidth(strokeW);
    }

    private static int blendTowardWhite(int color, float ratio) {
        float r = Math.max(0f, Math.min(1f, ratio));
        int red = Math.round(Color.red(color) + (255 - Color.red(color)) * r);
        int green = Math.round(Color.green(color) + (255 - Color.green(color)) * r);
        int blue = Math.round(Color.blue(color) + (255 - Color.blue(color)) * r);
        return Color.argb(255, red, green, blue);
    }

    private void drawRingChargingBolt(Canvas canvas, float cx, float cy, float size, int chargeColor) {
        float hw = size * 0.36f;
        float hh = size * 0.54f;
        boltPath.reset();
        boltPath.moveTo(cx + hw * 0.18f, cy - hh);
        boltPath.lineTo(cx - hw, cy + hh * 0.08f);
        boltPath.lineTo(cx - hw * 0.04f, cy + hh * 0.08f);
        boltPath.lineTo(cx - hw * 0.22f, cy + hh);
        boltPath.lineTo(cx + hw, cy - hh * 0.10f);
        boltPath.lineTo(cx + hw * 0.04f, cy - hh * 0.10f);
        boltPath.close();

        // 圆角纯色闪电 + 反色实心边框（深底配黑色反色边，浅底配白色反色边）
        boolean darkIcons = isDarkColor(tintColor);
        int borderColor = darkIcons ? Color.WHITE : Color.parseColor("#121316");
        float cornerR = Math.max(1.2f, size * 0.15f);
        CornerPathEffect roundEffect = new CornerPathEffect(cornerR);

        float prevSw = strokePaint.getStrokeWidth();
        Paint.Join prevJoin = strokePaint.getStrokeJoin();
        Paint.Cap prevCap = strokePaint.getStrokeCap();
        Paint.Style prevStyle = strokePaint.getStyle();
        PathEffect prevStrokeEffect = strokePaint.getPathEffect();
        PathEffect prevFillEffect = fillPaint.getPathEffect();
        Paint.Style prevFillStyle = fillPaint.getStyle();
        float prevFillSw = fillPaint.getStrokeWidth();
        Paint.Join prevFillJoin = fillPaint.getStrokeJoin();

        // 1. 反色圆角外边框
        strokePaint.setStyle(Paint.Style.FILL_AND_STROKE);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeWidth(Math.max(2.0f, size * 0.26f));
        strokePaint.setPathEffect(roundEffect);
        strokePaint.setColor(borderColor);
        canvas.drawPath(boltPath, strokePaint);

        // 2. 圆角纯色闪电本体
        fillPaint.setStyle(Paint.Style.FILL_AND_STROKE);
        fillPaint.setStrokeJoin(Paint.Join.ROUND);
        fillPaint.setStrokeWidth(Math.max(0.6f, size * 0.07f));
        fillPaint.setPathEffect(roundEffect);
        fillPaint.setColor(Color.argb(255, Color.red(chargeColor), Color.green(chargeColor), Color.blue(chargeColor)));
        canvas.drawPath(boltPath, fillPaint);

        // 恢复画笔状态
        strokePaint.setPathEffect(prevStrokeEffect);
        strokePaint.setStyle(prevStyle);
        strokePaint.setStrokeWidth(prevSw);
        strokePaint.setStrokeJoin(prevJoin);
        strokePaint.setStrokeCap(prevCap);
        fillPaint.setPathEffect(prevFillEffect);
        fillPaint.setStyle(prevFillStyle);
        fillPaint.setStrokeWidth(prevFillSw);
        fillPaint.setStrokeJoin(prevFillJoin);
    }

    private void drawRingOuterInfo(Canvas canvas, float left, float width, float h, boolean onRight) {
        float pad = Math.max(dp2px(1.5f), width * 0.08f);
        float boxLeft = onRight ? (left + pad) : left;
        float boxW = Math.max(1f, width - pad);
        float cx = boxLeft + boxW * 0.5f;

        float wVal = Math.max(0f, powerWatts);
        String powerStr = (wVal >= 10f)
                ? (Math.round(wVal) + "W")
                : String.format(java.util.Locale.US, "%.1fW", wVal);
        String tempStr = (batteryTempC > 0f) ? (Math.round(batteryTempC) + "°") : "--°";
        String battStr = Math.max(0, Math.min(100, batteryLevel)) + "%";

        int powerCol = isCharging
                ? (powerWatts > 10f ? resolveFastChargeBarColor() : resolveChargeBarColor())
                : tintColor;
        int secondaryCol = adjustAlpha(tintColor, 0.84f);

        boolean dualLine = GestureConfig.RING_OUTER_INFO_POWER_TEMP.equals(ringOuterInfo)
                || GestureConfig.RING_OUTER_INFO_BATT_POWER.equals(ringOuterInfo);
        float cScale = Math.max(0.80f, Math.min(1.22f, contentScalePercent / 100f));

        Typeface prevTf = textPaint.getTypeface();
        boolean prevFb = textPaint.isFakeBoldText();
        applyCurrentTextTypeface();
        textPaint.setFakeBoldText(false);
        textPaint.setTextAlign(Paint.Align.LEFT);

        if (dualLine) {
            String topText = GestureConfig.RING_OUTER_INFO_BATT_POWER.equals(ringOuterInfo) ? battStr : powerStr;
            String botText = GestureConfig.RING_OUTER_INFO_BATT_POWER.equals(ringOuterInfo) ? powerStr : tempStr;
            int topCol = GestureConfig.RING_OUTER_INFO_BATT_POWER.equals(ringOuterInfo) ? tintColor : powerCol;
            int botCol = GestureConfig.RING_OUTER_INFO_BATT_POWER.equals(ringOuterInfo) ? powerCol : secondaryCol;
            float baseSize = h * 0.365f * cScale;
            drawFittedOuterLine(canvas, topText, cx, h * 0.29f, boxW, baseSize, topCol);
            drawFittedOuterLine(canvas, botText, cx, h * 0.72f, boxW, baseSize * 0.96f, botCol);
        } else {
            String text = GestureConfig.RING_OUTER_INFO_TEMP.equals(ringOuterInfo) ? tempStr : powerStr;
            int col = GestureConfig.RING_OUTER_INFO_TEMP.equals(ringOuterInfo) ? tintColor : powerCol;
            float baseSize = h * 0.45f * cScale;
            drawFittedOuterLine(canvas, text, cx, h * 0.50f, boxW, baseSize, col);
        }

        resetTextWeightStroke();
        textPaint.setTypeface(prevTf);
        textPaint.setFakeBoldText(prevFb);
    }

    private void drawFittedOuterLine(Canvas canvas, String text, float cx, float cy,
                                     float maxW, float baseSize, int color) {
        if (text == null || text.isEmpty()) return;
        textPaint.setColor(color);
        textPaint.setTextSize(baseSize);
        float tw = textPaint.measureText(text);
        float finalSize = baseSize;
        if (tw > maxW && tw > 0f) {
            finalSize = baseSize * Math.max(0.62f, maxW / tw);
            textPaint.setTextSize(finalSize);
            tw = textPaint.measureText(text);
        }
        applyWeightStrokeForSize(finalSize);
        Rect r = new Rect();
        try { textPaint.getTextBounds(text, 0, text.length(), r); }
        catch (Throwable ignored) { r.set(0, 0, 0, 0); }
        float x = (r.width() > 0) ? (cx - (r.left + r.right) * 0.5f) : (cx - tw * 0.5f);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(text, x, baseline, textPaint);
        resetTextWeightStroke();
    }

    private static int computeLitDotCount(int level, int maxLevel, int dotCount) {
        int safeMax = (maxLevel > 0) ? maxLevel : 4;
        int clamped = Math.max(0, Math.min(safeMax, level));
        if (dotCount == safeMax) return clamped;
        return Math.round(clamped * (float) dotCount / (float) safeMax);
    }

    private void drawCurvedRingDots(Canvas canvas, float cx, float cy, float arcRadius, float totalSpanDeg,
                                    int level, int maxLevel, int dotCount, boolean vpnActive, int vpnAccentColor, float dotRadius) {
        int litColor = vpnActive ? vpnAccentColor : tintColor;
        int litCount = computeLitDotCount(level, maxLevel, dotCount);
        // 从左到右沿圆环底部 90° 对称展开（左端 90°+span/2，右端 90°-span/2）
        float startDeg = 90f + totalSpanDeg * 0.5f;
        float stepDeg = (dotCount > 1) ? (-totalSpanDeg / (dotCount - 1)) : 0f;
        for (int i = 0; i < dotCount; i++) {
            double rad = Math.toRadians(startDeg + i * stepDeg);
            float dx = cx + (float) (arcRadius * Math.cos(rad));
            float dy = cy + (float) (arcRadius * Math.sin(rad));
            fillPaint.setColor(i < litCount ? litColor : adjustAlpha(tintColor, 0.25f));
            canvas.drawCircle(dx, dy, dotRadius, fillPaint);
        }
    }

    private int resolveSingleSignalSlot(boolean hasSim1, boolean hasSim2) {
        if (dataSlot == 0 && hasSim1) return 0;
        if (dataSlot == 1 && hasSim2) return 1;
        if (hasSim1) return 0;
        if (hasSim2) return 1;
        return -1;
    }

    private void drawCenteredRingDots(Canvas canvas, float cx, float rowY, float maxSpanW,
                                      int level, int maxLevel, int dotCount, boolean vpnActive, int vpnAccentColor, float dotRadius) {
        float spacing = (dotCount > 1) ? Math.min(dotRadius * 4.2f, maxSpanW / (dotCount - 1)) : 0f;
        float totalSpan = (dotCount - 1) * spacing;
        float startX = cx - totalSpan / 2f;
        int litColor = vpnActive ? vpnAccentColor : tintColor;
        int litCount = computeLitDotCount(level, maxLevel, dotCount);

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
        float[] bi = getBurnInShiftPx();
        float safeMaxShiftX = Math.max(0f, Math.min(pad * 0.75f, 2.5f));
        float safeMaxShiftY = Math.max(0f, Math.min(pad * 0.65f, 2.0f));
        float sx = Math.max(-safeMaxShiftX, Math.min(safeMaxShiftX, bi[0]));
        float sy = Math.max(-safeMaxShiftY, Math.min(safeMaxShiftY, bi[1]));
        float sw = Math.max(-safeMaxShiftX * 0.6f, Math.min(safeMaxShiftX * 0.6f, bi[2]));
        float sh = Math.max(-safeMaxShiftY * 0.5f, Math.min(safeMaxShiftY * 0.5f, bi[3]));
        float dotRadius = Math.max(1.5f, strokeW * 0.70f);
        float safeEdgeX = Math.max(strokeW * 1.15f, dotRadius * 1.35f);
        float safeEdgeY = Math.max(strokeW * 0.92f, dotRadius * 1.32f)
                + ((isCharging && chargingWavyProgress) ? Math.max(dp2px(1.1f), strokeW * 0.55f) : 0f);
        float left = Math.max(safeEdgeX, pad + sx - sw * 0.5f);
        float top = Math.max(safeEdgeY, pad + sy - sh * 0.5f);
        float right = Math.min(w - safeEdgeX, w - pad + sx + sw * 0.5f);
        float bottom = Math.min(h - safeEdgeY, h - pad + sy + sh * 0.5f);
        float radius = (bottom - top) / 2f;
        float cx = (left + right) / 2f;
        float cy = (top + bottom) / 2f;

        if (capsuleFillEnabled) {
            drawInteriorFill(canvas, new RectF(left, top, right, bottom), radius, false);
        }
        float dotSpacing = h * 0.205f;
        float metaTextSize = h * 0.24f;
        float straightLeft = left + radius;
        float straightRight = right - radius;

        boolean hasSim1 = (sim1Level >= 0);
        boolean hasSim2 = (sim2Level >= 0);
        boolean hasAnySim = hasSim1 || hasSim2;
        boolean dualSim = hasSim1 && hasSim2;
        boolean drawNoSimPct = (!hasAnySim && noSimBottomBattery);
        boolean drawBotDots = showSignalDots && !drawNoSimPct;
        boolean showDualRows = showSignalDots && dualSim && !singleDataSim;

        boolean hasTopDots = showDualRows;
        boolean hasBotGap = drawBotDots || drawNoSimPct;

        int topLevel = sim1Level;
        int topMaxLevel = sim1MaxLevel;
        int topDotCount = sim1Is5G ? 5 : 4;
        boolean topRoam = sim1Roam;
        boolean topVpn = showDualRows && (vpnCellularSlot == 0 && !vpnOnWifi);

        int botLevel;
        int botMaxLevel;
        int botDotCount;
        boolean botRoam;
        boolean botVpn;
        if (showDualRows) {
            botLevel = sim2Level;
            botMaxLevel = sim2MaxLevel;
            botDotCount = sim2Is5G ? 5 : 4;
            botRoam = sim2Roam;
            botVpn = (vpnCellularSlot == 1 && !vpnOnWifi);
        } else {
            int singleSlot = resolveSingleSignalSlot(hasSim1, hasSim2);
            if (singleSlot == 0) {
                botLevel = sim1Level;
                botMaxLevel = sim1MaxLevel;
                botDotCount = sim1Is5G ? 5 : 4;
                botRoam = sim1Roam;
                botVpn = (vpnCellularSlot == 0 && !vpnOnWifi);
            } else if (singleSlot == 1) {
                botLevel = sim2Level;
                botMaxLevel = sim2MaxLevel;
                botDotCount = sim2Is5G ? 5 : 4;
                botRoam = sim2Roam;
                botVpn = (vpnCellularSlot == 1 && !vpnOnWifi);
            } else {
                botLevel = 0;
                botMaxLevel = 4;
                botDotCount = 4;
                botRoam = false;
                botVpn = false;
            }
        }

        boolean distinguishDataSim = showDualRows && !wifiConnected && cellularDataActive && (dataSlot == 0 || dataSlot == 1);
        float topDotRadius = dotRadius;
        float topDotSpacing = dotSpacing;
        float botDotRadius = dotRadius;
        float botDotSpacing = dotSpacing;
        if (distinguishDataSim) {
            float activeR = dotRadius * 1.04f;
            float activeSp = dotSpacing * 1.04f;
            float idleR = Math.max(1.25f, dotRadius * 0.86f);
            float idleSp = dotSpacing * 0.72f;
            if (dataSlot == 0) {
                topDotRadius = activeR;
                topDotSpacing = activeSp;
                botDotRadius = idleR;
                botDotSpacing = idleSp;
            } else {
                topDotRadius = idleR;
                topDotSpacing = idleSp;
                botDotRadius = activeR;
                botDotSpacing = activeSp;
            }
        }

        float[] topGroup = hasTopDots
                ? rowGroup(straightLeft, straightRight, topDotCount, topRoam, topDotSpacing, topDotRadius, metaTextSize)
                : null;
        float[] botGroup = drawBotDots
                ? rowGroup(straightLeft, straightRight, botDotCount, botRoam, botDotSpacing, botDotRadius, metaTextSize)
                : null;

        float botGapLeft;
        float botGapRight;
        if (drawBotDots) {
            botGapLeft = botGroup[0];
            botGapRight = botGroup[1];
        } else if (drawNoSimPct) {
            String pctText = batteryLevel + "%";
            float pctW = measureTextSlotWidth(pctText, h * 0.27f);
            float halfGap = Math.min((straightRight - straightLeft) * 0.48f, pctW * 0.5f + dp2px(2.4f));
            botGapLeft = Math.max(straightLeft, cx - halfGap);
            botGapRight = Math.min(straightRight, cx + halfGap);
        } else {
            botGapLeft = cx;
            botGapRight = cx;
        }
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

        if (hasBotGap) {
            if (right - radius > botGapRight) {
                ccwPath.lineTo(botGapRight, bottom);
            }
        } else {
            ccwPath.lineTo(botGapLeft, bottom);
        }

        strokePaint.setStrokeWidth(strokeW);
        if (!(isCharging && chargingWavyProgress)) {
            strokePaint.setColor(adjustAlpha(tintColor, 0.25f));
            canvas.drawPath(ccwPath, strokePaint);
        }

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

        if (isCharging && chargingWavyProgress) {
            drawUnfilledSmoothTrack(canvas, seg1Len, seg2Len, drawLen, strokeW, !hasBotGap);
        }
        if (drawLen > 0f) {
            strokePaint.setColor(activeBarColor);
            pathMeasure.setPath(ccwPath, false);
            progressPath.reset();
            float firstDraw = Math.min(drawLen, seg1Len);
            if (firstDraw > 0f) {
                if (isCharging && chargingWavyProgress) {
                    drawWavySegment(canvas, pathMeasure, 0f, firstDraw, strokeW);
                } else {
                    pathMeasure.getSegment(0f, firstDraw, progressPath, true);
                    canvas.drawPath(progressPath, strokePaint);
                }
            }
            if (drawLen > seg1Len && pathMeasure.nextContour()) {
                progressPath.reset();
                float secondDraw = Math.min(drawLen - seg1Len, seg2Len);
                if (secondDraw > 0f) {
                    if (isCharging && chargingWavyProgress) {
                        drawWavySegment(canvas, pathMeasure, 0f, secondDraw, strokeW);
                    } else {
                        pathMeasure.getSegment(0f, secondDraw, progressPath, true);
                        canvas.drawPath(progressPath, strokePaint);
                    }
                }
            }
        }

        int vpnAccentColor = (vpnOnWifi || vpnCellularSlot >= 0) ? resolveVpnAccentColor() : tintColor;

        if (hasTopDots) {
            drawSignalDots(canvas, top, topGroup, topLevel, topMaxLevel, topDotCount,
                    topVpn, vpnAccentColor, topRoam, topDotSpacing, topDotRadius, metaTextSize);
        }
        if (drawBotDots) {
            drawSignalDots(canvas, bottom, botGroup, botLevel, botMaxLevel, botDotCount,
                    botVpn, vpnAccentColor, botRoam, botDotSpacing, botDotRadius, metaTextSize);
        } else if (drawNoSimPct) {
            drawBottomBatteryPercent(canvas, cx, bottom, h * 0.27f, tintColor);
        }

        int innerFg = resolveInnerForegroundColor();
        int innerVpnCol = (vpnOnWifi || vpnCellularSlot >= 0) ? resolveVpnAccentColor() : innerFg;
        java.util.List<String> items = resolveVisibleCapsuleItems();
        int count = items.size();
        if (adaptiveWidth && lastVisibleCapsuleCount != count) {
            lastVisibleCapsuleCount = count;
            desiredWidthDirty = true;
            post(() -> {
                requestHierarchyRelayout();
                invalidate();
            });
        }
        float textScale = contentScalePercent / 100f;
        float iScale = iconScalePercent / 100f;
        float contentH = h * textScale;
        if (count == 1) {
            drawSlotItem(canvas, items.get(0), cx, cy, contentH, h * 0.48f * iScale, strokeW, innerFg, innerVpnCol);
        } else if (count == 2) {
            String leftId = items.get(0);
            String rightId = items.get(1);
            float baseHalfDist = (right - left) * 0.235f;
            float deltaHalf = dp2px(innerGapDp * (scalePercent / 100f)) * 0.5f;
            float maxElemHalf = h * 0.28f;
            float minHalfDist = maxElemHalf + dp2px(0.6f);
            float maxHalfDist = Math.max(minHalfDist, (right - left) * 0.5f - maxElemHalf - strokeW * 1.15f);
            float halfDist = Math.max(minHalfDist, Math.min(maxHalfDist, baseHalfDist + deltaHalf));
            drawSlotItem(canvas, leftId, cx - halfDist, cy, contentH, h * 0.48f * iScale, strokeW, innerFg, innerVpnCol);
            drawSlotItem(canvas, rightId, cx + halfDist, cy, contentH, h * 0.48f * iScale, strokeW, innerFg, innerVpnCol);
            if (capsuleSeparatorDot) {
                drawSeparatorDot(canvas, cx, cy, h, innerFg);
            }
        } else if (count >= 3) {
            float usableW = Math.max(h * 0.5f, (right - left) - strokeW * 2.4f - radius * 0.42f);
            float iconSize = Math.min(h * 0.44f * iScale, (usableW / count) * 0.92f);
            float[] itemW = new float[count];
            float sumW = 0f;
            for (int i = 0; i < count; i++) {
                itemW[i] = measureSlotItemWidth(items.get(i), contentH, iconSize);
                sumW += itemW[i];
            }
            float baseGap = h * 0.14f + dp2px(innerGapDp * (scalePercent / 100f)) * 0.25f;
            if (baseGap < h * 0.06f) baseGap = h * 0.06f;
            float[] gaps = new float[count - 1];
            boolean[] showDot = new boolean[count - 1];
            float sumGap = 0f;
            for (int i = 0; i < count - 1; i++) {
                boolean bothText = isTextLikeSlot(items.get(i)) && isTextLikeSlot(items.get(i + 1));
                showDot[i] = capsuleSeparatorDot;
                float g = baseGap + (showDot[i] ? h * 0.24f : (bothText ? h * 0.12f : 0f));
                gaps[i] = g;
                sumGap += g;
            }
            float totalW = sumW + sumGap;
            if (totalW > usableW && sumGap > 0f) {
                float availGap = Math.max(0f, usableW - sumW);
                float gapScale = Math.max(0.28f, Math.min(1f, availGap / sumGap));
                sumGap = 0f;
                for (int i = 0; i < gaps.length; i++) {
                    gaps[i] *= gapScale;
                    sumGap += gaps[i];
                }
                totalW = sumW + sumGap;
            }
            float compressScale = (totalW > usableW && totalW > 0f) ? (usableW / totalW) : 1f;
            float cursorX = cx - (totalW * compressScale) * 0.5f;
            for (int i = 0; i < count; i++) {
                float iw = itemW[i] * compressScale;
                float itemCx = cursorX + iw * 0.5f;
                drawSlotItem(canvas, items.get(i), itemCx, cy, contentH * compressScale, iconSize * compressScale, strokeW, innerFg, innerVpnCol);
                cursorX += iw;
                if (i < count - 1) {
                    float g = gaps[i] * compressScale;
                    if (showDot[i] && g >= dp2px(2.4f)) {
                        drawSeparatorDot(canvas, cursorX + g * 0.5f, cy, h, innerFg);
                    }
                    cursorX += g;
                }
            }
        }
        if (christmasSnowBadge) {
            drawChristmasSantaHat(canvas, right - radius * 0.44f, top + strokeW * 0.55f, Math.max(dp2px(6.4f), h * 0.36f));
        }
    }

    private void drawBottomBatteryPercent(Canvas canvas, float cx, float cy, float textSize, int color) {
        String pctText = batteryLevel + "%";
        Typeface prevTf = textPaint.getTypeface();
        boolean prevFb = textPaint.isFakeBoldText();
        applyCurrentTextTypeface();
        textPaint.setFakeBoldText(false);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(color);
        textPaint.setTextSize(textSize);
        applyWeightStrokeForSize(textSize);
        Rect r = new Rect();
        try { textPaint.getTextBounds(pctText, 0, pctText.length(), r); }
        catch (Throwable ignored) { r.set(0, 0, 0, 0); }
        float tw = textPaint.measureText(pctText);
        float x = (r.width() > 0) ? (cx - (r.left + r.right) * 0.5f) : (cx - tw * 0.5f);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(pctText, x, baseline, textPaint);
        resetTextWeightStroke();
        textPaint.setTypeface(prevTf);
        textPaint.setFakeBoldText(prevFb);
    }

    /**
     * 圣诞特别版彩蛋：歪戴在胶囊 / 圆环右上角的迷你圣诞小红帽。
     * 带经典正红帽身、微弯垂落帽尖、蓬松白绒帽檐与小白球，并附微弱描边以兼顾浅色与深色状态栏。
     */
    private void drawChristmasSantaHat(Canvas canvas, float anchorX, float anchorY, float size) {
        canvas.save();
        canvas.translate(anchorX, anchorY);
        canvas.rotate(26f);

        float brimW = size * 1.06f;
        float hatH = size * 0.88f;
        int outlineCol = adjustAlpha(tintColor, 0.38f);
        float outlineW = Math.max(0.75f, size * 0.08f);

        // 1. 红色弯曲帽身
        Path cone = new Path();
        cone.moveTo(-brimW * 0.44f, 0f);
        cone.cubicTo(
                -brimW * 0.26f, -hatH * 0.82f,
                brimW * 0.22f, -hatH * 1.02f,
                brimW * 0.56f, -hatH * 0.34f
        );
        cone.quadTo(
                brimW * 0.38f, -hatH * 0.12f,
                brimW * 0.44f, 0f
        );
        cone.close();

        fillPaint.setColor(0xFFE53935);
        canvas.drawPath(cone, fillPaint);

        // 帽身右侧柔和暗面立体感
        Path shade = new Path();
        shade.moveTo(brimW * 0.08f, -hatH * 0.62f);
        shade.quadTo(brimW * 0.36f, -hatH * 0.54f, brimW * 0.54f, -hatH * 0.34f);
        shade.quadTo(brimW * 0.34f, -hatH * 0.12f, brimW * 0.42f, 0f);
        shade.lineTo(brimW * 0.16f, 0f);
        shade.close();
        fillPaint.setColor(0xFFC62828);
        canvas.drawPath(shade, fillPaint);

        // 2. 垂落帽尖小白绒球
        float pomX = brimW * 0.58f;
        float pomY = -hatH * 0.24f;
        float pomR = size * 0.19f;
        fillPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(pomX, pomY, pomR, fillPaint);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(outlineW);
        strokePaint.setColor(outlineCol);
        canvas.drawCircle(pomX, pomY, pomR, strokePaint);

        // 3. 蓬松白色毛绒帽檐（三个重叠小雪球）
        float puffR = size * 0.21f;
        float[] px = new float[]{-brimW * 0.30f, 0f, brimW * 0.30f};
        float[] py = new float[]{puffR * 0.05f, -puffR * 0.12f, puffR * 0.05f};
        float[] pr = new float[]{puffR * 0.92f, puffR * 1.05f, puffR * 0.92f};

        fillPaint.setColor(0xFFFFFFFF);
        for (int i = 0; i < 3; i++) {
            canvas.drawCircle(px[i], py[i], pr[i], fillPaint);
        }
        // 帽檐底缘淡淡描边，确保白色状态栏上也轮廓分明
        Path brimArc = new Path();
        brimArc.moveTo(-brimW * 0.48f, puffR * 0.55f);
        brimArc.quadTo(0f, puffR * 0.98f, brimW * 0.48f, puffR * 0.55f);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawPath(brimArc, strokePaint);

        canvas.restore();
    }

    private boolean isTextLikeSlot(String itemId) {
        if (GestureConfig.SLOT_BATTERY.equals(itemId)
                || GestureConfig.SLOT_WATTAGE.equals(itemId)
                || GestureConfig.SLOT_TEMP.equals(itemId)
                || GestureConfig.SLOT_NET_SPEED.equals(itemId)) {
            return true;
        }
        if (GestureConfig.SLOT_NET.equals(itemId)
                && !wifiConnected
                && cellularDataActive
                && GestureConfig.CELL_DISPLAY_GEN.equals(cellDisplayMode)) {
            return true;
        }
        return false;
    }

    private void drawSeparatorDot(Canvas canvas, float cx, float cy, float h, int fgColor) {
        float dotR = Math.max(dp2px(0.95f), h * 0.055f);
        fillPaint.setColor(adjustAlpha(fgColor, 0.46f));
        canvas.drawCircle(cx, cy, dotR, fillPaint);
    }

    private float measureSlotItemWidth(String itemId, float h, float iconSize) {
        if (GestureConfig.SLOT_BATTERY.equals(itemId)) {
            String batText = String.valueOf(batteryLevel);
            return measureTextSlotWidth(batText, batteryLevel >= 100 ? h * 0.39f : h * 0.42f);
        } else if (GestureConfig.SLOT_WATTAGE.equals(itemId)) {
            // 锁定 "8.8W" 固定槽宽，避免功率数值跳动引起胶囊内图标和分隔点左右偏移
            float rawW = measureTextSlotWidth("8.8W", h * 0.42f);
            return Math.max(rawW * 0.90f, rawW - dp2px(0.8f));
        } else if (GestureConfig.SLOT_TEMP.equals(itemId)) {
            String label = (batteryTempC > 0f) ? (Math.round(batteryTempC) + "°") : "--°";
            return measureTextSlotWidth(label, h * 0.42f);
        } else if (GestureConfig.SLOT_NET_SPEED.equals(itemId)) {
            // Fix14：严格锁定 ↑88K 固定槽宽，超宽由 drawNetSpeedStacked 自动等比微缩字号
            return measureTextSlotWidth("↑88K", h * 0.27f);
        } else if (GestureConfig.SLOT_NET.equals(itemId)) {
            if (!wifiConnected && cellularDataActive) {
                if (GestureConfig.CELL_DISPLAY_GEN.equals(cellDisplayMode)) {
                    String gen = resolveActiveCellularGen();
                    return measureTextSlotWidth(gen, gen.length() >= 3 ? h * 0.37f : h * 0.42f);
                }
                boolean is5GA = "5GA".equals(resolveActiveCellularGen());
                return iconSize * (is5GA ? 1.14f : 1.06f);
            }
            // WiFi 外弧半宽 = 0.74*cos45° + 0.0825 ≈ 0.606*size，真实可视宽度约 1.22*size
            return iconSize * 1.22f;
        } else if (GestureConfig.SLOT_RINGER.equals(itemId)
                || GestureConfig.SLOT_HOTSPOT.equals(itemId)) {
            return iconSize * 0.96f;
        } else if (GestureConfig.SLOT_AIRPLANE.equals(itemId)) {
            return iconSize * 0.94f;
        } else if (GestureConfig.SLOT_BLUETOOTH.equals(itemId)) {
            return iconSize * 0.84f;
        } else if (GestureConfig.SLOT_LOCATION.equals(itemId)) {
            return iconSize * 0.88f;
        }
        return iconSize * 0.92f;
    }

    private float measureTextSlotWidth(String text, float textSize) {
        Typeface prevTf = textPaint.getTypeface();
        boolean prevFb = textPaint.isFakeBoldText();
        float prevSize = textPaint.getTextSize();
        applyCurrentTextTypeface();
        textPaint.setFakeBoldText(false);
        textPaint.setTextSize(textSize);
        String raw = (text != null) ? text : "";
        float advW = textPaint.measureText(raw);
        Rect r = new Rect();
        try {
            textPaint.getTextBounds(raw, 0, raw.length(), r);
        } catch (Throwable ignored) {
            r.set(0, 0, 0, 0);
        }
        // 直接按实际文本的纯字形墨迹宽度测量，不额外追加留白，避免文字与分隔点间距大于图标
        float inkW = (r.width() > 0) ? r.width() : advW;
        float strokePad = 0f;
        int curWeight = GestureConfig.clampFontWeight(this.fontWeight);
        if (curWeight > 400 && textSize > 0f) {
            strokePad = textSize * CUSTOM_WEIGHT_STROKE_STEP * ((curWeight - 400) / 100f);
        }
        float w = Math.min(advW, inkW) + strokePad;
        textPaint.setTypeface(prevTf);
        textPaint.setFakeBoldText(prevFb);
        textPaint.setTextSize(prevSize);
        return Math.max(w, textSize * 0.42f);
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

    private static String normalizeDigitsForWidth(String text) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder sb = null;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9' && c != '8') {
                if (sb == null) {
                    sb = new StringBuilder(text.length());
                    sb.append(text, 0, i);
                }
                sb.append('8');
            } else if (sb != null) {
                sb.append(c);
            }
        }
        return sb != null ? sb.toString() : text;
    }

    /**
     * Fix10：四级状态栏字体动态捕获链路：
     * 1) 遍历当前窗口视图树捕获实时 Clock TextView 的 Typeface 与 fontVariationSettings
     * 2) 无法命中（如 Android 17 纯 Compose 状态栏）时读取 SystemUI TextAppearance.StatusBar.Clock
     * 3) Android 16/17 兜底加载 google-sans-flex 并应用圆角可变字轴
     * 4) 最终回退 Typeface.DEFAULT（随后叠加用户自定义字重滑块）
     */
    private void captureStatusBarClockFontIfNeeded() {
        Typeface sharedTf = capturedClockBaseTypeface;
        if (sharedTf != null) {
            clockFontCaptureAttempted = true;
            if (cachedClockBaseRef != sharedTf
                    || !java.util.Objects.equals(cachedClockVarRef, capturedClockFontVariation)) {
                cachedCellularGenTypeface = null;
                applyCurrentTextTypeface();
            }
            return;
        }
        if (clockFontCaptureAttempted) return;
        clockFontCaptureAttempted = true;
        Typeface foundTf = null;
        String foundVar = null;

        // Tier 1: 遍历当前状态栏窗口视图树捕获真实 Clock TextView
        try {
            View rootV = getRootView();
            if (rootV != null) {
                android.widget.TextView clockTv = findClockTextViewRecursive(rootV, 0);
                if (clockTv != null) {
                    foundTf = clockTv.getTypeface();
                    if (android.os.Build.VERSION.SDK_INT >= 26) {
                        foundVar = clockTv.getFontVariationSettings();
                    }
                }
            }
        } catch (Throwable ignored) {}

        // Tier 2: 读取 com.android.systemui 的 TextAppearance.StatusBar.Clock 样式属性
        if (foundTf == null) {
            try {
                Context ctx = getContext();
                int styleId = ctx.getResources().getIdentifier(
                        "TextAppearance.StatusBar.Clock", "style", "com.android.systemui");
                if (styleId != 0) {
                    int[] attrs = (android.os.Build.VERSION.SDK_INT >= 28)
                            ? new int[]{android.R.attr.fontFamily, android.R.attr.fontVariationSettings}
                            : new int[]{android.R.attr.fontFamily};
                    android.content.res.TypedArray ta = ctx.obtainStyledAttributes(styleId, attrs);
                    try {
                        String family = ta.getString(0);
                        if (family != null && !family.isEmpty()) {
                            foundTf = Typeface.create(family, Typeface.NORMAL);
                        }
                        if (attrs.length > 1) {
                            String v = ta.getString(1);
                            if (v != null && !v.isEmpty()) foundVar = v;
                        }
                    } finally {
                        ta.recycle();
                    }
                }
            } catch (Throwable ignored) {}
        }

        // Tier 3: Android 16/17 兜底加载 google-sans-flex 圆角可变字体
        if (foundTf == null && android.os.Build.VERSION.SDK_INT >= 36) {
            try {
                Typeface gsf = Typeface.create("google-sans-flex", Typeface.NORMAL);
                if (gsf != null && !gsf.equals(Typeface.DEFAULT)) {
                    foundTf = gsf;
                    if (foundVar == null || foundVar.isEmpty()) {
                        foundVar = "'ROND' 100, 'wght' 600";
                    }
                }
            } catch (Throwable ignored) {}
        }

        if (foundTf != null) {
            capturedClockFontVariation = foundVar;
            capturedClockBaseTypeface = foundTf;
            cachedCellularGenTypeface = null; // 强制刷新缓存字形
            applyCurrentTextTypeface();
            if (isInPreview()) {
                requestLayout();
                invalidate();
            }
        }
    }

    private android.widget.TextView findClockTextViewRecursive(View v, int depth) {
        if (v == null || depth > 14 || v == this) return null;
        if (v instanceof android.widget.TextView) {
            String cls = v.getClass().getSimpleName();
            if ("Clock".equals(cls) || cls.endsWith("Clock")) {
                return (android.widget.TextView) v;
            }
            int id = v.getId();
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = getResources().getResourceEntryName(id);
                    if ("clock".equals(name)) return (android.widget.TextView) v;
                } catch (Throwable ignored) {}
            }
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) v;
            int n = vg.getChildCount();
            for (int i = 0; i < n; i++) {
                android.widget.TextView hit = findClockTextViewRecursive(vg.getChildAt(i), depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private void applyCurrentTextTypeface() {
        Typeface tf = resolveCellularGenTypeface();
        textPaint.setTypeface(tf);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            try {
                textPaint.setFontVariationSettings(cachedResolvedVariation);
            } catch (Throwable ignored) {}
        }
    }

    private void applyWeightStrokeForSize(float textSize) {
        int targetWeight = GestureConfig.clampFontWeight(this.fontWeight);
        if (targetWeight > 400 && textSize > 0f) {
            float steps = (targetWeight - 400) / 100f;
            textPaint.setStyle(Paint.Style.FILL_AND_STROKE);
            textPaint.setStrokeJoin(Paint.Join.ROUND);
            textPaint.setStrokeCap(Paint.Cap.ROUND);
            textPaint.setStrokeWidth(textSize * CUSTOM_WEIGHT_STROKE_STEP * steps);
        } else {
            textPaint.setStyle(Paint.Style.FILL);
            textPaint.setStrokeWidth(0f);
        }
    }

    private void resetTextWeightStroke() {
        textPaint.setStyle(Paint.Style.FILL);
        textPaint.setStrokeWidth(0f);
    }

    private float getIconStrokeScale() {
        // 400 -> 0.85x, 500 -> 0.94x, 600 -> 1.03x, 700 -> 1.12x, 800 -> 1.21x, 900 -> 1.30x
        int targetWeight = GestureConfig.clampFontWeight(this.fontWeight);
        float steps = (targetWeight - 400) / 100f;
        return 0.85f + 0.09f * steps;
    }

    public String formatFontDiag() {
        int w = GestureConfig.clampFontWeight(this.fontWeight);
        float ratio = CUSTOM_WEIGHT_STROKE_STEP * ((w - 400) / 100f);
        return "w=" + w
                + " mode=custom_stroke"
                + " ratio=" + String.format(java.util.Locale.US, "%.3f", ratio)
                + " capVar=" + capturedClockFontVariation
                + " resVar=" + cachedResolvedVariation;
    }

    private Typeface resolveCellularGenTypeface() {
        // 统一锁定 400 基底字重，彻底规避不同 ROM/字体的字重轴差异及 700->800 伪粗体跳变；
        // 400~900 全部由 applyWeightStrokeForSize 的 FILL_AND_STROKE 圆角描边平滑控制粗细。
        int weightAdj = 0;
        int baseWeight = 400;
        Typeface sharedBaseTf = capturedClockBaseTypeface;
        String sharedClockVar = capturedClockFontVariation;
        Typeface baseTf = (sharedBaseTf != null) ? sharedBaseTf : Typeface.DEFAULT;
        if (cachedCellularGenTypeface != null
                && cachedCellularGenWeightAdj == weightAdj
                && cachedCustomFontWeight == baseWeight
                && cachedClockBaseRef == baseTf
                && java.util.Objects.equals(cachedClockVarRef, sharedClockVar)) {
            return cachedCellularGenTypeface;
        }
        Typeface tf;
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            tf = Typeface.create(baseTf, baseWeight, false);
        } else {
            tf = baseTf;
        }

        String appliedVar = null;
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            String candidateVar;
            if (sharedClockVar != null && !sharedClockVar.isEmpty()) {
                if (sharedClockVar.contains("'wght'")) {
                    candidateVar = sharedClockVar.replaceAll("'wght'\s+[0-9.]+", "'wght' " + baseWeight);
                } else {
                    candidateVar = sharedClockVar + ", 'wght' " + baseWeight;
                }
            } else {
                candidateVar = "'wght' " + baseWeight;
            }
            try {
                textPaint.setTypeface(tf);
                boolean varOk = textPaint.setFontVariationSettings(candidateVar);
                if (varOk) {
                    appliedVar = candidateVar;
                }
            } catch (Throwable ignored) {}
        }

        cachedCellularGenTypeface = tf;
        cachedResolvedVariation = appliedVar;
        cachedClockBaseRef = baseTf;
        cachedClockVarRef = sharedClockVar;
        cachedCellularGenWeightAdj = weightAdj;
        cachedCustomFontWeight = baseWeight;
        return tf;
    }

    private void drawCellularGenText(Canvas canvas, float cx, float cy, float textSize, String genText, int color) {
        if (genText == null || genText.isEmpty()) genText = "4G";
        Typeface prevTypeface = textPaint.getTypeface();
        boolean prevFakeBold = textPaint.isFakeBoldText();
        applyCurrentTextTypeface();
        textPaint.setFakeBoldText(false);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(color);
        textPaint.setTextSize(textSize);
        applyWeightStrokeForSize(textSize);
        Rect r = new Rect();
        try { textPaint.getTextBounds(genText, 0, genText.length(), r); }
        catch (Throwable ignored) { r.set(0, 0, 0, 0); }
        float tw = textPaint.measureText(genText);
        float x = (r.width() > 0) ? (cx - (r.left + r.right) * 0.5f) : (cx - tw * 0.5f);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(genText, x, baseline, textPaint);
        resetTextWeightStroke();
        textPaint.setTypeface(prevTypeface);
        textPaint.setFakeBoldText(prevFakeBold);
    }

    private void drawSlotItem(Canvas canvas, String itemId, float cx, float cy,
                              float h, float iconSize, float strokeW, int fgColor, int vpnAccentColor) {
        if (GestureConfig.SLOT_NET.equals(itemId)) {
            if (wifiConnected) {
                if (showWifiIcon) {
                    drawWifiIcon(canvas, cx, cy, iconSize, true, wifiLevel, vpnAccentColor, fgColor, strokeW);
                }
            } else if (cellularDataActive) {
                boolean vpnOnData = (vpnCellularSlot >= 0 && !vpnOnWifi);
                int cellCol = vpnOnData ? vpnAccentColor : fgColor;
                if (GestureConfig.CELL_DISPLAY_GEN.equals(cellDisplayMode)) {
                    String gen = resolveActiveCellularGen();
                    drawCellularGenText(canvas, cx, cy, gen.length() >= 3 ? h * 0.37f : h * 0.42f, gen, cellCol);
                } else {
                    boolean is5GA = "5GA".equals(resolveActiveCellularGen());
                    drawCellularDataIcon(canvas, cx, cy, iconSize * 0.90f, cellCol, strokeW, is5GA);
                }
            } else if (showWifiIcon) {
                drawWifiIcon(canvas, cx, cy, iconSize, false, 0, vpnAccentColor, fgColor, strokeW);
            }
        } else if (GestureConfig.SLOT_BATTERY.equals(itemId)) {
            String batText = String.valueOf(batteryLevel);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(fgColor);
            applyCurrentTextTypeface();
            textPaint.setFakeBoldText(false);
            float batTextSize = batteryLevel >= 100 ? h * 0.39f : h * 0.42f;
            textPaint.setTextSize(batTextSize);
            applyWeightStrokeForSize(batTextSize);
            Rect inkR = new Rect();
            try { textPaint.getTextBounds(batText, 0, batText.length(), inkR); }
            catch (Throwable ignored) { inkR.set(0, 0, 0, 0); }
            float batW = textPaint.measureText(batText);
            float batX = (inkR.width() > 0) ? (cx - (inkR.left + inkR.right) * 0.5f) : (cx - batW * 0.5f);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float textBaseline = cy - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(batText, batX, textBaseline, textPaint);
            resetTextWeightStroke();
        } else if (GestureConfig.SLOT_BLUETOOTH.equals(itemId)) {
            drawBluetoothIcon(canvas, cx, cy, iconSize * 0.90f, fgColor, strokeW);
        } else if (GestureConfig.SLOT_NFC.equals(itemId)) {
            drawNfcIcon(canvas, cx, cy, iconSize * 0.88f, fgColor, strokeW);
        } else if (GestureConfig.SLOT_WATTAGE.equals(itemId)) {
            drawWattageText(canvas, cx, cy, h, fgColor);
        } else if (GestureConfig.SLOT_RINGER.equals(itemId)) {
            drawRingerIcon(canvas, cx, cy, iconSize * 0.90f, fgColor, strokeW);
        } else if (GestureConfig.SLOT_ALARM.equals(itemId)) {
            drawAlarmIcon(canvas, cx, cy, iconSize * 0.90f, fgColor, strokeW);
        } else if (GestureConfig.SLOT_LOCATION.equals(itemId)) {
            drawLocationIcon(canvas, cx, cy, iconSize * 0.92f, fgColor, strokeW);
        } else if (GestureConfig.SLOT_DND.equals(itemId)) {
            drawDndIcon(canvas, cx, cy, iconSize * 0.86f, fgColor, strokeW);
        } else if (GestureConfig.SLOT_HOTSPOT.equals(itemId)) {
            drawHotspotIcon(canvas, cx, cy, iconSize * 0.90f, fgColor, strokeW);
        } else if (GestureConfig.SLOT_TEMP.equals(itemId)) {
            drawTempText(canvas, cx, cy, h, fgColor);
        } else if (GestureConfig.SLOT_AIRPLANE.equals(itemId)) {
            drawAirplaneIcon(canvas, cx, cy, iconSize * 0.92f, fgColor, strokeW);
        } else if (GestureConfig.SLOT_NET_SPEED.equals(itemId)) {
            drawNetSpeedStacked(canvas, cx, cy, h, fgColor);
        }
    }

    private void drawBluetoothIcon(Canvas canvas, float cx, float cy, float size, int fgColor, float restoreStrokeW) {
        int col = (btOn || btConnected) ? fgColor : adjustAlpha(fgColor, 0.32f);
        float sw = Math.max(1.25f, size * 0.155f * getIconStrokeScale());
        strokePaint.setStrokeWidth(sw);
        strokePaint.setColor(col);
        float hh = size * 0.44f;
        float ww = size * 0.28f;
        Path path = new Path();
        path.moveTo(cx - ww * 0.8f, cy - hh * 0.45f);
        path.lineTo(cx + ww, cy + hh * 0.45f);
        path.lineTo(cx, cy + hh);
        path.lineTo(cx, cy - hh);
        path.lineTo(cx + ww, cy - hh * 0.45f);
        path.lineTo(cx - ww * 0.8f, cy + hh * 0.45f);
        canvas.drawPath(path, strokePaint);
        strokePaint.setStrokeWidth(restoreStrokeW);
    }

    private void drawNfcIcon(Canvas canvas, float cx, float cy, float size, int fgColor, float restoreStrokeW) {
        int col = nfcOn ? fgColor : adjustAlpha(fgColor, 0.32f);
        float sw = Math.max(1.25f, size * 0.155f * getIconStrokeScale());
        strokePaint.setStrokeWidth(sw);
        strokePaint.setColor(col);
        float r = size * 0.44f;
        RectF box = new RectF(cx - r, cy - r, cx + r, cy + r);
        canvas.drawRoundRect(box, size * 0.14f, size * 0.14f, strokePaint);
        float nx = size * 0.18f;
        float ny = size * 0.21f;
        canvas.drawLine(cx - nx, cy + ny, cx - nx, cy - ny, strokePaint);
        canvas.drawLine(cx - nx, cy - ny, cx + nx, cy + ny, strokePaint);
        canvas.drawLine(cx + nx, cy + ny, cx + nx, cy - ny, strokePaint);
        strokePaint.setStrokeWidth(restoreStrokeW);
    }

    private void drawWattageText(Canvas canvas, float cx, float cy, float h, int fgColor) {
        float w = Math.max(0f, powerWatts);
        String label = (w >= 10f) ? (Math.round(w) + "W") : String.format(java.util.Locale.US, "%.1fW", w);
        int col = isCharging ? (powerWatts > 10f ? resolveFastChargeBarColor() : resolveChargeBarColor()) : fgColor;
        Typeface prevTf = textPaint.getTypeface();
        boolean prevFb = textPaint.isFakeBoldText();
        applyCurrentTextTypeface();
        textPaint.setFakeBoldText(false);
        textPaint.setTextAlign(Paint.Align.LEFT);
        float baseSize = label.length() >= 5 ? h * 0.37f : h * 0.42f;
        float maxSlotW = measureTextSlotWidth("8.8W", h * 0.42f);
        textPaint.setColor(col);
        textPaint.setTextSize(baseSize);
        float tw = textPaint.measureText(label);
        float finalSize = baseSize;
        if (tw > maxSlotW && tw > 0f) {
            float shrink = Math.max(0.75f, maxSlotW / tw);
            finalSize = baseSize * shrink;
            textPaint.setTextSize(finalSize);
            tw = textPaint.measureText(label);
        }
        applyWeightStrokeForSize(finalSize);
        Rect r = new Rect();
        try { textPaint.getTextBounds(label, 0, label.length(), r); }
        catch (Throwable ignored) { r.set(0, 0, 0, 0); }
        float x = (r.width() > 0) ? (cx - (r.left + r.right) * 0.5f) : (cx - tw * 0.5f);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(label, x, baseline, textPaint);
        resetTextWeightStroke();
        textPaint.setTypeface(prevTf);
        textPaint.setFakeBoldText(prevFb);
    }

    private void drawRingerIcon(Canvas canvas, float cx, float cy, float size, int fgColor, float restoreStrokeW) {
        float sw = Math.max(1.3f, size * 0.155f * getIconStrokeScale());
        strokePaint.setStrokeWidth(sw);
        int col = fgColor;
        strokePaint.setColor(col);
        fillPaint.setColor(col);

        float r = size * 0.34f;
        RectF bell = new RectF(cx - r, cy - r * 1.05f, cx + r, cy + r * 0.75f);
        canvas.drawArc(bell, 180f, 180f, false, strokePaint);
        canvas.drawLine(cx - r, cy - r * 0.15f, cx - r * 1.22f, cy + r * 0.88f, strokePaint);
        canvas.drawLine(cx + r, cy - r * 0.15f, cx + r * 1.22f, cy + r * 0.88f, strokePaint);
        canvas.drawLine(cx - r * 1.32f, cy + r * 0.88f, cx + r * 1.32f, cy + r * 0.88f, strokePaint);
        canvas.drawCircle(cx, cy + r * 1.22f, sw * 0.62f, fillPaint);

        if (ringerMode == android.media.AudioManager.RINGER_MODE_SILENT) {
            canvas.drawLine(cx - r * 1.38f, cy - r * 1.18f, cx + r * 1.38f, cy + r * 1.28f, strokePaint);
        } else if (ringerMode == android.media.AudioManager.RINGER_MODE_VIBRATE) {
            canvas.drawLine(cx - r * 1.62f, cy - r * 0.45f, cx - r * 1.62f, cy + r * 0.55f, strokePaint);
            canvas.drawLine(cx + r * 1.62f, cy - r * 0.45f, cx + r * 1.62f, cy + r * 0.55f, strokePaint);
        }
        strokePaint.setStrokeWidth(restoreStrokeW);
    }


    private void drawAlarmIcon(Canvas canvas, float cx, float cy, float size, int fgColor, float restoreStrokeW) {
        int col = alarmOn ? fgColor : adjustAlpha(fgColor, 0.30f);
        float sw = Math.max(1.25f, size * 0.155f * getIconStrokeScale());
        strokePaint.setStrokeWidth(sw);
        strokePaint.setColor(col);
        float r = size * 0.40f;
        canvas.drawCircle(cx, cy + size * 0.04f, r, strokePaint);
        canvas.drawLine(cx, cy + size * 0.04f, cx, cy - r * 0.45f, strokePaint);
        canvas.drawLine(cx, cy + size * 0.04f, cx + r * 0.45f, cy + size * 0.16f, strokePaint);
        canvas.drawLine(cx - r * 0.95f, cy - r * 0.85f, cx - r * 0.45f, cy - r * 1.15f, strokePaint);
        canvas.drawLine(cx + r * 0.45f, cy - r * 1.15f, cx + r * 0.95f, cy - r * 0.85f, strokePaint);
        strokePaint.setStrokeWidth(restoreStrokeW);
    }

    private void drawLocationIcon(Canvas canvas, float cx, float cy, float size, int fgColor, float restoreStrokeW) {
        int col = locationOn ? fgColor : adjustAlpha(fgColor, 0.30f);
        float sw = Math.max(1.25f, size * 0.155f * getIconStrokeScale());
        strokePaint.setStrokeWidth(sw);
        strokePaint.setColor(col);
        fillPaint.setColor(col);
        float r = size * 0.30f;
        float topCy = cy - size * 0.10f;
        canvas.drawCircle(cx, topCy, r, strokePaint);
        canvas.drawLine(cx - r * 0.78f, topCy + r * 0.62f, cx, cy + size * 0.46f, strokePaint);
        canvas.drawLine(cx + r * 0.78f, topCy + r * 0.62f, cx, cy + size * 0.46f, strokePaint);
        canvas.drawCircle(cx, topCy, r * 0.34f, fillPaint);
        strokePaint.setStrokeWidth(restoreStrokeW);
    }

    private void drawDndIcon(Canvas canvas, float cx, float cy, float size, int fgColor, float restoreStrokeW) {
        int col = dndOn ? fgColor : adjustAlpha(fgColor, 0.30f);
        float sw = Math.max(1.3f, size * 0.16f * getIconStrokeScale());
        strokePaint.setStrokeWidth(sw);
        strokePaint.setColor(col);
        float r = size * 0.44f;
        canvas.drawCircle(cx, cy, r, strokePaint);
        canvas.drawLine(cx - r * 0.54f, cy, cx + r * 0.54f, cy, strokePaint);
        strokePaint.setStrokeWidth(restoreStrokeW);
    }

    private void drawHotspotIcon(Canvas canvas, float cx, float cy, float size, int fgColor, float restoreStrokeW) {
        int col = hotspotOn ? fgColor : adjustAlpha(fgColor, 0.30f);
        float iconScale = getIconStrokeScale();
        float sw = Math.max(1.2f, size * 0.145f * Math.min(1.20f, iconScale));
        strokePaint.setStrokeWidth(sw);
        strokePaint.setColor(col);
        fillPaint.setColor(col);
        canvas.drawCircle(cx, cy, size * 0.11f, fillPaint);
        float r1 = size * 0.28f;
        RectF a1 = new RectF(cx - r1, cy - r1, cx + r1, cy + r1);
        canvas.drawArc(a1, 130f, 100f, false, strokePaint);
        canvas.drawArc(a1, -50f, 100f, false, strokePaint);
        float r2 = size * 0.44f;
        RectF a2 = new RectF(cx - r2, cy - r2, cx + r2, cy + r2);
        canvas.drawArc(a2, 135f, 90f, false, strokePaint);
        canvas.drawArc(a2, -45f, 90f, false, strokePaint);
        strokePaint.setStrokeWidth(restoreStrokeW);
    }

    private void drawTempText(Canvas canvas, float cx, float cy, float h, int fgColor) {
        String label = (batteryTempC > 0f) ? (Math.round(batteryTempC) + "°") : "--°";
        Typeface prevTf = textPaint.getTypeface();
        boolean prevFb = textPaint.isFakeBoldText();
        applyCurrentTextTypeface();
        textPaint.setFakeBoldText(false);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(fgColor);
        float tempSize = h * 0.42f;
        textPaint.setTextSize(tempSize);
        applyWeightStrokeForSize(tempSize);
        Rect r = new Rect();
        try { textPaint.getTextBounds(label, 0, label.length(), r); }
        catch (Throwable ignored) { r.set(0, 0, 0, 0); }
        float tw = textPaint.measureText(label);
        float x = (r.width() > 0) ? (cx - (r.left + r.right) * 0.5f) : (cx - tw * 0.5f);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(label, x, baseline, textPaint);
        resetTextWeightStroke();
        textPaint.setTypeface(prevTf);
        textPaint.setFakeBoldText(prevFb);
    }

    private void drawAirplaneIcon(Canvas canvas, float cx, float cy, float size, int fgColor, float restoreStrokeW) {
        int col = airplaneOn ? fgColor : adjustAlpha(fgColor, 0.30f);
        float sw = Math.max(1.25f, size * 0.155f * getIconStrokeScale());
        strokePaint.setStrokeWidth(sw);
        strokePaint.setColor(col);
        // Fuselage
        canvas.drawLine(cx, cy - size * 0.44f, cx, cy + size * 0.42f, strokePaint);
        // Main wings
        canvas.drawLine(cx - size * 0.42f, cy + size * 0.08f, cx, cy - size * 0.16f, strokePaint);
        canvas.drawLine(cx + size * 0.42f, cy + size * 0.08f, cx, cy - size * 0.16f, strokePaint);
        // Tail
        canvas.drawLine(cx - size * 0.20f, cy + size * 0.40f, cx, cy + size * 0.26f, strokePaint);
        canvas.drawLine(cx + size * 0.20f, cy + size * 0.40f, cx, cy + size * 0.26f, strokePaint);
        strokePaint.setStrokeWidth(restoreStrokeW);
    }


    private static String formatCompactSpeed(long bytesPerSec) {
        if (bytesPerSec < 1024L) {
            return "0K";
        } else if (bytesPerSec < 1024L * 1024L) {
            long kb = Math.round(bytesPerSec / 1024.0);
            return Math.min(999L, Math.max(1L, kb)) + "K";
        } else {
            double mb = bytesPerSec / (1024.0 * 1024.0);
            if (mb >= 10.0) return Math.round(mb) + "M";
            return String.format(java.util.Locale.US, "%.1fM", mb);
        }
    }

    private void drawNetSpeedStacked(Canvas canvas, float cx, float cy, float h, int fgColor) {
        String upTxt = "↑" + formatCompactSpeed(txBps);
        String dnTxt = "↓" + formatCompactSpeed(rxBps);
        Typeface prevTf = textPaint.getTypeface();
        boolean prevFb = textPaint.isFakeBoldText();
        float baseSize = h * 0.27f;
        float slotW = measureTextSlotWidth("↑88K", baseSize);
        applyCurrentTextTypeface();
        textPaint.setFakeBoldText(false);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setColor(fgColor);
        textPaint.setTextSize(baseSize);
        float maxActualW = Math.max(textPaint.measureText(upTxt), textPaint.measureText(dnTxt));
        float finalSize = baseSize;
        if (maxActualW > slotW && maxActualW > 0f) {
            float shrink = Math.max(0.68f, slotW / maxActualW);
            finalSize = baseSize * shrink;
            textPaint.setTextSize(finalSize);
        }
        applyWeightStrokeForSize(finalSize);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float lineOffset = h * 0.175f;
        float baseShift = -(fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(upTxt, cx, cy - lineOffset + baseShift, textPaint);
        canvas.drawText(dnTxt, cx, cy + lineOffset + baseShift, textPaint);
        resetTextWeightStroke();
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTypeface(prevTf);
        textPaint.setFakeBoldText(prevFb);
    }

    private void drawWifiIcon(Canvas canvas, float cx, float cy, float size,
                              boolean connected, int level, int vpnAccentColor, int fgColor, float restoreStrokeW) {
        int activeCol = connected ? (vpnOnWifi ? vpnAccentColor : fgColor)
                : adjustAlpha(fgColor, 0.38f);
        int dimCol = adjustAlpha(fgColor, 0.38f);

        float iconScale = getIconStrokeScale();
        float dotY = cy + size * 0.34f;
        fillPaint.setColor((connected && level >= 1) ? activeCol : dimCol);
        canvas.drawCircle(cx, dotY, size * 0.145f * (0.92f + 0.08f * iconScale), fillPaint);

        strokePaint.setStrokeWidth(Math.max(1.45f, size * 0.165f * iconScale));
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
                                      int color, float restoreStrokeW, boolean is5GA) {
        float iconScale = getIconStrokeScale();
        float sw = Math.max(1.45f, size * 0.165f * iconScale);
        strokePaint.setStrokeWidth(sw);
        strokePaint.setColor(color);

        float shiftX = is5GA ? -size * 0.08f : 0f;
        float dx = is5GA ? size * 0.24f : size * 0.28f;
        float topY = cy - size * 0.38f;
        float botY = cy + size * 0.38f;
        float head = size * 0.22f;

        float lx = cx + shiftX - dx;
        canvas.drawLine(lx, botY, lx, topY, strokePaint);
        canvas.drawLine(lx - head, topY + head, lx, topY, strokePaint);
        canvas.drawLine(lx + head, topY + head, lx, topY, strokePaint);

        float rx = cx + shiftX + dx;
        canvas.drawLine(rx, topY, rx, botY, strokePaint);
        canvas.drawLine(rx - head, botY - head, rx, botY, strokePaint);
        canvas.drawLine(rx + head, botY - head, rx, botY, strokePaint);

        if (is5GA) {
            float pSw = Math.max(1.05f, size * 0.125f * iconScale);
            float halfW = size * 0.145f;
            float halfH = size * 0.18f;
            float px = cx + size * 0.42f;
            float py = cy - size * 0.30f;
            strokePaint.setStrokeWidth(pSw);
            canvas.drawLine(px - halfW, py + halfH, px, py - halfH, strokePaint);
            canvas.drawLine(px, py - halfH, px + halfW, py + halfH, strokePaint);
            canvas.drawLine(px - halfW * 0.62f, py + halfH * 0.25f,
                    px + halfW * 0.62f, py + halfH * 0.25f, strokePaint);
        }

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

    private void drawSignalDots(Canvas canvas, float rowY, float[] group, int level, int maxLevel, int dotCount,
                                boolean vpnActive, int vpnAccentColor,
                                boolean roam, float fallbackSpacing, float dotRadius, float metaTextSize) {
        int litColor = vpnActive ? vpnAccentColor : tintColor;
        float dotsStartX = group[2];
        float spacing = (group.length > 4) ? group[4] : fallbackSpacing;

        int litCount = computeLitDotCount(level, maxLevel, dotCount);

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
            applyWeightStrokeForSize(metaTextSize);
            canvas.drawText("R", group[3], metaBaseline, textPaint);
            resetTextWeightStroke();
        }
    }

    /**
     * 修复部分机型在胶囊处无法下拉状态栏：
     * - 无手势时直接穿透；
     * - 有手势时，一旦检测到纵向或超过阈值的滑动，立即取消点击/长按并返回 false 交还状态栏下拉。
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (isInPreview() || !hasGestureActive) return false;
        int act = ev.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            downRawX = ev.getRawX();
            downRawY = ev.getRawY();
            // 顶部极边缘下拉（HyperOS 4 控制中心/通知栏下拉热区）直接放行，零延迟穿透
            if (downRawY < dp2px(6f)) {
                passedToShade = true;
                releaseParentTouchIntercept();
                return false;
            }
            passedToShade = false;
            releaseParentTouchIntercept();
        } else if (act == MotionEvent.ACTION_MOVE && !passedToShade) {
            releaseParentTouchIntercept();
            float dx = Math.abs(ev.getRawX() - downRawX);
            float rawDy = ev.getRawY() - downRawY;
            float dy = Math.abs(rawDy);
            float downThreshold = Math.max(4f, touchSlop * 0.45f);
            if ((rawDy > downThreshold && rawDy >= dx) || dy > touchSlop || dx > touchSlop) {
                passedToShade = true;
                cancelLongPress();
                setPressed(false);
                MotionEvent cancel = MotionEvent.obtain(ev);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                releaseParentTouchIntercept();
                return false;
            }
        } else if (passedToShade) {
            return false;
        }
        return super.dispatchTouchEvent(ev);
    }


    private void releaseParentTouchIntercept() {
        ViewParent p = getParent();
        int depth = 0;
        while (p != null && depth < 4) {
            try { p.requestDisallowInterceptTouchEvent(false); } catch (Throwable ignored) {}
            p = p.getParent();
            depth++;
        }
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
