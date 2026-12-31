package com.circular.evox;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ScrollView;

/**
 * 顶部状态栏与顶栏无硬边渐进式模糊遮罩（零第三方依赖）：
 * - API 33+：AGSL 2-Pass 15-tap 可分离可变半径模糊（uniform float4 规避 setColorUniform 崩溃）
 *   + 顶栏覆盖区 95% → 72% 压暗与过渡区 72% → 0% 平滑淡出，杜绝撞字与硬切线。
 * - API 31–32（或 AGSL 异常降级）：5 层硬件高斯模糊金字塔（3 / 7 / 12 / 18 / 24dp）
 *   + 12-stop smoothstep 羽化 + 16-stop 同款表面色罩。
 * - 软渲染兜底：16-stop 非线性渐变遮罩。
 */
public class TopBarBlurView extends View {

    // AGSL Pass 1：水平 15-tap 可分离高斯模糊，headerHeight * 0.72 内保持满半径，往下 smoothstep 平滑衰减至 0
    private static final String AGSL_PROG_BLUR_H =
            "uniform shader content;\n"
                    + "uniform float2 resolution;\n"
                    + "uniform float solidEnd;\n"
                    + "uniform float maxRadius;\n"
                    + "half4 main(float2 fragCoord) {\n"
                    + "  float denom = max(resolution.y - solidEnd, 1.0);\n"
                    + "  float u = clamp((fragCoord.y - solidEnd) / denom, 0.0, 1.0);\n"
                    + "  float s = u * u * (3.0 - 2.0 * u);\n"
                    + "  float r = maxRadius * pow(max(1.0 - s, 0.0), 1.35);\n"
                    + "  if (r < 0.25) {\n"
                    + "    float2 p0 = clamp(fragCoord, float2(0.5), resolution - float2(0.5));\n"
                    + "    return content.eval(p0);\n"
                    + "  }\n"
                    + "  float sigma = max(r * 0.48, 0.5);\n"
                    + "  float inv2s2 = 1.0 / (2.0 * sigma * sigma);\n"
                    + "  half4 sum = half4(0.0);\n"
                    + "  float wsum = 0.0;\n"
                    + "  float stepPx = r / 7.0;\n"
                    + "  for (int i = -7; i <= 7; i++) {\n"
                    + "    float fi = float(i);\n"
                    + "    float d = fi * stepPx;\n"
                    + "    float w = exp(-(d * d) * inv2s2);\n"
                    + "    float2 p = clamp(fragCoord + float2(d, 0.0), float2(0.5), resolution - float2(0.5));\n"
                    + "    sum += content.eval(p) * half(w);\n"
                    + "    wsum += w;\n"
                    + "  }\n"
                    + "  return sum / half(max(wsum, 0.0001));\n"
                    + "}\n";

    // AGSL Pass 2：垂直 15-tap 可分离高斯模糊 + 95% → 72% → 0% 表面色罩 + 底部平滑透明羽化
    private static final String AGSL_PROG_BLUR_V =
            "uniform shader content;\n"
                    + "uniform float2 resolution;\n"
                    + "uniform float solidEnd;\n"
                    + "uniform float headerH;\n"
                    + "uniform float maxRadius;\n"
                    + "uniform float4 tintColor;\n"
                    + "half4 main(float2 fragCoord) {\n"
                    + "  float denom = max(resolution.y - solidEnd, 1.0);\n"
                    + "  float ub = clamp((fragCoord.y - solidEnd) / denom, 0.0, 1.0);\n"
                    + "  float sb = ub * ub * (3.0 - 2.0 * ub);\n"
                    + "  float r = maxRadius * pow(max(1.0 - sb, 0.0), 1.35);\n"
                    + "  half4 blurred;\n"
                    + "  if (r < 0.25) {\n"
                    + "    float2 p0 = clamp(fragCoord, float2(0.5), resolution - float2(0.5));\n"
                    + "    blurred = content.eval(p0);\n"
                    + "  } else {\n"
                    + "    float sigma = max(r * 0.48, 0.5);\n"
                    + "    float inv2s2 = 1.0 / (2.0 * sigma * sigma);\n"
                    + "    half4 sum = half4(0.0);\n"
                    + "    float wsum = 0.0;\n"
                    + "    float stepPx = r / 7.0;\n"
                    + "    for (int i = -7; i <= 7; i++) {\n"
                    + "      float fi = float(i);\n"
                    + "      float d = fi * stepPx;\n"
                    + "      float w = exp(-(d * d) * inv2s2);\n"
                    + "      float2 p = clamp(fragCoord + float2(0.0, d), float2(0.5), resolution - float2(0.5));\n"
                    + "      sum += content.eval(p) * half(w);\n"
                    + "      wsum += w;\n"
                    + "    }\n"
                    + "    blurred = sum / half(max(wsum, 0.0001));\n"
                    + "  }\n"
                    + "  float hSafe = max(resolution.y, 1.0);\n"
                    + "  float hR = clamp(headerH / hSafe, 0.45, 0.85);\n"
                    + "  float p = clamp(fragCoord.y / hSafe, 0.0, 1.0);\n"
                    + "  float tintAlpha;\n"
                    + "  float outAlpha;\n"
                    + "  if (p <= hR) {\n"
                    + "    float q = smoothstep(0.0, hR, p);\n"
                    + "    tintAlpha = 0.95 - 0.23 * q;\n"
                    + "    outAlpha = 1.0;\n"
                    + "  } else {\n"
                    + "    float u = clamp((p - hR) / max(1.0 - hR, 0.001), 0.0, 1.0);\n"
                    + "    float su = u * u * (3.0 - 2.0 * u);\n"
                    + "    tintAlpha = 0.72 * pow(max(1.0 - su, 0.0), 1.4);\n"
                    + "    outAlpha = 1.0 - smoothstep(0.55, 1.0, u);\n"
                    + "  }\n"
                    + "  half3 rgb = mix(blurred.rgb, half3(tintColor.rgb), half(tintAlpha));\n"
                    + "  return half4(rgb * half(outAlpha), half(outAlpha));\n"
                    + "}\n";

    private static final int PYRAMID_LAYERS = 5;
    private static final float[] PYRAMID_RADII_DP = new float[]{3f, 7f, 12f, 18f, 24f};
    private static final int MASK_STOPS = 12;
    private static final int TINT_STOPS = 16;

    private ScrollView targetScroll;
    private int headerHeightPx;
    private final int bgColor;
    private final float density;
    private final float agslMaxRadiusPx;

    // API 33+ AGSL 管线
    private RenderNode agslNode;
    private RuntimeShader agslShaderH;
    private RuntimeShader agslShaderV;
    private boolean agslAvailable = false;
    private int lastAgslW = -1;
    private int lastAgslH = -1;
    private int lastAgslHeader = -1;

    // API 31–32（及 AGSL 异常降级）5 层模糊金字塔
    private final RenderNode[] pyramidNodes = new RenderNode[PYRAMID_LAYERS];
    private final Paint[] pyramidMaskPaints = new Paint[PYRAMID_LAYERS];
    private final float[] pyramidEndPx = new float[PYRAMID_LAYERS];
    private boolean pyramidReady = false;

    private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int lastGradHeight = -1;
    private int lastGradHeader = -1;

    private boolean isCapturing = false;
    private boolean isAttached = false;

    private final ViewTreeObserver.OnScrollChangedListener scrollListener = this::invalidate;

    public TopBarBlurView(Context context, ScrollView targetScroll, int headerHeightPx, int bgColor) {
        super(context);
        this.targetScroll = targetScroll;
        this.headerHeightPx = Math.max(1, headerHeightPx);
        this.bgColor = bgColor;
        this.density = context.getResources().getDisplayMetrics().density;
        this.agslMaxRadiusPx = 20f * density;

        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

        for (int i = 0; i < PYRAMID_LAYERS; i++) {
            Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
            mp.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            pyramidMaskPaints[i] = mp;
        }

        // 优先尝试 API 33+ AGSL 可分离渐进模糊
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                agslShaderH = new RuntimeShader(AGSL_PROG_BLUR_H);
                agslShaderV = new RuntimeShader(AGSL_PROG_BLUR_V);
                agslNode = new RenderNode("TopBarProgBlurAGSL");
                agslAvailable = true;
            } catch (Throwable ignored) {
                agslAvailable = false;
                agslShaderH = null;
                agslShaderV = null;
                agslNode = null;
            }
        }

        // 准备 API 31+ 5 层硬件模糊金字塔（兼作 AGSL 异常回退）
        if (Build.VERSION.SDK_INT >= 31) {
            boolean allOk = true;
            for (int i = 0; i < PYRAMID_LAYERS; i++) {
                try {
                    RenderNode rn = new RenderNode("TopBarBlurPyr" + i);
                    float rPx = PYRAMID_RADII_DP[i] * density;
                    rn.setRenderEffect(RenderEffect.createBlurEffect(rPx, rPx, Shader.TileMode.CLAMP));
                    pyramidNodes[i] = rn;
                } catch (Throwable ignored) {
                    pyramidNodes[i] = null;
                    allOk = false;
                }
            }
            pyramidReady = allOk;
        }
    }

    /** 切换 Tab 时动态绑定当前可见的 ScrollView 并立即刷新。 */
    public void setTargetScroll(ScrollView newScroll) {
        if (this.targetScroll != newScroll) {
            if (isAttached && this.targetScroll != null) {
                try {
                    this.targetScroll.getViewTreeObserver().removeOnScrollChangedListener(scrollListener);
                } catch (Throwable ignored) {}
            }
            this.targetScroll = newScroll;
            if (isAttached && this.targetScroll != null) {
                try {
                    this.targetScroll.getViewTreeObserver().addOnScrollChangedListener(scrollListener);
                } catch (Throwable ignored) {}
            }
        }
        forceRefresh();
    }

    /** 强制立即与下一帧刷新，防止切换 Tab 后残留上一页画面。 */
    public void forceRefresh() {
        invalidate();
        postInvalidateOnAnimation();
        post(this::invalidate);
    }

    /** 动态更新实心顶栏高度，使模糊衰减与色罩曲线精确匹配顶栏高度。 */
    public void updateHeaderHeight(int solidHeightPx) {
        int clamped = Math.max(1, solidHeightPx);
        if (this.headerHeightPx == clamped) return;
        this.headerHeightPx = clamped;
        this.lastGradHeader = -1;
        this.lastAgslHeader = -1;
        forceRefresh();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        isAttached = true;
        if (targetScroll != null) {
            try {
                targetScroll.getViewTreeObserver().addOnScrollChangedListener(scrollListener);
            } catch (Throwable ignored) {}
        }
        post(this::invalidate);
    }

    @Override
    protected void onDetachedFromWindow() {
        isAttached = false;
        if (targetScroll != null) {
            try {
                targetScroll.getViewTreeObserver().removeOnScrollChangedListener(scrollListener);
            } catch (Throwable ignored) {}
        }
        super.onDetachedFromWindow();
    }

    private float evalTintAlpha(float p, float hR) {
        if (p <= hR) {
            float t = Math.max(0f, Math.min(1f, p / Math.max(hR, 0.001f)));
            float q = t * t * (3f - 2f * t);
            return 0.95f - 0.23f * q;
        }
        float u = Math.max(0f, Math.min(1f, (p - hR) / Math.max(1f - hR, 0.001f)));
        float su = u * u * (3f - 2f * u);
        return (float) (0.72 * Math.pow(Math.max(1f - su, 0f), 1.4));
    }

    private void ensureAgslEffect(int w, int h) {
        if (!agslAvailable || Build.VERSION.SDK_INT < 33) return;
        if (w == lastAgslW && h == lastAgslH && headerHeightPx == lastAgslHeader) return;
        lastAgslW = w;
        lastAgslH = h;
        lastAgslHeader = headerHeightPx;

        float hClamped = Math.max(h * 0.45f, Math.min(h * 0.85f, (float) headerHeightPx));
        float solidEnd = Math.min(h * 0.72f, headerHeightPx * 0.72f);
        try {
            agslShaderH.setFloatUniform("resolution", (float) w, (float) h);
            agslShaderH.setFloatUniform("solidEnd", solidEnd);
            agslShaderH.setFloatUniform("maxRadius", agslMaxRadiusPx);

            agslShaderV.setFloatUniform("resolution", (float) w, (float) h);
            agslShaderV.setFloatUniform("solidEnd", solidEnd);
            agslShaderV.setFloatUniform("headerH", hClamped);
            agslShaderV.setFloatUniform("maxRadius", agslMaxRadiusPx);
            agslShaderV.setFloatUniform("tintColor",
                    Color.red(bgColor) / 255f,
                    Color.green(bgColor) / 255f,
                    Color.blue(bgColor) / 255f,
                    1f);

            RenderEffect hEffect = RenderEffect.createRuntimeShaderEffect(agslShaderH, "content");
            RenderEffect vEffect = RenderEffect.createRuntimeShaderEffect(agslShaderV, "content");
            RenderEffect chain = RenderEffect.createChainEffect(vEffect, hEffect);
            agslNode.setRenderEffect(chain);
        } catch (Throwable ignored) {
            agslAvailable = false;
        }
    }

    private void ensureGradientShaders(int h) {
        if (h <= 0 || (h == lastGradHeight && headerHeightPx == lastGradHeader)) return;
        lastGradHeight = h;
        lastGradHeader = headerHeightPx;

        int rgb = bgColor & 0x00FFFFFF;
        float hR = Math.max(0.45f, Math.min(0.85f, (float) headerHeightPx / h));

        // 5 层模糊金字塔覆盖高度：最弱层 3dp 铺满至底部 1.00h，逐层向上收敛至顶栏上方
        float[] endRatios = new float[]{
                1.00f,
                Math.min(1.00f, hR + (1f - hR) * 0.76f),
                Math.min(1.00f, hR + (1f - hR) * 0.50f),
                Math.min(1.00f, hR + (1f - hR) * 0.24f),
                Math.max(0.48f, hR)
        };
        float[] featherStarts = new float[]{0.56f, 0.44f, 0.34f, 0.24f, 0.16f};
        for (int layer = 0; layer < PYRAMID_LAYERS; layer++) {
            float layerH = Math.max(1f, h * endRatios[layer]);
            pyramidEndPx[layer] = layerH;
            float fStart = featherStarts[layer];
            int[] colors = new int[MASK_STOPS];
            float[] positions = new float[MASK_STOPS];
            for (int i = 0; i < MASK_STOPS; i++) {
                float t = (float) i / (MASK_STOPS - 1);
                float alpha;
                if (t <= fStart) {
                    alpha = 1f;
                } else {
                    float u = (t - fStart) / Math.max(1f - fStart, 0.001f);
                    float su = u * u * (3f - 2f * u);
                    alpha = 1f - su;
                }
                if (i == MASK_STOPS - 1) alpha = 0f;
                colors[i] = (Math.round(255f * alpha) << 24) | 0x00FFFFFF;
                positions[i] = t;
            }
            pyramidMaskPaints[layer].setShader(new LinearGradient(
                    0f, 0f, 0f, layerH, colors, positions, Shader.TileMode.CLAMP));
        }

        // 16-stop 同款表面色罩（顶部 95% → 顶栏下沿 72% → 过渡末端 0%）
        int[] tintCols = new int[TINT_STOPS];
        int[] fbCols = new int[TINT_STOPS];
        float[] pos = new float[TINT_STOPS];
        for (int i = 0; i < TINT_STOPS; i++) {
            float p = (float) i / (TINT_STOPS - 1);
            float tintA = (i == TINT_STOPS - 1) ? 0f : evalTintAlpha(p, hR);
            float fbA = (i == TINT_STOPS - 1) ? 0f : Math.min(1f, tintA * 1.04f);
            tintCols[i] = (Math.round(255f * tintA) << 24) | rgb;
            fbCols[i] = (Math.round(255f * fbA) << 24) | rgb;
            pos[i] = p;
        }
        tintPaint.setShader(new LinearGradient(0f, 0f, 0f, h, tintCols, pos, Shader.TileMode.CLAMP));
        fallbackPaint.setShader(new LinearGradient(0f, 0f, 0f, h, fbCols, pos, Shader.TileMode.CLAMP));
    }

    private void recordScrollContent(RenderNode node, int w, int h, View content) {
        node.setPosition(0, 0, w, h);
        RecordingCanvas rc = node.beginRecording(w, h);
        try {
            rc.drawColor(bgColor);
            rc.save();
            rc.translate(
                    targetScroll.getPaddingLeft() - targetScroll.getScrollX() + targetScroll.getTranslationX(),
                    targetScroll.getPaddingTop() - targetScroll.getScrollY() + targetScroll.getTranslationY());
            content.draw(rc);
            rc.restore();
        } finally {
            node.endRecording();
        }
    }

    private float computeScrollFadeProgress() {
        if (targetScroll == null) return 0f;
        int sy = Math.max(0, targetScroll.getScrollY());
        if (sy <= 0) return 0f;
        float range = Math.max(1f, 24f * density);
        float t = Math.max(0f, Math.min(1f, sy / range));
        return t * t * (3f - 2f * t);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || isCapturing) return;

        // 绑定当前 Tab 的 scrollY：未滚动时完全透明，避免误糊顶部首行标题与预览卡片
        float fade = computeScrollFadeProgress();
        if (fade <= 0.001f) return;

        ensureGradientShaders(h);

        if (Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated() && targetScroll != null) {
            View content = targetScroll.getChildAt(0);
            if (content != null) {
                // 1. 优先走 API 33+ AGSL 连续可变半径渐进模糊
                if (agslAvailable && Build.VERSION.SDK_INT >= 33 && agslNode != null) {
                    ensureAgslEffect(w, h);
                    if (agslAvailable) {
                        isCapturing = true;
                        boolean ok = false;
                        try {
                            recordScrollContent(agslNode, w, h, content);
                            ok = true;
                        } catch (Throwable ignored) {
                            ok = false;
                            agslAvailable = false;
                        } finally {
                            isCapturing = false;
                        }
                        if (ok) {
                            agslNode.setAlpha(fade);
                            canvas.drawRenderNode(agslNode);
                            return;
                        }
                    }
                }

                // 2. API 31–32（或 AGSL 降级）：5 层硬件高斯模糊金字塔 + 平滑 feather + 95→72→0% 色罩
                if (pyramidReady) {
                    isCapturing = true;
                    boolean ok = false;
                    try {
                        for (int i = 0; i < PYRAMID_LAYERS; i++) {
                            recordScrollContent(pyramidNodes[i], w, h, content);
                        }
                        ok = true;
                    } catch (Throwable ignored) {
                        ok = false;
                    } finally {
                        isCapturing = false;
                    }
                    if (ok) {
                        int outerSave = (fade < 0.999f)
                                ? canvas.saveLayerAlpha(0f, 0f, w, h, Math.round(255f * fade))
                                : -1;
                        for (int i = 0; i < PYRAMID_LAYERS; i++) {
                            float layerH = pyramidEndPx[i];
                            int save = canvas.saveLayer(0f, 0f, w, layerH, null);
                            canvas.drawRenderNode(pyramidNodes[i]);
                            canvas.drawRect(0f, 0f, w, layerH, pyramidMaskPaints[i]);
                            canvas.restoreToCount(save);
                        }
                        canvas.drawRect(0f, 0f, w, h, tintPaint);
                        if (outerSave >= 0) {
                            canvas.restoreToCount(outerSave);
                        }
                        return;
                    }
                }
            }
        }

        // 3. 软渲染 / 兜底：16-stop 非线性渐变遮罩
        fallbackPaint.setAlpha(Math.round(255f * fade));
        canvas.drawRect(0f, 0f, w, h, fallbackPaint);
    }
}
