#!/data/data/com.termux/files/usr/bin/bash
set -e

WORK_DIR="$HOME/CircularEvoX"
OUT_DIR="/storage/emulated/0/Download/CircularEvoX"
cd "$WORK_DIR"
mkdir -p "$OUT_DIR"

echo "▶ [1/5] 生成源码（充电动画单次延伸至当前电量后随实际电量增长）..."
rm -rf src build
mkdir -p src/main/java/com/circular/evox
mkdir -p src/main/res/values
mkdir -p src/main/assets
mkdir -p src/stub/de/robv/android/xposed/callbacks
mkdir -p build/{res,classes,stub_classes,dex,apk_tmp}

# 1. Xposed 离线编译存根
cat << 'JAVA' > src/stub/de/robv/android/xposed/IXposedHookLoadPackage.java
package de.robv.android.xposed;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
public interface IXposedHookLoadPackage {
    void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable;
}
JAVA

cat << 'JAVA' > src/stub/de/robv/android/xposed/callbacks/XC_LoadPackage.java
package de.robv.android.xposed.callbacks;
public abstract class XC_LoadPackage {
    public static final class LoadPackageParam {
        public String packageName;
        public ClassLoader classLoader;
    }
}
JAVA

cat << 'JAVA' > src/stub/de/robv/android/xposed/XC_MethodHook.java
package de.robv.android.xposed;
import java.lang.reflect.Member;
public abstract class XC_MethodHook {
    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {}
    protected void afterHookedMethod(MethodHookParam param) throws Throwable {}
    public static final class MethodHookParam {
        public Member method;
        public Object thisObject;
        public Object[] args;
        public Object getResult() { return null; }
        public void setResult(Object result) {}
    }
    public class Unhook {
        public Member getHookedMethod() { return null; }
        public XC_MethodHook getCallback() { return null; }
        public void unhook() {}
    }
}
JAVA

cat << 'JAVA' > src/stub/de/robv/android/xposed/XposedBridge.java
package de.robv.android.xposed;
import java.util.Set;
public final class XposedBridge {
    public static void log(String text) {}
    public static void log(Throwable t) {}
    public static Set<XC_MethodHook.Unhook> hookAllConstructors(Class<?> hookClass, XC_MethodHook callback) { return null; }
    public static Set<XC_MethodHook.Unhook> hookAllMethods(Class<?> hookClass, String methodName, XC_MethodHook callback) { return null; }
}
JAVA

cat << 'JAVA' > src/stub/de/robv/android/xposed/XposedHelpers.java
package de.robv.android.xposed;
public final class XposedHelpers {
    public static Class<?> findClass(String className, ClassLoader classLoader) { return null; }
    public static Class<?> findClassIfExists(String className, ClassLoader classLoader) { return null; }
    public static XC_MethodHook.Unhook findAndHookMethod(Class<?> clazz, String methodName, Object... parameterTypesAndCallback) { return null; }
    public static Object callMethod(Object obj, String methodName, Object... args) { return null; }
    public static Object getObjectField(Object obj, String fieldName) { return null; }
}
JAVA

# 2. AndroidManifest.xml
cat << 'XML' > src/main/res/values/arrays.xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string-array name="xposed_scope">
        <item>com.android.systemui</item>
    </string-array>
</resources>
XML

cat << 'XML' > src/main/AndroidManifest.xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.circular.evox"
    android:versionCode="1"
    android:versionName="1.0">

    <uses-sdk android:minSdkVersion="33" android:targetSdkVersion="35" />

    <application
        android:label="Circular EvoX"
        android:hasCode="true">
        <meta-data android:name="xposedmodule" android:value="true" />
        <meta-data android:name="xposeddescription" android:value="Evolution X 状态栏胶囊三合一聚合图标" />
        <meta-data android:name="xposedminversion" android:value="93" />
        <meta-data android:name="xposedscope" android:resource="@array/xposed_scope" />
    </application>
</manifest>
XML

echo "com.circular.evox.MainHook" > src/main/assets/xposed_init

# 3. CircularStatusView.java（单次充电延伸动画，停稳后随实际电量自然增长）
cat << 'JAVA' > src/main/java/com/circular/evox/CircularStatusView.java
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
JAVA

# 4. MainHook.java
cat << 'JAVA' > src/main/java/com/circular/evox/MainHook.java
package com.circular.evox;

import android.annotation.SuppressLint;
import android.content.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.provider.Settings;
import android.telephony.*;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.lang.ref.WeakReference;
import java.util.*;

public class MainHook implements IXposedHookLoadPackage {

    private static WeakReference<CircularStatusView> sActiveView = new WeakReference<>(null);
    private static final Set<Class<?>> sHookedClasses = new HashSet<>();

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName)) return;

        try {
            collapseModernSignalSlots(lpparam.classLoader);
            hideNativeBatteryViews(lpparam.classLoader);
            hookDarkColorChange(lpparam.classLoader);
            hookStatusBarContainers(lpparam.classLoader);
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX 异常: " + t.getMessage());
        }
    }

    private boolean isSignalOrWifiView(Object obj) {
        if (!(obj instanceof View)) return false;
        View v = (View) obj;
        if ("circular_status_view".equals(v.getTag())) return false;
        if (isInsideQuickStatusBar(v)) return false;

        String cls = v.getClass().getName();
        return cls.contains("ModernStatusBarWifiView")
            || cls.contains("ModernStatusBarMobileView")
            || cls.contains("StatusBarWifiView")
            || cls.contains("StatusBarMobileView");
    }

    private void hookHierarchyVisibility(Class<?> startClass) {
        Class<?> curr = startClass;
        while (curr != null && curr != ViewGroup.class && curr != View.class && curr != Object.class) {
            if (sHookedClasses.add(curr)) {
                XposedBridge.hookAllMethods(curr, "isIconVisible", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (isSignalOrWifiView(param.thisObject)) {
                            param.setResult(false);
                        }
                    }
                });
                XposedBridge.hookAllMethods(curr, "getVisibleState", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (isSignalOrWifiView(param.thisObject)) {
                            param.setResult(2);
                        }
                    }
                });
                XposedBridge.hookAllMethods(curr, "setVisibleState", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (isSignalOrWifiView(param.thisObject) && param.args != null && param.args.length > 0) {
                            param.args[0] = 2;
                        }
                    }
                });
            }
            curr = curr.getSuperclass();
        }
    }

    private void collapseModernSignalSlots(ClassLoader cl) {
        String[] slotClasses = new String[]{
            "com.android.systemui.statusbar.pipeline.wifi.ui.view.ModernStatusBarWifiView",
            "com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView",
            "com.android.systemui.statusbar.StatusBarWifiView",
            "com.android.systemui.statusbar.StatusBarMobileView"
        };
        for (String clsName : slotClasses) {
            Class<?> c = XposedHelpers.findClassIfExists(clsName, cl);
            if (c == null) continue;
            hookHierarchyVisibility(c);
            XposedBridge.hookAllConstructors(c, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    View v = (View) param.thisObject;
                    if (!isInsideQuickStatusBar(v)) {
                        v.setVisibility(View.GONE);
                    }
                }
            });
        }

        Class<?> iconContainerClass = XposedHelpers.findClassIfExists(
                "com.android.systemui.statusbar.phone.StatusIconContainer", cl);
        if (iconContainerClass != null) {
            XposedBridge.hookAllMethods(iconContainerClass, "onViewAdded", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args != null && param.args.length > 0 && isSignalOrWifiView(param.args[0])) {
cat << 'EOF' > ~/CircularEvoX/build.sh
#!/data/data/com.termux/files/usr/bin/bash
set -e

WORK_DIR="$HOME/CircularEvoX"
OUT_DIR="/storage/emulated/0/Download/CircularEvoX"
cd "$WORK_DIR"
mkdir -p "$OUT_DIR"

echo "▶ [1/5] 生成源码（充电动画单次延伸至当前电量后随实际电量增长）..."
rm -rf src build
mkdir -p src/main/java/com/circular/evox
mkdir -p src/main/res/values
mkdir -p src/main/assets
mkdir -p src/stub/de/robv/android/xposed/callbacks
mkdir -p build/{res,classes,stub_classes,dex,apk_tmp}

# 1. Xposed 离线编译存根
cat << 'JAVA' > src/stub/de/robv/android/xposed/IXposedHookLoadPackage.java
package de.robv.android.xposed;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
public interface IXposedHookLoadPackage {
    void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable;
}
JAVA

cat << 'JAVA' > src/stub/de/robv/android/xposed/callbacks/XC_LoadPackage.java
package de.robv.android.xposed.callbacks;
public abstract class XC_LoadPackage {
    public static final class LoadPackageParam {
        public String packageName;
        public ClassLoader classLoader;
    }
}
JAVA

cat << 'JAVA' > src/stub/de/robv/android/xposed/XC_MethodHook.java
package de.robv.android.xposed;
import java.lang.reflect.Member;
public abstract class XC_MethodHook {
    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {}
    protected void afterHookedMethod(MethodHookParam param) throws Throwable {}
    public static final class MethodHookParam {
        public Member method;
        public Object thisObject;
        public Object[] args;
        public Object getResult() { return null; }
        public void setResult(Object result) {}
    }
    public class Unhook {
        public Member getHookedMethod() { return null; }
        public XC_MethodHook getCallback() { return null; }
        public void unhook() {}
    }
}
JAVA

cat << 'JAVA' > src/stub/de/robv/android/xposed/XposedBridge.java
package de.robv.android.xposed;
import java.util.Set;
public final class XposedBridge {
    public static void log(String text) {}
    public static void log(Throwable t) {}
    public static Set<XC_MethodHook.Unhook> hookAllConstructors(Class<?> hookClass, XC_MethodHook callback) { return null; }
    public static Set<XC_MethodHook.Unhook> hookAllMethods(Class<?> hookClass, String methodName, XC_MethodHook callback) { return null; }
}
JAVA

cat << 'JAVA' > src/stub/de/robv/android/xposed/XposedHelpers.java
package de.robv.android.xposed;
public final class XposedHelpers {
    public static Class<?> findClass(String className, ClassLoader classLoader) { return null; }
    public static Class<?> findClassIfExists(String className, ClassLoader classLoader) { return null; }
    public static XC_MethodHook.Unhook findAndHookMethod(Class<?> clazz, String methodName, Object... parameterTypesAndCallback) { return null; }
    public static Object callMethod(Object obj, String methodName, Object... args) { return null; }
    public static Object getObjectField(Object obj, String fieldName) { return null; }
}
JAVA

# 2. AndroidManifest.xml
cat << 'XML' > src/main/res/values/arrays.xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string-array name="xposed_scope">
        <item>com.android.systemui</item>
    </string-array>
</resources>
XML

cat << 'XML' > src/main/AndroidManifest.xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.circular.evox"
    android:versionCode="1"
    android:versionName="1.0">

    <uses-sdk android:minSdkVersion="33" android:targetSdkVersion="35" />

    <application
        android:label="Circular EvoX"
        android:hasCode="true">
        <meta-data android:name="xposedmodule" android:value="true" />
        <meta-data android:name="xposeddescription" android:value="Evolution X 状态栏胶囊三合一聚合图标" />
        <meta-data android:name="xposedminversion" android:value="93" />
        <meta-data android:name="xposedscope" android:resource="@array/xposed_scope" />
    </application>
</manifest>
XML

echo "com.circular.evox.MainHook" > src/main/assets/xposed_init

# 3. CircularStatusView.java（单次充电延伸动画，停稳后随实际电量自然增长）
cat << 'JAVA' > src/main/java/com/circular/evox/CircularStatusView.java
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
JAVA

# 4. MainHook.java
cat << 'JAVA' > src/main/java/com/circular/evox/MainHook.java
package com.circular.evox;

import android.annotation.SuppressLint;
import android.content.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.provider.Settings;
import android.telephony.*;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.lang.ref.WeakReference;
import java.util.*;

public class MainHook implements IXposedHookLoadPackage {

    private static WeakReference<CircularStatusView> sActiveView = new WeakReference<>(null);
    private static final Set<Class<?>> sHookedClasses = new HashSet<>();

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName)) return;

        try {
            collapseModernSignalSlots(lpparam.classLoader);
            hideNativeBatteryViews(lpparam.classLoader);
            hookDarkColorChange(lpparam.classLoader);
            hookStatusBarContainers(lpparam.classLoader);
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX 异常: " + t.getMessage());
        }
    }

    private boolean isSignalOrWifiView(Object obj) {
        if (!(obj instanceof View)) return false;
        View v = (View) obj;
        if ("circular_status_view".equals(v.getTag())) return false;
        if (isInsideQuickStatusBar(v)) return false;

        String cls = v.getClass().getName();
        return cls.contains("ModernStatusBarWifiView")
            || cls.contains("ModernStatusBarMobileView")
            || cls.contains("StatusBarWifiView")
            || cls.contains("StatusBarMobileView");
    }

    private void hookHierarchyVisibility(Class<?> startClass) {
        Class<?> curr = startClass;
        while (curr != null && curr != ViewGroup.class && curr != View.class && curr != Object.class) {
            if (sHookedClasses.add(curr)) {
                XposedBridge.hookAllMethods(curr, "isIconVisible", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (isSignalOrWifiView(param.thisObject)) {
                            param.setResult(false);
                        }
                    }
                });
                XposedBridge.hookAllMethods(curr, "getVisibleState", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (isSignalOrWifiView(param.thisObject)) {
                            param.setResult(2);
                        }
                    }
                });
                XposedBridge.hookAllMethods(curr, "setVisibleState", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (isSignalOrWifiView(param.thisObject) && param.args != null && param.args.length > 0) {
                            param.args[0] = 2;
                        }
                    }
                });
            }
            curr = curr.getSuperclass();
        }
    }

    private void collapseModernSignalSlots(ClassLoader cl) {
        String[] slotClasses = new String[]{
            "com.android.systemui.statusbar.pipeline.wifi.ui.view.ModernStatusBarWifiView",
            "com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView",
            "com.android.systemui.statusbar.StatusBarWifiView",
            "com.android.systemui.statusbar.StatusBarMobileView"
        };
        for (String clsName : slotClasses) {
            Class<?> c = XposedHelpers.findClassIfExists(clsName, cl);
            if (c == null) continue;
            hookHierarchyVisibility(c);
            XposedBridge.hookAllConstructors(c, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    View v = (View) param.thisObject;
                    if (!isInsideQuickStatusBar(v)) {
                        v.setVisibility(View.GONE);
                    }
                }
            });
        }

        Class<?> iconContainerClass = XposedHelpers.findClassIfExists(
                "com.android.systemui.statusbar.phone.StatusIconContainer", cl);
        if (iconContainerClass != null) {
            XposedBridge.hookAllMethods(iconContainerClass, "onViewAdded", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args != null && param.args.length > 0 && isSignalOrWifiView(param.args[0])) {
                        ((View) param.args[0]).setVisibility(View.GONE);
                    }
                }
            });
        }
    }

    private boolean isBatteryRelatedView(View v) {
        if (v == null || "circular_status_view".equals(v.getTag())) return false;
        if (isInsideQuickStatusBar(v)) return false;

        String cls = v.getClass().getName().toLowerCase();
        if (cls.contains("battery")) return true;

        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String entry = v.getResources().getResourceEntryName(id).toLowerCase();
                if (entry.contains("battery")) return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private boolean isInsideQuickStatusBar(View v) {
        View p = v;
        while (p != null) {
            int id = p.getId();
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = p.getResources().getResourceEntryName(id);
                    if (name.contains("quick_status_bar") || name.contains("qs_header")) {
                        return true;
                    }
                } catch (Throwable ignored) {}
            }
            if (p.getParent() instanceof View) p = (View) p.getParent();
            else break;
        }
        return false;
    }

    private void hideNativeBatteryViews(ClassLoader cl) {
        XposedHelpers.findAndHookMethod(View.class, "setVisibility", int.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if ((int) param.args[0] == View.GONE) return;
                Object obj = param.thisObject;
                if (isSignalOrWifiView(obj) || (obj instanceof View && isBatteryRelatedView((View) obj))) {
                    param.args[0] = View.GONE;
                }
            }
        });

        String[] batClasses = new String[]{
            "com.android.systemui.battery.BatteryMeterView",
            "com.android.systemui.statusbar.pipeline.battery.ui.view.ModernStatusBarBatteryView"
        };
        for (String clsName : batClasses) {
            Class<?> c = XposedHelpers.findClassIfExists(clsName, cl);
            if (c != null) {
                XposedBridge.hookAllConstructors(c, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        View v = (View) param.thisObject;
                        if (!isInsideQuickStatusBar(v)) {
                            v.setVisibility(View.GONE);
                        }
                    }
                });
            }
        }
    }

    private void hookDarkColorChange(ClassLoader cl) {
        Class<?> darkImpl = XposedHelpers.findClassIfExists(
                "com.android.systemui.statusbar.phone.DarkIconDispatcherImpl", cl);
        if (darkImpl != null) {
            XposedBridge.hookAllMethods(darkImpl, "applyIconTint", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        int tint = (int) XposedHelpers.getObjectField(param.thisObject, "mIconTint");
                        CircularStatusView v = sActiveView.get();
                        if (v != null && v.tintColor != tint) {
                            v.tintColor = tint;
                            v.postInvalidate();
                        }
                    } catch (Throwable ignored) {}
                }
            });
        }
    }

    private void hookStatusBarContainers(ClassLoader cl) {
        Class<?> phoneSbClass = XposedHelpers.findClassIfExists(
                "com.android.systemui.statusbar.phone.PhoneStatusBarView", cl);
        if (phoneSbClass != null) {
            XposedHelpers.findAndHookMethod(phoneSbClass, "onFinishInflate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    tryAttachToRoot((View) param.thisObject);
                }
            });
        }

        Class<?> fragClass = XposedHelpers.findClassIfExists(
                "com.android.systemui.statusbar.phone.fragment.CollapsedStatusBarFragment", cl);
        if (fragClass != null) {
            XposedHelpers.findAndHookMethod(fragClass, "onViewCreated", View.class, Bundle.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    tryAttachToRoot((View) param.args[0]);
                }
            });
        }
    }

    private void purgeNativeChildrenRecursive(ViewGroup vg) {
        if (vg == null) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if ("circular_status_view".equals(child.getTag())) continue;
            if (isBatteryRelatedView(child) || isSignalOrWifiView(child)) {
                child.setVisibility(View.GONE);
                ViewGroup.LayoutParams lp = child.getLayoutParams();
                if (lp != null) {
                    lp.width = 0;
                    lp.height = 0;
                    child.setLayoutParams(lp);
                }
            } else if (child instanceof ViewGroup) {
                purgeNativeChildrenRecursive((ViewGroup) child);
            }
        }
    }

    private void tryAttachToRoot(View rootView) {
        if (rootView == null) return;
        Context context = rootView.getContext();

        if (rootView instanceof ViewGroup) {
            purgeNativeChildrenRecursive((ViewGroup) rootView);
        }

        String[] candidateIds = new String[]{
            "system_icons", "status_bar_end_side_content", "statusIcons", "batteryRemainingIcon"
        };
        ViewGroup targetContainer = null;

        for (String idName : candidateIds) {
            int resId = context.getResources().getIdentifier(idName, "id", "com.android.systemui");
            if (resId != 0) {
                View found = rootView.findViewById(resId);
                if (found instanceof ViewGroup) {
                    targetContainer = (ViewGroup) found;
                    break;
                }
            }
        }

        if (targetContainer == null || targetContainer.findViewWithTag("circular_status_view") != null) return;

        targetContainer.setClipChildren(false);
        targetContainer.setClipToPadding(false);

        targetContainer.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override
            public void onChildViewAdded(View parent, View child) {
                if (!"circular_status_view".equals(child.getTag())
                        && (isBatteryRelatedView(child) || isSignalOrWifiView(child))) {
                    child.setVisibility(View.GONE);
                }
            }
            @Override
            public void onChildViewRemoved(View parent, View child) {}
        });

        CircularStatusView circularView = new CircularStatusView(context);
        circularView.setTag("circular_status_view");

        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.gravity = Gravity.CENTER_VERTICAL;
        lp.setMarginStart((int) (2 * density));
        lp.setMarginEnd((int) (2 * density));

        targetContainer.addView(circularView, lp);
        sActiveView = new WeakReference<>(circularView);
        bindSystemData(context, circularView);
    }

    @SuppressLint("MissingPermission")
    private void bindSystemData(Context context, final CircularStatusView view) {
        try {
            // 1. 电池电量与充电状态监听
            context.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                    int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                    if (level >= 0 && scale > 0) view.batteryLevel = (level * 100) / scale;
                    boolean charging = (status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                        status == BatteryManager.BATTERY_STATUS_FULL);
                    view.post(() -> view.setChargingState(charging));
                }
            }, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));

            // 2. Wi-Fi 连接与强度监听
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            WifiManager wm = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            NetworkRequest req = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build();
            cm.registerNetworkCallback(req, new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    view.post(() -> { view.wifiConnected = true; view.invalidate(); });
                }
                @Override
                public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                    int rssi = caps.getSignalStrength();
                    int lvl = (rssi != SignalStrength.INVALID) ? wm.calculateSignalLevel(rssi) : 4;
                    view.post(() -> { view.wifiConnected = true; view.wifiLevel = lvl; view.invalidate(); });
                }
                @Override
                public void onLost(Network network) {
                    view.post(() -> { view.wifiConnected = false; view.wifiLevel = 0; view.invalidate(); });
                }
            });

            // 3. 动态 SIM 卡与实时信号/服务状态追踪
            SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            SignalTracker tracker = new SignalTracker(context, sm, tm, view);
            tracker.register();
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX 数据绑定异常: " + t.getMessage());
        }
    }

    private static class SignalTracker {
        private final Context context;
        private final SubscriptionManager sm;
        private final TelephonyManager tm;
        private final CircularStatusView view;
        private final List<ActiveSubBinding> activeBindings = new ArrayList<>();

        private static class ActiveSubBinding {
            final TelephonyManager subTm;
            final MySignalCallback callback;
            ActiveSubBinding(TelephonyManager subTm, MySignalCallback callback) {
                this.subTm = subTm;
                this.callback = callback;
            }
        }

        SignalTracker(Context context, SubscriptionManager sm, TelephonyManager tm, CircularStatusView view) {
            this.context = context;
            this.sm = sm;
            this.tm = tm;
            this.view = view;
        }

        @SuppressLint("MissingPermission")
        void register() {
            refreshSubscriptions();

            sm.addOnSubscriptionsChangedListener(context.getMainExecutor(), new SubscriptionManager.OnSubscriptionsChangedListener() {
                @Override
                public void onSubscriptionsChanged() {
                    refreshSubscriptions();
                }
            });

            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
            filter.addAction("android.intent.action.SIM_STATE_CHANGED");
            context.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    view.postDelayed(() -> refreshSubscriptions(), 300);
                }
            }, filter);
        }

        @SuppressLint("MissingPermission")
        synchronized void refreshSubscriptions() {
            for (ActiveSubBinding b : activeBindings) {
                try {
                    b.subTm.unregisterTelephonyCallback(b.callback);
                } catch (Throwable ignored) {}
            }
            activeBindings.clear();

            boolean airplaneOn = Settings.Global.getInt(
                    context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;

            List<SubscriptionInfo> subs = null;
            try {
                subs = sm.getActiveSubscriptionInfoList();
            } catch (Throwable t) {
                XposedBridge.log("CircularEvoX 获取 SIM 列表异常: " + t.getMessage());
            }

            if (subs == null || subs.isEmpty()) {
                view.post(() -> {
                    view.sim1Level = 0;
                    view.sim2Level = -1;
                    view.invalidate();
                });
                return;
            }

            Collections.sort(subs, (a, b) -> Integer.compare(a.getSimSlotIndex(), b.getSimSlotIndex()));

            int count = Math.min(2, subs.size());
            final int initSim1 = 0;
            final int initSim2 = (count >= 2) ? 0 : -1;
            view.post(() -> {
                view.sim1Level = initSim1;
                view.sim2Level = initSim2;
                view.invalidate();
            });

            for (int i = 0; i < count; i++) {
                final int slotIdx = i;
                int subId = subs.get(i).getSubscriptionId();
                TelephonyManager subTm = tm.createForSubscriptionId(subId);
                MySignalCallback cb = new MySignalCallback(view, slotIdx, airplaneOn);

                try {
                    ServiceState ss = subTm.getServiceState();
                    SignalStrength sig = subTm.getSignalStrength();
                    cb.updateImmediate(ss, sig);
                } catch (Throwable ignored) {}

                try {
                    subTm.registerTelephonyCallback(context.getMainExecutor(), cb);
                    activeBindings.add(new ActiveSubBinding(subTm, cb));
                } catch (Throwable ignored) {}
            }
        }
    }

    private static class MySignalCallback extends TelephonyCallback
            implements TelephonyCallback.SignalStrengthsListener, TelephonyCallback.ServiceStateListener {
        private final CircularStatusView view;
        private final int slotIdx;
        private boolean inService;
        private int lastLevel = 0;

        MySignalCallback(CircularStatusView view, int slotIdx, boolean airplaneOn) {
            this.view = view;
            this.slotIdx = slotIdx;
            this.inService = !airplaneOn;
        }

        void updateImmediate(ServiceState ss, SignalStrength sig) {
            if (ss != null) {
                inService = (ss.getState() == ServiceState.STATE_IN_SERVICE);
            }
            if (sig != null) {
                lastLevel = Math.max(0, Math.min(4, sig.getLevel()));
            }
            dispatchLevel();
        }

        @Override
        public void onServiceStateChanged(ServiceState serviceState) {
            inService = (serviceState != null && serviceState.getState() == ServiceState.STATE_IN_SERVICE);
            dispatchLevel();
        }

        @Override
        public void onSignalStrengthsChanged(SignalStrength signalStrength) {
            if (signalStrength != null) {
                lastLevel = Math.max(0, Math.min(4, signalStrength.getLevel()));
            }
            dispatchLevel();
        }

        private void dispatchLevel() {
            final int effectiveLevel = inService ? lastLevel : 0;
            view.post(() -> {
                if (slotIdx == 0) {
                    view.sim1Level = effectiveLevel;
                } else if (view.sim2Level >= 0) {
                    view.sim2Level = effectiveLevel;
                }
                view.invalidate();
            });
        }
    }
}
JAVA

echo "▶ [2/5] 编译资源..."
aapt2 compile --dir src/main/res -o build/res/res.zip
aapt2 link -o build/unaligned.apk \
    -I libs/android.jar \
    --manifest src/main/AndroidManifest.xml \
    build/res/res.zip

echo "▶ [3/5] 编译 Java..."
javac -source 17 -target 17 -d build/stub_classes $(find src/stub -name "*.java")
javac -source 17 -target 17 \
    -cp "libs/android.jar:build/stub_classes" \
    -d build/classes $(find src/main/java -name "*.java")

echo "▶ [4/5] 转换 DEX..."
d8 --lib libs/android.jar --output build/dex $(find build/classes -name "*.class")

echo "▶ [5/5] 签名输出并覆盖安装..."
cp build/dex/classes.dex build/apk_tmp/
cp -r src/main/assets build/apk_tmp/
(cd build/apk_tmp && jar uf ../unaligned.apk classes.dex assets/xposed_init)

apksigner sign --ks debug.keystore --ks-pass pass:android --out "$OUT_DIR/CircularEvoX.apk" build/unaligned.apk
su -c "/system/bin/pm install -r '$OUT_DIR/CircularEvoX.apk'"
echo "✅ 已输出至 $OUT_DIR/CircularEvoX.apk（包名: com.circular.evox, 版本: 1.0）并完成覆盖安装！"
