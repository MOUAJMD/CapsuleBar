package com.circular.evox;

import android.animation.ArgbEvaluator;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 纯 Android Framework 实现的 Material 3 Expressive 组件与物理弹簧动效库（零第三方依赖）。
 * 包含：
 * 1. M3ESpring / SpringInterpolator（标准二阶阻尼谐振弹簧方程，支持欠阻尼/临界/过阻尼）
 * 2. M3ETheme（API 34+ 原生 M3E 动态色令牌直读 + API 31–33 精确 tonal 回退 + Edge-to-Edge + Google Sans Flex）
 * 3. BottomScrimView（108dp 非线性 cubic ease-out 底部渐隐护垫）
 * 4. VectorIconView（加粗清晰自绘矢量图标，零外部图片资源）
 * 5. FloatingPillNavBar（滑动 secondaryContainer 指示药丸 + 内边缘光泽 + 弹簧展开）
 * 6. M3ESwitch（surfaceContainerHighest 关闭底轨 + 20dp→24dp 弹簧生长 + 细线 × / ✓）
 * 7. M3ESlider（16dp 粗轨 + 4dp×44dp 竖条手柄 + 拖动 4dp→2dp 弹性微缩）
 * 8. M3EBottomSheet（28dp 顶部圆角原生 Modal Bottom Sheet + 手势下滑关闭 + 16dp 圆角卡片单/多选 + 矢量选择框）
 */
public final class M3EViews {

    private M3EViews() {}

    /**
     * 标准二阶阻尼谐振弹簧插值器：求解 x'' + 2ζω₀x' + ω₀²(x - 1) = 0（初始 x(0)=0, x'(0)=0）。
     * 完整覆盖欠阻尼 (ζ < 1)、临界阻尼 (ζ = 1) 与过阻尼 (ζ > 1) 三种物理形态。
     */
    public static final class M3ESpring implements TimeInterpolator {
        private final float dampingRatio;
        private final float omega0;
        private final float durationSec;
        private final long durationMs;
        private final float endValue;

        public M3ESpring(float dampingRatio, float stiffness) {
            this.dampingRatio = Math.max(0.25f, Math.min(2.0f, dampingRatio));
            float k = Math.max(40f, stiffness);
            this.omega0 = (float) Math.sqrt(k);
            // 根据阻尼衰减包络 e^(-ζω₀T) <= 0.002 计算物理收敛时长
            float effectiveZeta = Math.min(this.dampingRatio, 1.0f);
            float settleSec = (float) (Math.log(500.0) / Math.max(1.0, effectiveZeta * this.omega0));
            this.durationSec = Math.max(0.18f, Math.min(0.65f, settleSec));
            this.durationMs = Math.round(this.durationSec * 1000f);
            this.endValue = evalAtTime(this.durationSec);
        }

        private float evalAtTime(float t) {
            double z = dampingRatio;
            double w = omega0;
            if (z < 0.999) {
                double root = Math.sqrt(1.0 - z * z);
                double wd = w * root;
                double decay = Math.exp(-z * w * t);
                double term = Math.cos(wd * t) + (z / root) * Math.sin(wd * t);
                return (float) (1.0 - decay * term);
            } else if (z <= 1.001) {
                double decay = Math.exp(-w * t);
                return (float) (1.0 - decay * (1.0 + w * t));
            } else {
                double root = Math.sqrt(z * z - 1.0);
                double r1 = -w * (z - root);
                double r2 = -w * (z + root);
                double c1 = r2 / (r2 - r1);
                double c2 = -r1 / (r2 - r1);
                return (float) (1.0 - (c1 * Math.exp(r1 * t) + c2 * Math.exp(r2 * t)));
            }
        }

        public long getRecommendedDurationMs() {
            return durationMs;
        }

        @Override
        public float getInterpolation(float input) {
            if (input <= 0f) return 0f;
            if (input >= 1f) return 1f;
            float t = input * durationSec;
            float val = evalAtTime(t);
            // 仅在临界/过阻尼时归一化至 1.0；欠阻尼末段几乎已收敛到 1.0，平滑修正端点消除跳变
            if (dampingRatio >= 0.999f) {
                return endValue > 0.0001f ? (val / endValue) : input;
            }
            float residual = (1f - endValue) * input;
            return val + residual;
        }

        public static M3ESpring fastSpatial() {
            return new M3ESpring(0.60f, 800f);
        }

        public static M3ESpring defaultSpatial() {
            return new M3ESpring(0.62f, 380f);
        }

        public static M3ESpring slowSpatial() {
            return new M3ESpring(0.72f, 220f);
        }

        public static M3ESpring fastEffects() {
            return new M3ESpring(1.0f, 1200f);
        }
    }

    /** 兼容既有引用的弹簧插值器包装。 */
    public static final class SpringInterpolator implements TimeInterpolator {
        private final M3ESpring delegate;

        public SpringInterpolator(float dampingRatio, float stiffness) {
            this.delegate = new M3ESpring(dampingRatio, stiffness);
        }

        @Override
        public float getInterpolation(float input) {
            return delegate.getInterpolation(input);
        }
    }

    public static M3ESpring springSnappy() {
        return M3ESpring.fastSpatial();
    }

    public static M3ESpring springGentle() {
        return M3ESpring.defaultSpatial();
    }

    public static M3ESpring springPlayful() {
        return new M3ESpring(0.50f, 420f);
    }

    /** 给任意按钮 / 卡片附加 M3E FastSpatial 弹簧按压回弹（不拦截 OnClick）。 */
    public static void attachSpringPress(View v) {
        attachSpringPress(v, 0.96f);
    }

    public static void attachSpringPress(View v, float pressedScale) {
        if (v == null) return;
        v.setOnTouchListener((view, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                view.animate().cancel();
                M3ESpring s = M3ESpring.fastEffects();
                view.animate()
                        .scaleX(pressedScale)
                        .scaleY(pressedScale)
                        .setDuration(Math.min(110L, s.getRecommendedDurationMs()))
                        .setInterpolator(s)
                        .start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                view.animate().cancel();
                M3ESpring s = M3ESpring.fastSpatial();
                view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(s.getRecommendedDurationMs())
                        .setInterpolator(s)
                        .start();
            }
            return false;
        });
    }

    private static final class ExpandState {
        boolean expanded;
        ValueAnimator anim;

        ExpandState(boolean expanded) {
            this.expanded = expanded;
        }
    }

    private static final java.util.WeakHashMap<View, ExpandState> EXPAND_STATES = new java.util.WeakHashMap<>();

    /**
     * 平滑展开/收起动态子区域（使用 WeakHashMap 保存状态，避免占用 View.setTag()）。
     */
    public static void setExpandableVisibility(View target, boolean expand, boolean animate, Runnable onExpanded) {
        if (target == null) return;
        ViewGroup.LayoutParams rawLp = target.getLayoutParams();
        if (rawLp == null) {
            target.setVisibility(expand ? View.VISIBLE : View.GONE);
            if (expand && onExpanded != null) onExpanded.run();
            return;
        }
        ExpandState state = EXPAND_STATES.get(target);
        if (state == null) {
            state = new ExpandState(target.getVisibility() == View.VISIBLE);
            EXPAND_STATES.put(target, state);
        }

        if (!animate) {
            if (state.anim != null) {
                state.anim.cancel();
                state.anim = null;
            }
            state.expanded = expand;
            rawLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            target.setLayoutParams(rawLp);
            target.setAlpha(1f);
            target.setVisibility(expand ? View.VISIBLE : View.GONE);
            return;
        }

        if (state.expanded == expand && state.anim == null) {
            return;
        }
        if (state.expanded == expand && state.anim != null && state.anim.isRunning()) {
            return;
        }

        if (state.anim != null) {
            state.anim.cancel();
            state.anim = null;
        }
        state.expanded = expand;
        final ExpandState stateRef = state;

        if (expand) {
            int startH = (target.getVisibility() == View.VISIBLE && target.getHeight() > 0)
                    ? target.getHeight() : 0;
            int availW = 0;
            ViewParent p = target.getParent();
            if (p instanceof View) {
                View pv = (View) p;
                availW = pv.getWidth() - pv.getPaddingLeft() - pv.getPaddingRight();
            }
            if (availW <= 0) {
                float d = target.getResources().getDisplayMetrics().density;
                availW = Math.max(1, target.getResources().getDisplayMetrics().widthPixels - Math.round(72f * d));
            }
            target.setVisibility(View.VISIBLE);
            target.measure(
                    View.MeasureSpec.makeMeasureSpec(availW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            final int targetH = target.getMeasuredHeight();
            if (targetH <= 0) {
                rawLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                target.setLayoutParams(rawLp);
                target.setAlpha(1f);
                if (onExpanded != null) onExpanded.run();
                return;
            }
            rawLp.height = Math.max(1, startH);
            target.setAlpha(startH == 0 ? 0f : target.getAlpha());
            target.setLayoutParams(rawLp);

            M3ESpring s = new M3ESpring(0.92f, 480f);
            final ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(s.getRecommendedDurationMs());
            anim.setInterpolator(s);
            stateRef.anim = anim;
            anim.addUpdateListener(a -> {
                if (stateRef.anim != anim) return;
                float f = Math.max(0f, Math.min(1f, (Float) a.getAnimatedValue()));
                ViewGroup.LayoutParams lp = target.getLayoutParams();
                if (lp != null) {
                    lp.height = Math.max(1, Math.round(startH + (targetH - startH) * f));
                    target.setLayoutParams(lp);
                }
                target.setAlpha(Math.min(1f, f * 1.25f));
                target.requestLayout();
            });
            anim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator animation) {
                    if (stateRef.anim != anim) return;
                    stateRef.anim = null;
                    ViewGroup.LayoutParams lp = target.getLayoutParams();
                    if (lp != null) {
                        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                        target.setLayoutParams(lp);
                    }
                    target.setAlpha(1f);
                    target.requestLayout();
                    if (onExpanded != null) onExpanded.run();
                }
            });
            anim.start();
        } else {
            if (target.getVisibility() != View.VISIBLE || target.getHeight() <= 0) {
                target.setVisibility(View.GONE);
                rawLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                target.setLayoutParams(rawLp);
                target.setAlpha(1f);
                return;
            }
            final int startH = target.getHeight();
            final float startA = target.getAlpha();
            final ValueAnimator anim = ValueAnimator.ofFloat(1f, 0f);
            anim.setDuration(220L);
            anim.setInterpolator(M3ESpring.fastEffects());
            stateRef.anim = anim;
            anim.addUpdateListener(a -> {
                if (stateRef.anim != anim) return;
                float f = Math.max(0f, Math.min(1f, (Float) a.getAnimatedValue()));
                ViewGroup.LayoutParams lp = target.getLayoutParams();
                if (lp != null) {
                    lp.height = Math.max(0, Math.round(startH * f));
                    target.setLayoutParams(lp);
                }
                target.setAlpha(startA * f);
                target.requestLayout();
            });
            anim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator animation) {
                    if (stateRef.anim != anim) return;
                    stateRef.anim = null;
                    target.setVisibility(View.GONE);
                    ViewGroup.LayoutParams lp = target.getLayoutParams();
                    if (lp != null) {
                        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                        target.setLayoutParams(lp);
                    }
                    target.setAlpha(1f);
                    target.requestLayout();
                }
            });
            anim.start();
        }
    }

    /** M3 Expressive 药丸按钮：无阴影，全圆角，弹簧按压反馈。 */
    public static void styleTonalPillButton(Button btn, int bgColor, int textColor, float radiusPx) {
        btn.setAllCaps(false);
        btn.setTextColor(textColor);
        btn.setStateListAnimator(null);
        btn.setElevation(0f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(radiusPx);
        btn.setBackground(bg);
        attachSpringPress(btn, 0.94f);
    }

    /** M3 Expressive 分段连接按钮（选中态全圆角 primary 胶囊，未选中态中性色阶 + 内侧小圆角）。 */
    public static void styleSegmentedButton(Button btn, boolean selected, boolean isLeft,
                                            int accent, int onAccent, int surfaceHigh, int textPrimary,
                                            float outerR, float innerR) {
        btn.setAllCaps(false);
        btn.setStateListAnimator(null);
        btn.setElevation(0f);
        btn.setAlpha(1f);

        GradientDrawable bg = new GradientDrawable();
        if (selected) {
            bg.setColor(accent);
            bg.setCornerRadius(outerR);
            btn.setTextColor(onAccent);
        } else {
            bg.setColor(surfaceHigh);
            float[] radii = isLeft
                    ? new float[]{outerR, outerR, innerR, innerR, innerR, innerR, outerR, outerR}
                    : new float[]{innerR, innerR, outerR, outerR, outerR, outerR, innerR, innerR};
            bg.setCornerRadii(radii);
            btn.setTextColor(textPrimary);
        }
        btn.setBackground(bg);
    }

    /**
     * Material 3 Expressive 开关：
     * - 52dp x 32dp 药丸轨道
     * - 关闭态：surfaceContainerHighest 底轨 + 2dp outline 描边 + 20dp outline 手柄 + 细线 × (1.6dp)
     * - 开启态：primary 实心轨道 + 24dp onPrimary 手柄 + primary 圆头对勾 ✓ (1.9dp)
     * - 切换时由 M3ESpring.fastSpatial() 驱动手柄位置与尺寸弹簧过渡
     */
    public static final class M3ESwitch extends View {

        public interface OnCheckedChangeListener {
            void onCheckedChanged(M3ESwitch view, boolean isChecked);
        }

        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private final Path checkPath = new Path();
        private final ArgbEvaluator colorEval = new ArgbEvaluator();

        private final int colorAccent;
        private final int colorOnAccent;
        private final int colorTrackOff;
        private final int colorOutline;

        private boolean checked = false;
        private float animProgress = 0f;
        private float pressExpand = 0f;
        private ValueAnimator toggleAnim;
        private ValueAnimator pressAnim;
        private OnCheckedChangeListener listener;
        private final float touchSlop;
        private float downX;
        private float downY;
        private boolean movedOut;

        public M3ESwitch(Context context, int accent, int onAccent, int trackOff, int outline) {
            super(context);
            this.colorAccent = accent;
            this.colorOnAccent = onAccent;
            this.colorTrackOff = trackOff;
            this.colorOutline = outline;
            this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

            trackPaint.setStyle(Paint.Style.FILL);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(dpf(2f));
            thumbPaint.setStyle(Paint.Style.FILL);

            crossPaint.setStyle(Paint.Style.STROKE);
            crossPaint.setStrokeWidth(dpf(1.6f));
            crossPaint.setStrokeCap(Paint.Cap.ROUND);

            checkPaint.setStyle(Paint.Style.STROKE);
            checkPaint.setStrokeWidth(dpf(1.9f));
            checkPaint.setStrokeCap(Paint.Cap.ROUND);
            checkPaint.setStrokeJoin(Paint.Join.ROUND);

            setClickable(true);
            setFocusable(true);
        }

        public boolean isChecked() {
            return checked;
        }

        public void setOnCheckedChangeListener(OnCheckedChangeListener l) {
            this.listener = l;
        }

        public void setChecked(boolean isChecked) {
            setChecked(isChecked, false, false);
        }

        public void setChecked(boolean isChecked, boolean animate, boolean notifyListener) {
            boolean changed = (this.checked != isChecked);
            this.checked = isChecked;
            if (toggleAnim != null) {
                toggleAnim.cancel();
            }
            float target = isChecked ? 1f : 0f;
            if (animate) {
                M3ESpring s = M3ESpring.fastSpatial();
                toggleAnim = ValueAnimator.ofFloat(animProgress, target);
                toggleAnim.setDuration(s.getRecommendedDurationMs());
                toggleAnim.setInterpolator(s);
                toggleAnim.addUpdateListener(a -> {
                    animProgress = (Float) a.getAnimatedValue();
                    invalidate();
                });
                toggleAnim.start();
            } else {
                animProgress = target;
                invalidate();
            }
            if (changed && notifyListener && listener != null) {
                listener.onCheckedChanged(this, isChecked);
            }
        }

        public void toggleAnimated() {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            setChecked(!checked, true, true);
        }

        private void animatePress(float target) {
            if (pressAnim != null) pressAnim.cancel();
            M3ESpring s = target > 0.5f ? M3ESpring.fastEffects() : M3ESpring.fastSpatial();
            pressAnim = ValueAnimator.ofFloat(pressExpand, target);
            pressAnim.setDuration(target > 0.5f ? 95L : s.getRecommendedDurationMs());
            pressAnim.setInterpolator(s);
            pressAnim.addUpdateListener(a -> {
                pressExpand = (Float) a.getAnimatedValue();
                invalidate();
            });
            pressAnim.start();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!isEnabled()) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                movedOut = false;
                animatePress(1f);
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (Math.abs(event.getY() - downY) > touchSlop) {
                    movedOut = true;
                    animatePress(0f);
                }
                return true;
            } else if (action == MotionEvent.ACTION_UP) {
                animatePress(0f);
                if (!movedOut
                        && Math.abs(event.getX() - downX) <= touchSlop * 2f
                        && Math.abs(event.getY() - downY) <= touchSlop
                        && event.getX() >= -dpf(8) && event.getX() <= getWidth() + dpf(8)
                        && event.getY() >= -dpf(8) && event.getY() <= getHeight() + dpf(8)) {
                    toggleAnimated();
                }
                return true;
            } else if (action == MotionEvent.ACTION_CANCEL) {
                movedOut = true;
                animatePress(0f);
                return true;
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(Math.round(dpf(52f)), Math.round(dpf(32f)));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float r = h * 0.5f;
            float clampedP = Math.max(0f, Math.min(1f, animProgress));

            // 1. 轨道背景：surfaceContainerHighest → primary
            int trackCol = (Integer) colorEval.evaluate(clampedP, colorTrackOff, colorAccent);
            trackPaint.setColor(trackCol);
            trackRect.set(0f, 0f, w, h);
            canvas.drawRoundRect(trackRect, r, r, trackPaint);

            // 2. 关闭态 2dp outline 描边（开启时渐隐）
            if (clampedP < 0.99f) {
                float halfStroke = borderPaint.getStrokeWidth() * 0.5f;
                int borderAlpha = Math.round(255f * (1f - clampedP));
                borderPaint.setColor((colorOutline & 0x00FFFFFF) | (borderAlpha << 24));
                trackRect.set(halfStroke, halfStroke, w - halfStroke, h - halfStroke);
                canvas.drawRoundRect(trackRect, r - halfStroke, r - halfStroke, borderPaint);
            }

            // 3. 手柄尺寸弹簧生长：20dp (r=10dp) → 24dp (r=12dp)，按压时再胀大 +2dp
            float baseThumbR = dpf(10f) + dpf(2f) * Math.max(0f, animProgress);
            float thumbR = Math.min(h * 0.5f - dpf(1f), baseThumbR + dpf(2f) * Math.max(0f, pressExpand));
            float startCx = r;
            float endCx = w - r;
            float rawCx = startCx + (endCx - startCx) * animProgress;
            float cx = Math.max(thumbR + dpf(2f), Math.min(w - thumbR - dpf(2f), rawCx));
            float cy = h * 0.5f;

            int thumbCol = (Integer) colorEval.evaluate(clampedP, colorOutline, colorOnAccent);
            thumbPaint.setColor(thumbCol);
            canvas.drawCircle(cx, cy, thumbR, thumbPaint);

            // 4a. 关闭态手柄内嵌细线 ×
            if (clampedP < 0.58f) {
                float crossFrac = Math.max(0f, Math.min(1f, (0.58f - clampedP) / 0.58f));
                int crossAlpha = Math.round(255f * crossFrac);
                crossPaint.setColor((colorTrackOff & 0x00FFFFFF) | (crossAlpha << 24));
                float s = dpf(3.4f) * (0.65f + 0.35f * crossFrac);
                canvas.drawLine(cx - s, cy - s, cx + s, cy + s, crossPaint);
                canvas.drawLine(cx + s, cy - s, cx - s, cy + s, crossPaint);
            }

            // 4b. 开启态手柄内嵌圆头对勾 ✓
            if (clampedP > 0.36f) {
                float checkFrac = Math.max(0f, Math.min(1f, (clampedP - 0.36f) / 0.64f));
                int checkAlpha = Math.round(255f * checkFrac);
                checkPaint.setColor((colorAccent & 0x00FFFFFF) | (checkAlpha << 24));
                float s = dpf(4.8f) * (0.65f + 0.35f * checkFrac);
                checkPath.reset();
                checkPath.moveTo(cx - s * 0.85f, cy + s * 0.05f);
                checkPath.lineTo(cx - s * 0.18f, cy + s * 0.72f);
                checkPath.lineTo(cx + s * 0.92f, cy - s * 0.62f);
                canvas.drawPath(checkPath, checkPaint);
            }
        }

        private float dpf(float dp) {
            return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
                    getResources().getDisplayMetrics());
        }
    }

    /**
     * Material 3 Expressive 粗轨滑块：
     * - 16dp 高度粗药丸轨道（左侧 primary 激活轨 + 右侧 surfaceContainerHighest 未激活轨 + 4dp 末端圆点）
     * - 4dp x 44dp 竖条药丸手柄，拖动时弹性微缩至 2dp 宽，松手经 M3ESpring.fastSpatial() 回弹
     */
    public static final class M3ESlider extends View {

        public interface OnChangeListener {
            void onProgressChanged(M3ESlider slider, int progress, boolean fromUser);
            void onStopTrackingTouch(M3ESlider slider);
        }

        private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint inactivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        private int max = 100;
        private int progress = 0;
        private float visualFrac = 0f;
        private float dragAnim = 0f;
        private boolean isDragging = false;
        private boolean scrollRejected = false;
        private float downX = 0f;
        private float downY = 0f;
        private final float touchSlop;
        private ValueAnimator fracAnimator;
        private ValueAnimator dragAnimator;
        private OnChangeListener listener;

        public M3ESlider(Context context, int accent, int inactiveTrack) {
            super(context);
            this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            activePaint.setStyle(Paint.Style.FILL);
            activePaint.setColor(accent);
            inactivePaint.setStyle(Paint.Style.FILL);
            inactivePaint.setColor(inactiveTrack);
            handlePaint.setStyle(Paint.Style.FILL);
            handlePaint.setColor(accent);
        }

        public void setMax(int max) {
            this.max = Math.max(1, max);
            if (this.progress > this.max) this.progress = this.max;
            this.visualFrac = (float) this.progress / this.max;
            invalidate();
        }

        public int getMax() {
            return max;
        }

        public int getProgress() {
            return progress;
        }

        public void setProgress(int value) {
            int clamped = Math.max(0, Math.min(max, value));
            this.progress = clamped;
            if (fracAnimator != null) fracAnimator.cancel();
            this.visualFrac = (float) clamped / max;
            invalidate();
        }

        public void setOnChangeListener(OnChangeListener l) {
            this.listener = l;
        }

        private void animateDragState(float target) {
            if (dragAnimator != null) dragAnimator.cancel();
            M3ESpring s = target > 0.5f ? M3ESpring.fastEffects() : M3ESpring.fastSpatial();
            dragAnimator = ValueAnimator.ofFloat(dragAnim, target);
            dragAnimator.setDuration(target > 0.5f ? 105L : s.getRecommendedDurationMs());
            dragAnimator.setInterpolator(s);
            dragAnimator.addUpdateListener(a -> {
                dragAnim = (Float) a.getAnimatedValue();
                invalidate();
            });
            dragAnimator.start();
        }

        private void animateVisualTo(float targetFrac) {
            if (fracAnimator != null) fracAnimator.cancel();
            M3ESpring s = M3ESpring.fastSpatial();
            fracAnimator = ValueAnimator.ofFloat(visualFrac, targetFrac);
            fracAnimator.setDuration(s.getRecommendedDurationMs());
            fracAnimator.setInterpolator(s);
            fracAnimator.addUpdateListener(a -> {
                visualFrac = Math.max(0f, Math.min(1f, (Float) a.getAnimatedValue()));
                invalidate();
            });
            fracAnimator.start();
        }

        private void updateFromTouchX(float x, boolean animateJump) {
            float pad = dpf(8f);
            float usable = Math.max(1f, getWidth() - pad * 2f);
            float frac = Math.max(0f, Math.min(1f, (x - pad) / usable));
            int next = Math.round(frac * max);
            float snappedFrac = (float) next / max;
            if (animateJump) {
                animateVisualTo(snappedFrac);
            } else {
                if (fracAnimator != null) fracAnimator.cancel();
                visualFrac = frac;
                invalidate();
            }
            if (next != progress) {
                progress = next;
                if (listener != null) listener.onProgressChanged(this, progress, true);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!isEnabled()) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                isDragging = false;
                scrollRejected = false;
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (scrollRejected) return false;
                float dx = Math.abs(event.getX() - downX);
                float dy = Math.abs(event.getY() - downY);
                if (!isDragging) {
                    if (dy > touchSlop && dy > dx * 1.05f) {
                        scrollRejected = true;
                        ViewParent p = getParent();
                        if (p != null) p.requestDisallowInterceptTouchEvent(false);
                        return false;
                    }
                    if (dx > touchSlop && dx > dy * 1.25f) {
                        isDragging = true;
                        ViewParent p = getParent();
                        if (p != null) p.requestDisallowInterceptTouchEvent(true);
                        animateDragState(1f);
                        updateFromTouchX(event.getX(), false);
                    }
                } else {
                    updateFromTouchX(event.getX(), false);
                }
                return true;
            } else if (action == MotionEvent.ACTION_UP) {
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(false);
                if (isDragging) {
                    isDragging = false;
                    animateDragState(0f);
                    animateVisualTo((float) progress / max);
                    if (listener != null) listener.onStopTrackingTouch(this);
                } else if (!scrollRejected) {
                    float dx = Math.abs(event.getX() - downX);
                    float dy = Math.abs(event.getY() - downY);
                    if (dx <= touchSlop && dy <= touchSlop) {
                        updateFromTouchX(event.getX(), true);
                        if (listener != null) listener.onStopTrackingTouch(this);
                    }
                }
                scrollRejected = false;
                return true;
            } else if (action == MotionEvent.ACTION_CANCEL) {
                if (isDragging) {
                    isDragging = false;
                    animateDragState(0f);
                    animateVisualTo((float) progress / max);
                    if (listener != null) listener.onStopTrackingTouch(this);
                }
                scrollRejected = false;
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(false);
                return true;
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(w, Math.round(dpf(48f)));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float cy = h * 0.5f;
            float pad = dpf(8f);
            float trackH = dpf(16f);
            float trackR = trackH * 0.5f;
            float innerR = dpf(2.5f);
            float gap = dpf(6f);

            // 静止 4dp x 44dp；拖动时宽度弹性缩至 2dp 并保持松手弹簧回弹
            float handleW = Math.max(dpf(2f), dpf(4f) - dpf(2f) * dragAnim);
            float handleH = dpf(44f);
            float handleX = pad + (w - pad * 2f) * Math.max(0f, Math.min(1f, visualFrac));

            // 1. 左侧激活轨道
            float leftEnd = handleX - handleW * 0.5f - gap;
            if (leftEnd > pad + dpf(2f)) {
                rect.set(pad, cy - trackR, leftEnd, cy + trackR);
                canvas.drawRoundRect(rect, trackR, trackR, activePaint);
                if (leftEnd - pad > trackR * 1.5f) {
                    rect.set(leftEnd - trackR, cy - trackR, leftEnd, cy + trackR);
                    canvas.drawRoundRect(rect, innerR, innerR, activePaint);
                }
            }

            // 2. 右侧未激活轨道
            float rightStart = handleX + handleW * 0.5f + gap;
            float rightEnd = w - pad;
            if (rightEnd > rightStart + dpf(2f)) {
                rect.set(rightStart, cy - trackR, rightEnd, cy + trackR);
                canvas.drawRoundRect(rect, trackR, trackR, inactivePaint);
                if (rightEnd - rightStart > trackR * 1.5f) {
                    rect.set(rightStart, cy - trackR, rightStart + trackR, cy + trackR);
                    canvas.drawRoundRect(rect, innerR, innerR, inactivePaint);
                }
                // 末端 4dp 止点小圆点
                if (rightEnd - rightStart > dpf(14f)) {
                    canvas.drawCircle(rightEnd - dpf(7f), cy, dpf(2f), activePaint);
                }
            }

            // 3. 中间竖条药丸手柄
            rect.set(handleX - handleW * 0.5f, cy - handleH * 0.5f,
                    handleX + handleW * 0.5f, cy + handleH * 0.5f);
            canvas.drawRoundRect(rect, handleW * 0.5f, handleW * 0.5f, handlePaint);
        }

        private float dpf(float dp) {
            return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
                    getResources().getDisplayMetrics());
        }
    }

    /**
     * 统一 Material 3 Expressive 原生语义色阶（API 34+ 直读系统语义资源，API 31–33 精确 tonal 回退）。
     */
    public static final class M3ETheme {
        public final boolean isDark;
        public final int surface;
        public final int surfaceContainerLow;
        public final int surfaceContainer;
        public final int surfaceContainerHigh;
        public final int surfaceContainerHighest;
        public final int primary;
        public final int onPrimary;
        public final int primaryContainer;
        public final int onPrimaryContainer;
        public final int secondaryContainer;
        public final int onSecondaryContainer;
        public final int errorContainer;
        public final int onErrorContainer;
        public final int onSurface;
        public final int onSurfaceVariant;
        public final int outline;
        public final int outlineVariant;
        public final int divider;

        private static volatile Typeface cachedGoogleSansFlex = null;
        private static volatile boolean googleSansProbed = false;

        private M3ETheme(Context ctx) {
            int uiMode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            this.isDark = (uiMode == Configuration.UI_MODE_NIGHT_YES);
            if (isDark) {
                int n900 = lookupColorChain(ctx, Color.parseColor("#1B1B1F"), "system_neutral1_900");
                int n800 = lookupColorChain(ctx, Color.parseColor("#2E3036"), "system_neutral1_800");
                int fallbackSurf = blendColor(n900, Color.BLACK, 0.38f);
                int fallbackLow = lookupColorChain(ctx, Color.parseColor("#191C20"), "system_neutral1_900");
                int fallbackCont = blendColor(fallbackLow, n800, 0.22f);
                int fallbackHigh = blendColor(fallbackLow, n800, 0.55f);
                int fallbackHighest = lookupColorChain(ctx, Color.parseColor("#33353A"), "system_neutral1_800");

                surface = lookupColorChain(ctx, fallbackSurf, "system_surface_dark");
                surfaceContainerLow = lookupColorChain(ctx, fallbackLow, "system_surface_container_low_dark");
                surfaceContainer = lookupColorChain(ctx, fallbackCont, "system_surface_container_dark");
                surfaceContainerHigh = lookupColorChain(ctx, fallbackHigh, "system_surface_container_high_dark");
                surfaceContainerHighest = lookupColorChain(ctx, fallbackHighest, "system_surface_container_highest_dark");

                primary = lookupColorChain(ctx, Color.parseColor("#A8C7FA"), "system_primary_dark", "system_accent1_200");
                onPrimary = lookupColorChain(ctx, Color.parseColor("#062E6F"), "system_on_primary_dark", "system_accent1_800");
                primaryContainer = lookupColorChain(ctx, Color.parseColor("#0842A0"), "system_primary_container_dark", "system_accent1_700");
                onPrimaryContainer = lookupColorChain(ctx, Color.parseColor("#D3E3FD"), "system_on_primary_container_dark", "system_accent1_100");
                secondaryContainer = lookupColorChain(ctx, Color.parseColor("#334459"), "system_secondary_container_dark", "system_accent2_700");
                onSecondaryContainer = lookupColorChain(ctx, Color.parseColor("#D6E3F7"), "system_on_secondary_container_dark", "system_accent2_100");
                errorContainer = lookupColorChain(ctx, Color.parseColor("#5C1916"), "system_error_container_dark");
                onErrorContainer = lookupColorChain(ctx, Color.parseColor("#FFDAD6"), "system_on_error_container_dark");
                onSurface = lookupColorChain(ctx, Color.parseColor("#E3E2E6"), "system_on_surface_dark", "system_neutral1_100");
                onSurfaceVariant = lookupColorChain(ctx, Color.parseColor("#C4C6D0"), "system_on_surface_variant_dark", "system_neutral2_200");
                outline = lookupColorChain(ctx, Color.parseColor("#8E9099"), "system_outline_dark", "system_neutral2_400");
                outlineVariant = lookupColorChain(ctx, Color.parseColor("#44474F"), "system_outline_variant_dark", "system_neutral2_700");
                divider = withAlpha(outlineVariant, 0.36f);
            } else {
                surface = lookupColorChain(ctx, Color.parseColor("#F9F9FF"), "system_surface_light", "system_neutral1_10");
                surfaceContainerLow = lookupColorChain(ctx, Color.parseColor("#F3F3FA"), "system_surface_container_low_light", "system_neutral1_50");
                surfaceContainer = lookupColorChain(ctx, Color.parseColor("#EDEDF4"), "system_surface_container_light");
                surfaceContainerHigh = lookupColorChain(ctx, Color.parseColor("#E7E8EE"), "system_surface_container_high_light", "system_neutral1_100");
                surfaceContainerHighest = lookupColorChain(ctx, Color.parseColor("#E2E2E9"), "system_surface_container_highest_light");

                primary = lookupColorChain(ctx, Color.parseColor("#415F91"), "system_primary_light", "system_accent1_600");
                onPrimary = lookupColorChain(ctx, Color.WHITE, "system_on_primary_light");
                primaryContainer = lookupColorChain(ctx, Color.parseColor("#D6E3FF"), "system_primary_container_light", "system_accent1_100");
                onPrimaryContainer = lookupColorChain(ctx, Color.parseColor("#001B3E"), "system_on_primary_container_light", "system_accent1_900");
                secondaryContainer = lookupColorChain(ctx, Color.parseColor("#DAE2F9"), "system_secondary_container_light", "system_accent2_100");
                onSecondaryContainer = lookupColorChain(ctx, Color.parseColor("#131C2B"), "system_on_secondary_container_light", "system_accent2_900");
                errorContainer = lookupColorChain(ctx, Color.parseColor("#FFDAD6"), "system_error_container_light");
                onErrorContainer = lookupColorChain(ctx, Color.parseColor("#410002"), "system_on_error_container_light");
                onSurface = lookupColorChain(ctx, Color.parseColor("#191C20"), "system_on_surface_light", "system_neutral1_900");
                onSurfaceVariant = lookupColorChain(ctx, Color.parseColor("#44474E"), "system_on_surface_variant_light", "system_neutral2_700");
                outline = lookupColorChain(ctx, Color.parseColor("#74777F"), "system_outline_light", "system_neutral2_500");
                outlineVariant = lookupColorChain(ctx, Color.parseColor("#C4C6D0"), "system_outline_variant_light", "system_neutral2_200");
                divider = withAlpha(outlineVariant, 0.45f);
            }
        }

        public static M3ETheme resolve(Context ctx) {
            return new M3ETheme(ctx);
        }

        public static int withAlpha(int color, float alpha) {
            int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
            return (color & 0x00FFFFFF) | (a << 24);
        }

        public static int blendColor(int base, int overlay, float ratio) {
            float t = Math.max(0f, Math.min(1f, ratio));
            float inv = 1f - t;
            int r = Math.round(Color.red(base) * inv + Color.red(overlay) * t);
            int g = Math.round(Color.green(base) * inv + Color.green(overlay) * t);
            int b = Math.round(Color.blue(base) * inv + Color.blue(overlay) * t);
            return Color.rgb(r, g, b);
        }

        private static int lookupColorChain(Context ctx, int fallback, String... names) {
            Resources res = ctx.getResources();
            for (String name : names) {
                try {
                    int id = res.getIdentifier(name, "color", "android");
                    if (id != 0) {
                        return res.getColor(id, ctx.getTheme());
                    }
                } catch (Throwable ignored) {}
            }
            return fallback;
        }

        public static void applyEdgeToEdge(Activity activity, boolean dark) {
            applyWindowEdgeToEdge(activity.getWindow(), dark);
        }

        @SuppressWarnings("deprecation")
        public static void applyWindowEdgeToEdge(Window w, boolean dark) {
            if (w == null) return;
            try {
                w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                        | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
                w.setDecorFitsSystemWindows(false);
                w.setStatusBarColor(Color.TRANSPARENT);
                w.setNavigationBarColor(Color.TRANSPARENT);
                if (Build.VERSION.SDK_INT >= 29) {
                    w.setNavigationBarContrastEnforced(false);
                    w.setStatusBarContrastEnforced(false);
                }
                Runnable applyAppearance = () -> {
                    try {
                        WindowInsetsController ctrl = w.getInsetsController();
                        if (ctrl != null) {
                            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                            ctrl.setSystemBarsAppearance(dark ? 0 : mask, mask);
                        }
                        View decor = w.getDecorView();
                        if (decor != null) {
                            int flags = decor.getSystemUiVisibility();
                            int lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                                    | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                            if (dark) {
                                flags &= ~lightFlags;
                            } else {
                                flags |= lightFlags;
                            }
                            decor.setSystemUiVisibility(flags);
                        }
                    } catch (Throwable ignored) {}
                };
                applyAppearance.run();
                View decor = w.getDecorView();
                if (decor != null) {
                    decor.post(applyAppearance);
                }
            } catch (Throwable ignored) {}
        }

        private static Typeface resolveBaseTypeface() {
            if (!googleSansProbed) {
                googleSansProbed = true;
                try {
                    Typeface gsf = Typeface.create("google-sans-flex", Typeface.NORMAL);
                    if (gsf != null && !gsf.equals(Typeface.DEFAULT)) {
                        cachedGoogleSansFlex = gsf;
                    }
                } catch (Throwable ignored) {
                    cachedGoogleSansFlex = null;
                }
            }
            return cachedGoogleSansFlex != null ? cachedGoogleSansFlex : Typeface.DEFAULT;
        }

        /** Google Sans Flex 圆角排版（仅设 'ROND' 100，严禁硬编码 wght 轴）。 */
        public static void applyExpressiveTypeface(TextView tv, int weight, boolean roundedAxis, boolean tabularNums) {
            if (tv == null) return;
            Typeface base = resolveBaseTypeface();
            int safeWeight = Math.max(400, Math.min(700, weight));
            if (Build.VERSION.SDK_INT >= 28) {
                tv.setTypeface(Typeface.create(base, safeWeight, false));
            } else {
                tv.setTypeface(Typeface.create(base, safeWeight >= 600 ? Typeface.BOLD : Typeface.NORMAL));
            }
            tv.getPaint().setFakeBoldText(false);
            if (roundedAxis && Build.VERSION.SDK_INT >= 26 && cachedGoogleSansFlex != null) {
                try {
                    tv.setFontVariationSettings("'ROND' 100");
                } catch (Throwable ignored) {}
            }
            if (tabularNums) {
                tv.setFontFeatureSettings("tnum");
            }
        }

        /** 创建全局无描边大圆角容器背景。 */
        public static GradientDrawable createNoStrokeCardBg(int color, float radiusPx) {
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.RECTANGLE);
            gd.setColor(color);
            gd.setCornerRadius(radiusPx);
            return gd;
        }

        /** 无边框 16dp 圆角填充输入框样式。 */
        public static void styleFilledInput(EditText input, M3ETheme theme, float density) {
            input.setBackground(createNoStrokeCardBg(theme.surfaceContainer, 16f * density));
            input.setTextColor(theme.onSurface);
            input.setHintTextColor(theme.onSurfaceVariant);
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            input.setFontFeatureSettings("tnum");
            int hp = Math.round(14f * density);
            int vp = Math.round(12f * density);
            input.setPadding(hp, vp, hp, vp);
        }
    }

    /**
     * 底部渐隐护垫（Bottom Scrim）：
     * 从底端 surface（96% alpha）向顶端非线性 cubic ease-out 平滑渐隐至全透明，避免内容与悬浮底栏混杂。
     */
    public static final class BottomScrimView extends View {
        private static final int STOPS = 10;
        private final int surfaceColor;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int lastHeight = -1;

        public BottomScrimView(Context context, int surfaceColor) {
            super(context);
            this.surfaceColor = surfaceColor;
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (h != lastHeight) {
                lastHeight = h;
                int rgb = surfaceColor & 0x00FFFFFF;
                int[] cols = new int[STOPS];
                float[] pos = new float[STOPS];
                for (int i = 0; i < STOPS; i++) {
                    float t = (float) i / (STOPS - 1);
                    // 顶端(t=0)透明 -> 底端(t=1) 96% surface
                    float alpha = 0.96f * t * t * t;
                    if (i == 0) alpha = 0f;
                    cols[i] = (Math.round(255f * alpha) << 24) | rgb;
                    pos[i] = t;
                }
                paint.setShader(new LinearGradient(0f, 0f, 0f, h, cols, pos, Shader.TileMode.CLAMP));
            }
            canvas.drawRect(0f, 0f, w, h, paint);
        }
    }

    /** 纯 Canvas 抗锯齿矢量图标组件，零外部图片资源依赖。 */
    public static final class VectorIconView extends View {
        public static final int ICON_APPEARANCE = 1;
        public static final int ICON_CONTENT = 2;
        public static final int ICON_MORE = 3;
        public static final int ICON_REFRESH = 4;
        public static final int ICON_BACK = 5;
        public static final int ICON_CHEVRON = 6;
        public static final int ICON_ARROW_UP = 7;
        public static final int ICON_ARROW_DOWN = 8;
        public static final int ICON_INTERACT = 9;
        public static final int ICON_THEME_SUN = 10;
        public static final int ICON_THEME_MOON = 11;

        private final int iconType;
        private int tintColor;
        private boolean filled;
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();

        public VectorIconView(Context context, int iconType, int tintColor) {
            super(context);
            this.iconType = iconType;
            this.tintColor = tintColor;
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            fillPaint.setStyle(Paint.Style.FILL);
        }

        public void setTint(int color) {
            if (this.tintColor == color) return;
            this.tintColor = color;
            invalidate();
        }

        public void setFilled(boolean filled) {
            if (this.filled == filled) return;
            this.filled = filled;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float s = Math.min(w, h);
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            // 适度加粗线宽提升未选中态清晰辨识度
            float sw = Math.max(1.8f, s * 0.105f);
            strokePaint.setStrokeWidth(sw);
            strokePaint.setColor(tintColor);
            fillPaint.setColor(tintColor);

            switch (iconType) {
                case ICON_APPEARANCE: {
                    float hw = s * 0.42f;
                    float hh = s * 0.25f;
                    rect.set(cx - hw, cy - hh, cx + hw, cy + hh);
                    if (filled) {
                        fillPaint.setAlpha(46);
                        canvas.drawRoundRect(rect, hh, hh, fillPaint);
                        fillPaint.setAlpha(255);
                    }
                    canvas.drawRoundRect(rect, hh, hh, strokePaint);
                    canvas.drawCircle(cx - s * 0.15f, cy, s * 0.095f, fillPaint);
                    canvas.drawLine(cx + s * 0.03f, cy, cx + s * 0.22f, cy, strokePaint);
                    break;
                }
                case ICON_CONTENT: {
                    float box = s * 0.30f;
                    float gap = s * 0.06f;
                    float r = s * 0.08f;
                    rect.set(cx - gap - box, cy - gap - box, cx - gap, cy - gap);
                    if (filled) canvas.drawRoundRect(rect, r, r, fillPaint);
                    else canvas.drawRoundRect(rect, r, r, strokePaint);

                    rect.set(cx + gap, cy - gap - box, cx + gap + box, cy - gap);
                    canvas.drawRoundRect(rect, r, r, strokePaint);

                    rect.set(cx - gap - box, cy + gap, cx - gap, cy + gap + box);
                    canvas.drawRoundRect(rect, r, r, strokePaint);

                    rect.set(cx + gap, cy + gap, cx + gap + box, cy + gap + box);
                    if (filled) canvas.drawRoundRect(rect, r, r, fillPaint);
                    else canvas.drawRoundRect(rect, r, r, strokePaint);
                    break;
                }
                case ICON_MORE: {
                    float x1 = cx - s * 0.34f;
                    float x2 = cx + s * 0.34f;
                    float dy = s * 0.25f;
                    float dr = s * (filled ? 0.11f : 0.095f);
                    float[] ys = new float[]{cy - dy, cy, cy + dy};
                    float[] knobs = new float[]{cx - s * 0.12f, cx + s * 0.14f, cx - s * 0.04f};
                    for (int i = 0; i < 3; i++) {
                        canvas.drawLine(x1, ys[i], x2, ys[i], strokePaint);
                        canvas.drawCircle(knobs[i], ys[i], dr, fillPaint);
                    }
                    break;
                }
                case ICON_REFRESH: {
                    float r = s * 0.34f;
                    rect.set(cx - r, cy - r, cx + r, cy + r);
                    canvas.drawArc(rect, -35f, 290f, false, strokePaint);
                    double rad = Math.toRadians(-35f);
                    float ax = cx + (float) (r * Math.cos(rad));
                    float ay = cy + (float) (r * Math.sin(rad));
                    float ah = s * 0.145f;
                    path.reset();
                    path.moveTo(ax - ah * 0.12f, ay - ah * 0.98f);
                    path.lineTo(ax + ah * 0.06f, ay + ah * 0.10f);
                    path.lineTo(ax - ah * 0.98f, ay + ah * 0.08f);
                    canvas.drawPath(path, strokePaint);
                    break;
                }
                case ICON_BACK: {
                    float hw = s * 0.26f;
                    float hh = s * 0.26f;
                    canvas.drawLine(cx - hw, cy, cx + hw, cy, strokePaint);
                    path.reset();
                    path.moveTo(cx - hw + hh * 0.85f, cy - hh);
                    path.lineTo(cx - hw, cy);
                    path.lineTo(cx - hw + hh * 0.85f, cy + hh);
                    canvas.drawPath(path, strokePaint);
                    break;
                }
                case ICON_CHEVRON: {
                    float hw = s * 0.12f;
                    float hh = s * 0.22f;
                    path.reset();
                    path.moveTo(cx - hw, cy - hh);
                    path.lineTo(cx + hw, cy);
                    path.lineTo(cx - hw, cy + hh);
                    canvas.drawPath(path, strokePaint);
                    break;
                }
                case ICON_ARROW_UP: {
                    float hw = s * 0.24f;
                    float hh = s * 0.14f;
                    path.reset();
                    path.moveTo(cx - hw, cy + hh * 0.7f);
                    path.lineTo(cx, cy - hh * 0.9f);
                    path.lineTo(cx + hw, cy + hh * 0.7f);
                    canvas.drawPath(path, strokePaint);
                    break;
                }
                case ICON_ARROW_DOWN: {
                    float hw = s * 0.24f;
                    float hh = s * 0.14f;
                    path.reset();
                    path.moveTo(cx - hw, cy - hh * 0.7f);
                    path.lineTo(cx, cy + hh * 0.9f);
                    path.lineTo(cx + hw, cy - hh * 0.7f);
                    canvas.drawPath(path, strokePaint);
                    break;
                }
                case ICON_INTERACT: {
                    // 交互图标：外层触控涟漪圆环 + 中心触控圆点
                    float outerR = s * 0.36f;
                    if (filled) {
                        fillPaint.setAlpha(46);
                        canvas.drawCircle(cx, cy, outerR, fillPaint);
                        fillPaint.setAlpha(255);
                    }
                    rect.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR);
                    canvas.drawArc(rect, -60f, 220f, false, strokePaint);
                    canvas.drawArc(rect, 195f, 70f, false, strokePaint);
                    canvas.drawCircle(cx, cy, s * (filled ? 0.16f : 0.135f), fillPaint);
                    break;
                }
                case ICON_THEME_SUN: {
                    float r = s * 0.19f;
                    canvas.drawCircle(cx, cy, r, filled ? fillPaint : strokePaint);
                    float r1 = s * 0.30f;
                    float r2 = s * 0.40f;
                    for (int i = 0; i < 8; i++) {
                        double ang = Math.toRadians(i * 45.0);
                        float c = (float) Math.cos(ang);
                        float sn = (float) Math.sin(ang);
                        canvas.drawLine(cx + r1 * c, cy + r1 * sn, cx + r2 * c, cy + r2 * sn, strokePaint);
                    }
                    break;
                }
                case ICON_THEME_MOON: {
                    float r = s * 0.34f;
                    path.reset();
                    rect.set(cx - r, cy - r, cx + r, cy + r);
                    path.arcTo(rect, 35f, 265f, true);
                    float ir = r * 0.80f;
                    float ox = cx + r * 0.34f;
                    float oy = cy - r * 0.22f;
                    rect.set(ox - ir, oy - ir, ox + ir, oy + ir);
                    path.arcTo(rect, -110f, -175f, false);
                    path.close();
                    canvas.drawPath(path, filled ? fillPaint : strokePaint);
                    break;
                }
                default:
                    break;
            }
        }
    }

    /**
     * 底部悬浮胶囊导航栏（Floating Pill Navigation Bar）：
     * - surfaceContainerHigh 容器 + 柔和阴影 + 极细微内边缘光泽感 + 严格轮廓裁剪防越界
     * - 统一滑移的 secondaryContainer 选中药丸指示器（近临界阻尼弹簧 ζ=0.94 + 边界钳位）
     * - 各 Tab 共享最大文本宽度，切换时总宽恒定零跳动
     */
    public static final class FloatingPillNavBar extends LinearLayout {

        public interface OnTabSelectedListener {
            void onTabSelected(int index);
        }

        private static final class TabItemHolder {
            final LinearLayout pill;
            final VectorIconView icon;
            final TextView label;
            final float textOnlyW;
            final float expandedExtraW;
            float progress;

            TabItemHolder(LinearLayout pill, VectorIconView icon, TextView label,
                          float textOnlyW, float expandedExtraW, float initialProgress) {
                this.pill = pill;
                this.icon = icon;
                this.label = label;
                this.textOnlyW = textOnlyW;
                this.expandedExtraW = expandedExtraW;
                this.progress = initialProgress;
            }
        }

        private final M3ETheme theme;
        private final ArgbEvaluator colorEval = new ArgbEvaluator();
        private final List<TabItemHolder> holders = new ArrayList<>();
        private final Paint indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF indicatorRect = new RectF();
        private final RectF sheenRect = new RectF();

        private float indicatorLeft = 0f;
        private float indicatorRight = 0f;
        private boolean indicatorInitialized = false;
        private ValueAnimator navAnim;
        private int selectedIndex = 0;
        private OnTabSelectedListener listener;

        public FloatingPillNavBar(Context context, M3ETheme theme, String[] labels, int[] iconTypes) {
            super(context);
            this.theme = theme;
            setWillNotDraw(false);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setClipChildren(true);
            setClipToPadding(true);

            int pad = dp(6);
            setPadding(pad, pad, pad, pad);

            indicatorPaint.setStyle(Paint.Style.FILL);
            indicatorPaint.setColor(theme.secondaryContainer);

            sheenPaint.setStyle(Paint.Style.STROKE);
            sheenPaint.setStrokeWidth(dpf(0.75f));
            sheenPaint.setColor(theme.isDark ? Color.argb(18, 255, 255, 255) : Color.argb(140, 255, 255, 255));

            setBackground(M3ETheme.createNoStrokeCardBg(theme.surfaceContainerHigh, dp(999)));
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int w = view.getWidth();
                    int h = view.getHeight();
                    if (w > 0 && h > 0) {
                        outline.setRoundRect(0, 0, w, h, h * 0.5f);
                    }
                }
            });
            setClipToOutline(true);
            setElevation(dp(6));
            if (Build.VERSION.SDK_INT >= 28) {
                setOutlineAmbientShadowColor(Color.argb(15, 0, 0, 0));
                setOutlineSpotShadowColor(Color.argb(31, 0, 0, 0));
            }

            int count = Math.min(labels.length, iconTypes.length);
            TextView measureTv = new TextView(context);
            measureTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            M3ETheme.applyExpressiveTypeface(measureTv, 600, true, false);
            float maxLabelW = 0f;
            for (int i = 0; i < count; i++) {
                float w = measureTv.getPaint().measureText(labels[i]);
                if (w > maxLabelW) maxLabelW = w;
            }
            float sharedExtraW = maxLabelW + dp(6);

            for (int i = 0; i < count; i++) {
                final int idx = i;
                boolean isSel = (i == 0);

                LinearLayout pill = new LinearLayout(context);
                pill.setOrientation(HORIZONTAL);
                pill.setGravity(Gravity.CENTER);
                pill.setClickable(true);
                pill.setFocusable(true);
                pill.setContentDescription(labels[i]);

                VectorIconView icon = new VectorIconView(context, iconTypes[i],
                        isSel ? theme.onSecondaryContainer : theme.onSurfaceVariant);
                icon.setFilled(isSel);
                pill.addView(icon, new LinearLayout.LayoutParams(dp(20), dp(20)));

                TextView label = new TextView(context);
                label.setText(labels[i]);
                label.setSingleLine(true);
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                label.setTextColor(theme.onSecondaryContainer);
                M3ETheme.applyExpressiveTypeface(label, 600, true, false);
                label.setAlpha(isSel ? 1f : 0f);
                float measuredTextW = Math.max(maxLabelW, label.getPaint().measureText(labels[i]));

                LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(
                        isSel ? Math.round(measuredTextW) : 0, ViewGroup.LayoutParams.WRAP_CONTENT);
                lblLp.leftMargin = isSel ? dp(6) : 0;
                label.setGravity(Gravity.CENTER);
                pill.addView(label, lblLp);

                TabItemHolder holder = new TabItemHolder(
                        pill, icon, label, measuredTextW, sharedExtraW, isSel ? 1f : 0f);
                holders.add(holder);

                LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                        computePillWidth(holder, isSel ? 1f : 0f), dp(50));
                if (i > 0) pillLp.leftMargin = dp(4);
                addView(pill, pillLp);

                pill.setOnClickListener(v -> {
                    if (selectedIndex == idx) return;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    setSelectedIndex(idx, true);
                    if (listener != null) listener.onTabSelected(idx);
                });
                attachSpringPress(pill, 0.94f);
                applyHolderState(holder, isSel ? 1f : 0f);
            }
        }

        public void setOnTabSelectedListener(OnTabSelectedListener l) {
            this.listener = l;
        }

        public int getSelectedIndex() {
            return selectedIndex;
        }

        private float computeTargetLeft(int index) {
            float x = getPaddingLeft();
            int gap = dp(4);
            for (int i = 0; i < index; i++) {
                float w = computePillWidth(holders.get(i), 0f);
                x += w + gap;
            }
            return x;
        }

        private float computeTargetWidth(int index) {
            return computePillWidth(holders.get(index), 1f);
        }

        private void clampIndicator(float rawL, float rawR) {
            float minL = getPaddingLeft();
            float w = getWidth();
            float maxR = (w > 0f) ? Math.max(minL, w - getPaddingRight()) : Math.max(minL, rawR);
            indicatorLeft = Math.max(minL, Math.min(maxR, rawL));
            indicatorRight = Math.max(indicatorLeft, Math.min(maxR, rawR));
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if ((navAnim == null || !navAnim.isRunning()) && !holders.isEmpty()) {
                float tL = computeTargetLeft(selectedIndex);
                clampIndicator(tL, tL + computeTargetWidth(selectedIndex));
                indicatorInitialized = true;
                invalidate();
            }
        }

        public void setSelectedIndex(int index, boolean animate) {
            if (index < 0 || index >= holders.size()) return;
            this.selectedIndex = index;

            if (navAnim != null) {
                navAnim.cancel();
                navAnim = null;
            }

            final float targetLeft = computeTargetLeft(index);
            final float targetRight = targetLeft + computeTargetWidth(index);
            final int n = holders.size();
            final float[] startProgress = new float[n];
            final float[] targetProgress = new float[n];
            for (int i = 0; i < n; i++) {
                startProgress[i] = holders.get(i).progress;
                targetProgress[i] = (i == index) ? 1f : 0f;
            }

            if (!animate || !indicatorInitialized) {
                for (int i = 0; i < n; i++) {
                    holders.get(i).progress = targetProgress[i];
                    applyHolderState(holders.get(i), targetProgress[i]);
                }
                clampIndicator(targetLeft, targetRight);
                indicatorInitialized = true;
                invalidate();
                return;
            }

            final float startL = indicatorLeft;
            final float startR = indicatorRight;
            // 近临界阻尼（ζ=0.94 >= 0.92），消除过冲越界
            M3ESpring spring = new M3ESpring(0.94f, 520f);
            navAnim = ValueAnimator.ofFloat(0f, 1f);
            navAnim.setDuration(spring.getRecommendedDurationMs());
            navAnim.setInterpolator(spring);
            navAnim.addUpdateListener(anim -> {
                float f = Math.max(0f, Math.min(1f, (Float) anim.getAnimatedValue()));
                for (int i = 0; i < n; i++) {
                    float p = Math.max(0f, Math.min(1f, startProgress[i] + (targetProgress[i] - startProgress[i]) * f));
                    holders.get(i).progress = p;
                    applyHolderState(holders.get(i), p);
                }
                clampIndicator(startL + (targetLeft - startL) * f, startR + (targetRight - startR) * f);
                invalidate();
            });
            navAnim.start();

            View icon = holders.get(index).icon;
            icon.animate().cancel();
            icon.setScaleX(0.88f);
            icon.setScaleY(0.88f);
            M3ESpring iconSpring = new M3ESpring(0.94f, 640f);
            icon.animate().scaleX(1f).scaleY(1f)
                    .setDuration(iconSpring.getRecommendedDurationMs())
                    .setInterpolator(iconSpring)
                    .start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!indicatorInitialized && !holders.isEmpty()) {
                float tL = computeTargetLeft(selectedIndex);
                clampIndicator(tL, tL + computeTargetWidth(selectedIndex));
                indicatorInitialized = true;
            } else if (indicatorInitialized) {
                clampIndicator(indicatorLeft, indicatorRight);
            }
            if (indicatorRight > indicatorLeft) {
                float top = getPaddingTop();
                float bottom = getHeight() - getPaddingBottom();
                float r = (bottom - top) * 0.5f;
                indicatorRect.set(indicatorLeft, top, indicatorRight, bottom);
                canvas.drawRoundRect(indicatorRect, r, r, indicatorPaint);
            }
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            // 极细微内边缘光泽感（提升悬浮玻璃通透层次，不构成硬描边）
            float half = sheenPaint.getStrokeWidth() * 0.5f;
            float w = getWidth();
            float h = getHeight();
            if (w > 2f && h > 2f) {
                sheenRect.set(half, half, w - half, h - half);
                float r = (h - sheenPaint.getStrokeWidth()) * 0.5f;
                canvas.drawRoundRect(sheenRect, r, r, sheenPaint);
            }
        }

        private int computePillWidth(TabItemHolder h, float rawProgress) {
            float p = Math.max(0f, Math.min(1f, rawProgress));
            float baseW = dp(48);
            float expandedPad = dp(18);
            return Math.round(baseW + (expandedPad + h.expandedExtraW) * p);
        }

        private void applyHolderState(TabItemHolder h, float rawProgress) {
            float clamped = Math.max(0f, Math.min(1f, rawProgress));
            int iconCol = (Integer) colorEval.evaluate(clamped, theme.onSurfaceVariant, theme.onSecondaryContainer);
            h.icon.setTint(iconCol);
            h.icon.setFilled(clamped >= 0.5f);

            ViewGroup.LayoutParams rawLp = h.pill.getLayoutParams();
            if (rawLp instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) rawLp;
                int targetW = computePillWidth(h, clamped);
                if (lp.width != targetW) {
                    lp.width = targetW;
                    h.pill.setLayoutParams(lp);
                }
            }

            ViewGroup.LayoutParams rawLblLp = h.label.getLayoutParams();
            if (rawLblLp instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams lblLp = (LinearLayout.LayoutParams) rawLblLp;
                int w = Math.round(h.textOnlyW * clamped);
                int lm = Math.round(dp(6) * clamped);
                if (lblLp.width != w || lblLp.leftMargin != lm) {
                    lblLp.width = w;
                    lblLp.leftMargin = lm;
                    h.label.setLayoutParams(lblLp);
                }
            }
            h.label.setAlpha(Math.max(0f, Math.min(1f, (clamped - 0.16f) / 0.84f)));
            h.pill.invalidate();
        }

        private int dp(int v) {
            return Math.round(dpf(v));
        }

        private float dpf(float v) {
            return TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
        }
    }

    /**
     * 纯原生手写 MD3E Modal Bottom Sheet：
     * - 顶部 28dp 圆角、surfaceContainerHigh 零描边容器
     * - 顶部 32dp x 4dp 居中拖拽手柄，支持跟手下滑关闭与弹簧复位
     * - 16dp 圆角独立选项行（高亮 secondaryContainer + 自定义矢量单选圆环 / 多选圆角对勾框）
     * - 底部实心 primary 药丸主按钮 + 无底色 primary 文字次按钮
     */
    public static final class M3EBottomSheet {

        public interface OnSingleSelectListener {
            void onSelected(int index);
        }

        public interface OnMultiConfirmListener {
            void onConfirm(boolean[] checked);
        }

        public interface SubtitleFormatter {
            String format(boolean[] checked);
        }

        public static final class Action {
            public final String text;
            public final boolean isPrimary;
            public final boolean isTonal;
            public final boolean dismissOnClick;
            public final Runnable onClick;

            private Action(String text, boolean isPrimary, boolean isTonal, boolean dismissOnClick, Runnable onClick) {
                this.text = text;
                this.isPrimary = isPrimary;
                this.isTonal = isTonal;
                this.dismissOnClick = dismissOnClick;
                this.onClick = onClick;
            }

            public static Action primary(String text, boolean dismissOnClick, Runnable onClick) {
                return new Action(text, true, false, dismissOnClick, onClick);
            }

            public static Action tonal(String text, boolean dismissOnClick, Runnable onClick) {
                return new Action(text, false, true, dismissOnClick, onClick);
            }

            public static Action text(String text, boolean dismissOnClick, Runnable onClick) {
                return new Action(text, false, false, dismissOnClick, onClick);
            }
        }

        /** 自定义矢量单选圆环 / 多选圆角对勾框（完全替代老旧原生 RadioButton/CheckBox）。 */
        public static final class SelectorMarkView extends View {
            private final boolean multiMode;
            private final M3ETheme theme;
            private boolean checked;
            private float animP;
            private ValueAnimator anim;
            private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint pCheck = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path checkPath = new Path();
            private final RectF boxRect = new RectF();
            private final ArgbEvaluator eval = new ArgbEvaluator();

            public SelectorMarkView(Context context, M3ETheme theme, boolean multiMode, boolean initialChecked) {
                super(context);
                this.theme = theme;
                this.multiMode = multiMode;
                this.checked = initialChecked;
                this.animP = initialChecked ? 1f : 0f;
                pFill.setStyle(Paint.Style.FILL);
                pStroke.setStyle(Paint.Style.STROKE);
                pStroke.setStrokeWidth(dpf(2f));
                pCheck.setStyle(Paint.Style.STROKE);
                pCheck.setStrokeWidth(dpf(2.1f));
                pCheck.setStrokeCap(Paint.Cap.ROUND);
                pCheck.setStrokeJoin(Paint.Join.ROUND);
            }

            public void setChecked(boolean next, boolean animate) {
                if (this.checked == next) return;
                this.checked = next;
                if (anim != null) anim.cancel();
                float target = next ? 1f : 0f;
                if (animate) {
                    M3ESpring s = M3ESpring.fastSpatial();
                    anim = ValueAnimator.ofFloat(animP, target);
                    anim.setDuration(s.getRecommendedDurationMs());
                    anim.setInterpolator(s);
                    anim.addUpdateListener(a -> {
                        animP = (Float) a.getAnimatedValue();
                        invalidate();
                    });
                    anim.start();
                } else {
                    animP = target;
                    invalidate();
                }
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int sz = Math.round(dpf(22f));
                setMeasuredDimension(sz, sz);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                float cx = getWidth() * 0.5f;
                float cy = getHeight() * 0.5f;
                float c = Math.max(0f, Math.min(1f, animP));
                if (!multiMode) {
                    // 单选：外环 outline → primary + 内芯圆点弹簧放大
                    float r = dpf(9.5f);
                    pStroke.setColor((Integer) eval.evaluate(c, theme.outline, theme.primary));
                    canvas.drawCircle(cx, cy, r, pStroke);
                    if (c > 0.02f) {
                        pFill.setColor(theme.primary);
                        canvas.drawCircle(cx, cy, dpf(5f) * Math.max(0f, animP), pFill);
                    }
                } else {
                    // 多选：5dp 圆角方框，选中态 primary 填充 + onPrimary 对勾
                    float half = dpf(9.5f);
                    float cr = dpf(5f);
                    boxRect.set(cx - half, cy - half, cx + half, cy + half);
                    if (c > 0.02f) {
                        pFill.setColor(M3ETheme.withAlpha(theme.primary, c));
                        canvas.drawRoundRect(boxRect, cr, cr, pFill);
                    }
                    if (c < 0.99f) {
                        pStroke.setColor(M3ETheme.withAlpha(theme.outline, 1f - c));
                        canvas.drawRoundRect(boxRect, cr, cr, pStroke);
                    }
                    if (c > 0.25f) {
                        float cf = Math.max(0f, Math.min(1f, (c - 0.25f) / 0.75f));
                        pCheck.setColor(M3ETheme.withAlpha(theme.onPrimary, cf));
                        float s = dpf(4.8f) * (0.65f + 0.35f * cf);
                        checkPath.reset();
                        checkPath.moveTo(cx - s * 0.85f, cy + s * 0.05f);
                        checkPath.lineTo(cx - s * 0.15f, cy + s * 0.72f);
                        checkPath.lineTo(cx + s * 0.92f, cy - s * 0.62f);
                        canvas.drawPath(checkPath, pCheck);
                    }
                }
            }

            private float dpf(float v) {
                return TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
            }
        }

        /** 强制保证弹窗横向铺开并在平板上限制最大宽度的宿主容器。 */
        private static final class MaxWidthSheetHost extends FrameLayout {
            private final int maxWidthPx;

            MaxWidthSheetHost(Context context, int maxWidthPx) {
                super(context);
                this.maxWidthPx = maxWidthPx;
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int screenW = getResources().getDisplayMetrics().widthPixels;
                int maxW = Math.min(screenW, maxWidthPx);
                int mode = MeasureSpec.getMode(widthMeasureSpec);
                int size = MeasureSpec.getSize(widthMeasureSpec);
                int targetW = (mode == MeasureSpec.EXACTLY && size > 0) ? Math.min(size, maxW) : maxW;
                super.onMeasure(MeasureSpec.makeMeasureSpec(targetW, MeasureSpec.EXACTLY), heightMeasureSpec);
            }
        }

        private interface SheetDragCallback {
            void onDragStart();
            void onDragMove(float translationY);
            void onDragEnd(boolean isUp);
        }

        /** 中间可滚动区：仅在列表确切到达顶部且明显下拉时才接管为关闭弹窗手势，绝不劫持正常列表滚动。 */
        private static final class SheetScrollView extends ScrollView {
            private int maxHeightPx;
            private final float touchSlop;
            private float downRawX;
            private float downRawY;
            private float dragStartRawY;
            private boolean draggingSheet;
            private boolean lockedToScroll;
            private SheetDragCallback dragCallback;

            SheetScrollView(Context context, int maxHeightPx, SheetDragCallback dragCallback) {
                super(context);
                this.maxHeightPx = Math.max(1, maxHeightPx);
                this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
                this.dragCallback = dragCallback;
            }

            void setDynamicMaxHeight(int maxHeightPx) {
                this.maxHeightPx = Math.max(1, maxHeightPx);
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int hMode = MeasureSpec.getMode(heightMeasureSpec);
                int hSize = MeasureSpec.getSize(heightMeasureSpec);
                int capped = (hMode == MeasureSpec.UNSPECIFIED) ? maxHeightPx : Math.min(hSize, maxHeightPx);
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(capped, MeasureSpec.AT_MOST));
            }

            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                int action = ev.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    downRawX = ev.getRawX();
                    downRawY = ev.getRawY();
                    draggingSheet = false;
                    lockedToScroll = false;
                    return super.dispatchTouchEvent(ev);
                } else if (action == MotionEvent.ACTION_MOVE) {
                    if (draggingSheet) {
                        float ty = Math.max(0f, ev.getRawY() - dragStartRawY);
                        if (dragCallback != null) dragCallback.onDragMove(ty);
                        return true;
                    }
                    float dy = ev.getRawY() - downRawY;
                    float dx = Math.abs(ev.getRawX() - downRawX);
                    if (!lockedToScroll) {
                        if (dy < -touchSlop || (canScrollVertically(-1) && Math.abs(dy) > touchSlop)) {
                            // 向上滚动或尚未滚到顶部时锁定为列表滚动，绝不拦截
                            lockedToScroll = true;
                        } else if (!canScrollVertically(-1) && dy > touchSlop && dy > dx * 1.2f) {
                            draggingSheet = true;
                            dragStartRawY = ev.getRawY();
                            if (dragCallback != null) dragCallback.onDragStart();
                            MotionEvent cancel = MotionEvent.obtain(ev);
                            cancel.setAction(MotionEvent.ACTION_CANCEL);
                            super.dispatchTouchEvent(cancel);
                            cancel.recycle();
                            return true;
                        }
                    }
                    return super.dispatchTouchEvent(ev);
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    if (draggingSheet) {
                        draggingSheet = false;
                        if (dragCallback != null) dragCallback.onDragEnd(action == MotionEvent.ACTION_UP);
                        return true;
                    }
                    lockedToScroll = false;
                    return super.dispatchTouchEvent(ev);
                }
                return super.dispatchTouchEvent(ev);
            }
        }

        /** 三段式固定容器：严格限制总高 ≤ 75% 屏高，先分配固定顶/底高度再把剩余空间交给中间 ScrollView。 */
        private static final class ThreeSectionSheetCard extends LinearLayout {
            private final int maxTotalHeightPx;
            private final int minScrollHeightPx;
            private View fixedTop;
            private SheetScrollView scrollSection;
            private View fixedBottom;

            ThreeSectionSheetCard(Context context, int maxTotalHeightPx) {
                super(context);
                this.maxTotalHeightPx = Math.max(1, maxTotalHeightPx);
                this.minScrollHeightPx = Math.round(TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP, 100f, context.getResources().getDisplayMetrics()));
                setOrientation(VERTICAL);
            }

            void bindSections(View fixedTop, SheetScrollView scrollSection, View fixedBottom) {
                this.fixedTop = fixedTop;
                this.scrollSection = scrollSection;
                this.fixedBottom = fixedBottom;
            }

            private int measureSectionHeightWithMargins(View v, int parentWSpec) {
                if (v == null || v.getVisibility() == View.GONE) return 0;
                int vMargins = 0;
                if (v.getLayoutParams() instanceof MarginLayoutParams) {
                    MarginLayoutParams mlp = (MarginLayoutParams) v.getLayoutParams();
                    vMargins = mlp.topMargin + mlp.bottomMargin;
                }
                measureChildWithMargins(v, parentWSpec, 0, MeasureSpec.makeMeasureSpec(maxTotalHeightPx, MeasureSpec.AT_MOST), 0);
                return v.getMeasuredHeight() + vMargins;
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                if (scrollSection != null) {
                    int topH = measureSectionHeightWithMargins(fixedTop, widthMeasureSpec);
                    int botH = measureSectionHeightWithMargins(fixedBottom, widthMeasureSpec);
                    int availScrollH = Math.max(minScrollHeightPx,
                            maxTotalHeightPx - getPaddingTop() - getPaddingBottom() - topH - botH);
                    scrollSection.setDynamicMaxHeight(availScrollH);
                }
                int hMode = MeasureSpec.getMode(heightMeasureSpec);
                int hSize = MeasureSpec.getSize(heightMeasureSpec);
                int cappedH = (hMode == MeasureSpec.UNSPECIFIED) ? maxTotalHeightPx : Math.min(hSize, maxTotalHeightPx);
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(cappedH, MeasureSpec.AT_MOST));
            }
        }

        /** API 33 预测性返回适配（独立静态类避免低版本类校验失败）。 */
        private static final class BackCallbackApi33 {
            private final android.window.OnBackInvokedDispatcher dispatcher;
            private final android.window.OnBackInvokedCallback callback;
            private boolean registered = false;

            BackCallbackApi33(Dialog dialog, Runnable onInvoked) {
                this.dispatcher = dialog.getOnBackInvokedDispatcher();
                this.callback = onInvoked::run;
            }

            void register() {
                if (registered || dispatcher == null) return;
                try {
                    dispatcher.registerOnBackInvokedCallback(
                            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
                    registered = true;
                } catch (Throwable ignored) {}
            }

            void unregister() {
                if (!registered || dispatcher == null) return;
                try {
                    dispatcher.unregisterOnBackInvokedCallback(callback);
                } catch (Throwable ignored) {}
                registered = false;
            }
        }

        /** API 34+ 原生跟手缩放预测性返回适配（独立静态类避免 API 31–33 类校验失败）。 */
        private static final class BackCallbackApi34 {
            private final android.window.OnBackInvokedDispatcher dispatcher;
            private final android.window.OnBackAnimationCallback callback;
            private boolean registered = false;

            BackCallbackApi34(Dialog dialog, M3EBottomSheet sheet) {
                this.dispatcher = dialog.getOnBackInvokedDispatcher();
                this.callback = new android.window.OnBackAnimationCallback() {
                    @Override
                    public void onBackStarted(android.window.BackEvent backEvent) {
                        sheet.onPredictiveBackStarted();
                    }

                    @Override
                    public void onBackProgressed(android.window.BackEvent backEvent) {
                        float p = backEvent != null ? backEvent.getProgress() : 0f;
                        sheet.onPredictiveBackProgressed(p);
                    }

                    @Override
                    public void onBackCancelled() {
                        sheet.onPredictiveBackCancelled();
                    }

                    @Override
                    public void onBackInvoked() {
                        sheet.dismiss();
                    }
                };
            }

            void register() {
                if (registered || dispatcher == null) return;
                try {
                    dispatcher.registerOnBackInvokedCallback(
                            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
                    registered = true;
                } catch (Throwable ignored) {}
            }

            void unregister() {
                if (!registered || dispatcher == null) return;
                try {
                    dispatcher.unregisterOnBackInvokedCallback(callback);
                } catch (Throwable ignored) {}
                registered = false;
            }
        }

        private final Context context;
        private final M3ETheme theme;
        private final Dialog dialog;
        private final MaxWidthSheetHost sheetHost;
        private final ThreeSectionSheetCard sheetCard;
        private final TextView subtitleView;
        private final float baseDimAmount;
        private Object backCallbackHolder;
        private boolean dismissing = false;

        private M3EBottomSheet(Context context, M3ETheme theme, String title, String subtitle,
                               View contentView, boolean wrapInScroll, Action... actions) {
            this.context = context;
            this.theme = theme;
            this.baseDimAmount = theme.isDark ? 0.56f : 0.36f;

            dialog = new Dialog(context, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setCancelable(true);
            dialog.setCanceledOnTouchOutside(true);

            int screenH = context.getResources().getDisplayMetrics().heightPixels;
            int maxSheetHeightPx = Math.round(screenH * 0.75f);
            int maxSheetWidthPx = dp(560);
            sheetHost = new MaxWidthSheetHost(context, maxSheetWidthPx);
            sheetHost.setBackgroundColor(Color.TRANSPARENT);

            int fallbackNavH = resolveNavigationBarHeightFallback(context);
            sheetCard = new ThreeSectionSheetCard(context, maxSheetHeightPx);
            GradientDrawable sheetBg = new GradientDrawable();
            sheetBg.setShape(GradientDrawable.RECTANGLE);
            sheetBg.setColor(theme.surfaceContainerHigh);
            float topR = dpf(28f);
            sheetBg.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
            sheetCard.setBackground(sheetBg);
            sheetCard.setClickable(true);
            sheetCard.setPadding(dp(20), dp(10), dp(20), fallbackNavH + dp(20));

            // 第 1 段：固定顶部区（手柄条 + 标题 + 副标题，不随列表滚动）
            LinearLayout fixedTopBox = new LinearLayout(context);
            fixedTopBox.setOrientation(LinearLayout.VERTICAL);

            View handle = new View(context);
            handle.setBackground(M3ETheme.createNoStrokeCardBg(
                    M3ETheme.withAlpha(theme.onSurfaceVariant, 0.40f), dpf(999f)));
            LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(32), dp(4));
            handleLp.gravity = Gravity.CENTER_HORIZONTAL;
            handleLp.topMargin = dp(2);
            handleLp.bottomMargin = dp(14);
            fixedTopBox.addView(handle, handleLp);

            TextView titleTv = new TextView(context);
            titleTv.setText(title);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
            titleTv.setTextColor(theme.onSurface);
            M3ETheme.applyExpressiveTypeface(titleTv, 600, true, false);
            fixedTopBox.addView(titleTv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            subtitleView = new TextView(context);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            subtitleView.setTextColor(theme.onSurfaceVariant);
            M3ETheme.applyExpressiveTypeface(subtitleView, 400, false, true);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(4);
            if (!TextUtils.isEmpty(subtitle)) {
                subtitleView.setText(subtitle);
                subtitleView.setVisibility(View.VISIBLE);
            } else {
                subtitleView.setVisibility(View.GONE);
            }
            fixedTopBox.addView(subtitleView, subLp);

            LinearLayout.LayoutParams topBoxLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            topBoxLp.bottomMargin = dp(14);
            sheetCard.addView(fixedTopBox, topBoxLp);

            // 第 2 段：中间可滚动内容区
            SheetScrollView scrollView = null;
            final SheetDragCallback dragCb = new SheetDragCallback() {
                @Override
                public void onDragStart() {
                    sheetCard.animate().cancel();
                }

                @Override
                public void onDragMove(float translationY) {
                    sheetCard.setTranslationY(translationY);
                    updateWindowDim(Math.max(0.15f, 1f - translationY / dpf(320f)));
                }

                @Override
                public void onDragEnd(boolean isUp) {
                    finishDragGesture(isUp);
                }
            };
            if (contentView != null) {
                if (wrapInScroll) {
                    scrollView = new SheetScrollView(context, Math.round(screenH * 0.56f), dragCb);
                    scrollView.setVerticalScrollBarEnabled(false);
                    scrollView.setFillViewport(false);
                    scrollView.addView(contentView, new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    sheetCard.addView(scrollView, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                } else {
                    sheetCard.addView(contentView, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                }
            }

            // 第 3 段：固定底部操作栏
            LinearLayout fixedBottomBox = null;
            if (actions != null && actions.length > 0) {
                fixedBottomBox = new LinearLayout(context);
                fixedBottomBox.setOrientation(LinearLayout.HORIZONTAL);
                fixedBottomBox.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                brLp.topMargin = dp(16);

                for (int i = 0; i < actions.length; i++) {
                    final Action act = actions[i];
                    Button b = new Button(context);
                    b.setText(act.text);
                    b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                    M3ETheme.applyExpressiveTypeface(b, 600, true, false);
                    b.setPadding(dp(20), dp(0), dp(20), dp(0));
                    b.setMinHeight(dp(44));
                    b.setMinimumHeight(dp(44));
                    b.setMinWidth(0);
                    b.setMinimumWidth(0);

                    if (act.isPrimary) {
                        styleTonalPillButton(b, theme.primary, theme.onPrimary, dpf(999f));
                    } else if (act.isTonal) {
                        styleTonalPillButton(b, theme.secondaryContainer, theme.onSecondaryContainer, dpf(999f));
                    } else {
                        styleTonalPillButton(b, Color.TRANSPARENT, theme.primary, dpf(999f));
                    }
                    b.setOnClickListener(v -> {
                        if (act.onClick != null) act.onClick.run();
                        if (act.dismissOnClick) dismiss();
                    });
                    LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
                    if (i > 0) bLp.leftMargin = dp(8);
                    fixedBottomBox.addView(b, bLp);
                }
                sheetCard.addView(fixedBottomBox, brLp);
            }

            sheetCard.bindSections(fixedTopBox, scrollView, fixedBottomBox);
            // 仅固定顶部手柄与标题区直接绑定下拉关闭（列表区由 SheetScrollView.dispatchTouchEvent 精确裁决）
            attachDragToDismiss(fixedTopBox);

            FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            sheetHost.addView(sheetCard, cardLp);

            sheetCard.setOnApplyWindowInsetsListener((v, insets) -> {
                int navBottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                int imeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom;
                v.setPadding(dp(20), dp(10), dp(20), Math.max(navBottom, imeBottom) + dp(20));
                return insets;
            });

            dialog.setContentView(sheetHost, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            // 严格在 setContentView 之后配置 Window 参数
            applyDialogWindowLayout();

            dialog.setOnCancelListener(d -> {
                dismissing = true;
                unregisterBackCallback();
            });
            dialog.setOnDismissListener(d -> unregisterBackCallback());
            // 仅 API < 33 使用 OnKeyListener，API 33+ 交由 OnBackInvokedDispatcher 驱动原生预测性返回
            if (Build.VERSION.SDK_INT < 33) {
                dialog.setOnKeyListener((d, keyCode, event) -> {
                    if (keyCode == android.view.KeyEvent.KEYCODE_BACK
                            && event.getAction() == android.view.KeyEvent.ACTION_UP) {
                        dismiss();
                        return true;
                    }
                    return false;
                });
            }
        }

        private void registerBackCallback() {
            if (Build.VERSION.SDK_INT >= 34) {
                if (backCallbackHolder == null) {
                    backCallbackHolder = new BackCallbackApi34(dialog, this);
                }
                ((BackCallbackApi34) backCallbackHolder).register();
            } else if (Build.VERSION.SDK_INT >= 33) {
                if (backCallbackHolder == null) {
                    backCallbackHolder = new BackCallbackApi33(dialog, this::dismiss);
                }
                ((BackCallbackApi33) backCallbackHolder).register();
            }
        }

        private void unregisterBackCallback() {
            if (backCallbackHolder == null) return;
            if (Build.VERSION.SDK_INT >= 34 && backCallbackHolder instanceof BackCallbackApi34) {
                ((BackCallbackApi34) backCallbackHolder).unregister();
            } else if (Build.VERSION.SDK_INT >= 33 && backCallbackHolder instanceof BackCallbackApi33) {
                ((BackCallbackApi33) backCallbackHolder).unregister();
            }
        }

        private void onPredictiveBackStarted() {
            sheetCard.animate().cancel();
            sheetCard.setPivotX(sheetCard.getWidth() * 0.5f);
            sheetCard.setPivotY(sheetCard.getHeight());
        }

        private void onPredictiveBackProgressed(float rawProgress) {
            float p = Math.max(0f, Math.min(1f, rawProgress));
            sheetCard.setPivotX(sheetCard.getWidth() * 0.5f);
            sheetCard.setPivotY(sheetCard.getHeight());
            sheetCard.setScaleX(1f - 0.08f * p);
            sheetCard.setScaleY(1f - 0.10f * p);
            sheetCard.setTranslationY(dpf(24f) * p);
            updateWindowDim(1f - 0.55f * p);
        }

        private void onPredictiveBackCancelled() {
            M3ESpring s = new M3ESpring(0.82f, 520f);
            sheetCard.animate().cancel();
            sheetCard.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setDuration(s.getRecommendedDurationMs())
                    .setInterpolator(s)
                    .start();
            updateWindowDim(1f);
        }

        private static int resolveNavigationBarHeightFallback(Context ctx) {
            try {
                int id = ctx.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
                if (id > 0) return ctx.getResources().getDimensionPixelSize(id);
            } catch (Throwable ignored) {}
            return 0;
        }

        private void applyDialogWindowLayout() {
            Window w = dialog.getWindow();
            if (w == null) return;
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            View decor = w.getDecorView();
            if (decor != null) {
                decor.setPadding(0, 0, 0, 0);
            }
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(baseDimAmount);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            M3ETheme.applyWindowEdgeToEdge(w, theme.isDark);
        }

        private void updateWindowDim(float fraction) {
            Window w = dialog.getWindow();
            if (w != null) {
                float f = Math.max(0f, Math.min(1f, fraction));
                w.setDimAmount(baseDimAmount * f);
            }
        }

        private void attachDragToDismiss(View view) {
            final float[] startY = new float[1];
            view.setOnTouchListener((v, ev) -> {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startY[0] = ev.getRawY();
                        sheetCard.animate().cancel();
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dy = Math.max(0f, ev.getRawY() - startY[0]);
                        sheetCard.setTranslationY(dy);
                        updateWindowDim(Math.max(0.15f, 1f - dy / dpf(320f)));
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        finishDragGesture(ev.getActionMasked() == MotionEvent.ACTION_UP);
                        return true;
                    default:
                        return false;
                }
            });
        }

        private void finishDragGesture(boolean isUp) {
            if (isUp && sheetCard.getTranslationY() > dpf(96f)) {
                dismiss();
            } else {
                M3ESpring s = new M3ESpring(0.95f, 520f);
                sheetCard.animate().translationY(0f).setDuration(s.getRecommendedDurationMs())
                        .setInterpolator(s).start();
                updateWindowDim(1f);
            }
        }

        public void setSubtitle(String text) {
            if (TextUtils.isEmpty(text)) {
                subtitleView.setVisibility(View.GONE);
            } else {
                subtitleView.setText(text);
                subtitleView.setVisibility(View.VISIBLE);
            }
        }

        public void show() {
            if (context instanceof Activity) {
                Activity a = (Activity) context;
                if (a.isFinishing() || a.isDestroyed()) return;
            }
            dismissing = false;
            sheetCard.setScaleX(1f);
            sheetCard.setScaleY(1f);
            dialog.show();
            // 双重巩固：show() 后再重申一次 Window 尺寸、透明底与贴底重力，并注册原生预测返回回调
            applyDialogWindowLayout();
            registerBackCallback();
            float startOffset = Math.max(dpf(260f), context.getResources().getDisplayMetrics().heightPixels * 0.40f);
            sheetCard.setTranslationY(startOffset);
            sheetHost.post(() -> {
                float h = sheetCard.getHeight() > 0 ? sheetCard.getHeight() : startOffset;
                sheetCard.setTranslationY(h);
                // 近临界阻尼避免上冲露出底缝
                M3ESpring s = new M3ESpring(0.95f, 440f);
                sheetCard.animate().translationY(0f)
                        .setDuration(s.getRecommendedDurationMs())
                        .setInterpolator(s)
                        .start();
            });
        }

        public void dismiss() {
            if (dismissing) return;
            dismissing = true;
            unregisterBackCallback();
            float dist = Math.max(sheetCard.getHeight(), dpf(240f));
            sheetCard.animate().cancel();
            sheetCard.animate()
                    .translationY(dist)
                    .setDuration(200L)
                    .setInterpolator(M3ESpring.fastEffects())
                    .setUpdateListener(a -> {
                        float f = Math.max(0f, Math.min(1f, a.getAnimatedFraction()));
                        updateWindowDim(1f - f);
                    })
                    .withEndAction(() -> {
                        try {
                            if (dialog.isShowing()) dialog.dismiss();
                        } catch (Throwable ignored) {}
                    })
                    .start();
        }

        private int dp(int v) {
            return Math.round(dpf(v));
        }

        private float dpf(float v) {
            return TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, v, context.getResources().getDisplayMetrics());
        }

        /** 创建单个 16dp 圆角选项行（选中高亮 secondaryContainer）。 */
        public static LinearLayout buildOptionCard(Context ctx, M3ETheme theme, String title, String sub,
                                                   boolean selected, boolean multiMode, SelectorMarkView[] outMark) {
            float d = ctx.getResources().getDisplayMetrics().density;
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Math.round(16 * d), Math.round(13 * d), Math.round(14 * d), Math.round(13 * d));
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackground(M3ETheme.createNoStrokeCardBg(
                    selected ? theme.secondaryContainer : theme.surfaceContainer, 16f * d));

            LinearLayout textCol = new LinearLayout(ctx);
            textCol.setOrientation(LinearLayout.VERTICAL);
            TextView tvTitle = new TextView(ctx);
            tvTitle.setText(title);
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            tvTitle.setTextColor(selected ? theme.onSecondaryContainer : theme.onSurface);
            M3ETheme.applyExpressiveTypeface(tvTitle, selected ? 600 : 500, false, false);
            textCol.addView(tvTitle);

            if (!TextUtils.isEmpty(sub)) {
                TextView tvSub = new TextView(ctx);
                tvSub.setText(sub);
                tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
                tvSub.setTextColor(selected
                        ? M3ETheme.withAlpha(theme.onSecondaryContainer, 0.80f)
                        : theme.onSurfaceVariant);
                M3ETheme.applyExpressiveTypeface(tvSub, 400, false, true);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                slp.topMargin = Math.round(2 * d);
                textCol.addView(tvSub, slp);
            }

            LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tcLp.rightMargin = Math.round(12 * d);
            row.addView(textCol, tcLp);

            SelectorMarkView mark = new SelectorMarkView(ctx, theme, multiMode, selected);
            row.addView(mark);
            if (outMark != null && outMark.length > 0) outMark[0] = mark;
            row.setTag(new Object[]{tvTitle, textCol.getChildCount() > 1 ? textCol.getChildAt(1) : null});
            attachSpringPress(row, 0.975f);
            return row;
        }

        private static void updateOptionCardStyle(LinearLayout row, M3ETheme theme, SelectorMarkView mark,
                                                  boolean selected, float density) {
            if (row.getBackground() instanceof GradientDrawable) {
                ((GradientDrawable) row.getBackground()).setColor(
                        selected ? theme.secondaryContainer : theme.surfaceContainer);
            } else {
                row.setBackground(M3ETheme.createNoStrokeCardBg(
                        selected ? theme.secondaryContainer : theme.surfaceContainer, 16f * density));
            }
            Object tag = row.getTag();
            if (tag instanceof Object[]) {
                Object[] pair = (Object[]) tag;
                if (pair[0] instanceof TextView) {
                    TextView tv = (TextView) pair[0];
                    tv.setTextColor(selected ? theme.onSecondaryContainer : theme.onSurface);
                    M3ETheme.applyExpressiveTypeface(tv, selected ? 600 : 500, false, false);
                }
                if (pair[1] instanceof TextView) {
                    TextView sub = (TextView) pair[1];
                    sub.setTextColor(selected
                            ? M3ETheme.withAlpha(theme.onSecondaryContainer, 0.80f)
                            : theme.onSurfaceVariant);
                }
            }
            if (mark != null) mark.setChecked(selected, true);
        }

        /** 单选 Modal Bottom Sheet（16dp 卡片 + 自定义矢量单选环）。 */
        public static M3EBottomSheet showSingleChoice(Context ctx, M3ETheme theme, String title,
                                                      String[] labels, String[] sublabels,
                                                      int checkedIndex, OnSingleSelectListener listener) {
            float d = ctx.getResources().getDisplayMetrics().density;
            LinearLayout list = new LinearLayout(ctx);
            list.setOrientation(LinearLayout.VERTICAL);

            final M3EBottomSheet[] ref = new M3EBottomSheet[1];
            final LinearLayout[] rows = new LinearLayout[labels.length];
            final SelectorMarkView[] marks = new SelectorMarkView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                String sub = (sublabels != null && i < sublabels.length) ? sublabels[i] : null;
                SelectorMarkView[] mHolder = new SelectorMarkView[1];
                LinearLayout row = buildOptionCard(ctx, theme, labels[i], sub, i == checkedIndex, false, mHolder);
                rows[i] = row;
                marks[i] = mHolder[0];
                row.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    for (int j = 0; j < rows.length; j++) {
                        updateOptionCardStyle(rows[j], theme, marks[j], j == idx, d);
                    }
                    if (listener != null) listener.onSelected(idx);
                    if (ref[0] != null) v.postDelayed(() -> ref[0].dismiss(), 120L);
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) lp.topMargin = Math.round(8 * d);
                list.addView(row, lp);
            }

            M3EBottomSheet sheet = new M3EBottomSheet(ctx, theme, title, null, list, true,
                    Action.text("取消", true, null));
            ref[0] = sheet;
            sheet.show();
            return sheet;
        }

        /** 多选 Modal Bottom Sheet（实时已选计数 + 16dp 卡片 + 矢量圆角对勾框 + 底部取消/保存）。 */
        public static M3EBottomSheet showMultiChoice(Context ctx, M3ETheme theme, String title,
                                                     SubtitleFormatter subtitleFmt,
                                                     String[] labels, boolean[] initialChecked,
                                                     OnMultiConfirmListener onConfirm) {
            float d = ctx.getResources().getDisplayMetrics().density;
            final boolean[] state = initialChecked.clone();
            LinearLayout list = new LinearLayout(ctx);
            list.setOrientation(LinearLayout.VERTICAL);

            final M3EBottomSheet[] ref = new M3EBottomSheet[1];
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                final SelectorMarkView[] mHolder = new SelectorMarkView[1];
                LinearLayout row = buildOptionCard(ctx, theme, labels[i], null, state[i], true, mHolder);
                row.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    state[idx] = !state[idx];
                    updateOptionCardStyle(row, theme, mHolder[0], state[idx], d);
                    if (ref[0] != null && subtitleFmt != null) {
                        ref[0].setSubtitle(subtitleFmt.format(state));
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) lp.topMargin = Math.round(8 * d);
                list.addView(row, lp);
            }

            String initSub = subtitleFmt != null ? subtitleFmt.format(state) : null;
            M3EBottomSheet sheet = new M3EBottomSheet(ctx, theme, title, initSub, list, true,
                    Action.text("取消", true, null),
                    Action.primary("保存", false, () -> {
                        if (onConfirm != null) onConfirm.onConfirm(state);
                    }));
            ref[0] = sheet;
            sheet.show();
            return sheet;
        }

        /** 自定义内容 Modal Bottom Sheet（排序 / 色盘 / 输入 / 日志 / 说明 / 确认）。 */
        public static M3EBottomSheet showCustom(Context ctx, M3ETheme theme, String title, String subtitle,
                                                View contentView, boolean wrapInScroll, Action... actions) {
            M3EBottomSheet sheet = new M3EBottomSheet(ctx, theme, title, subtitle, contentView, wrapInScroll, actions);
            sheet.show();
            return sheet;
        }
    }
}
