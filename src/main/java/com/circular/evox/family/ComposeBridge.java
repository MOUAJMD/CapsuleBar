package com.circular.evox.family;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;

import com.circular.evox.CircularStatusView;
import com.circular.evox.HookBridge;
import com.circular.evox.core.CapsuleViewManager;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Locale;

/**
 * Android 17+ Jetpack Compose AndroidView 反射桥接（独立封装，避免污染非 Compose 派系）。
 */
public final class ComposeBridge {

    private final HookContext ctx;

    private volatile Method androidViewMethod = null;
    private volatile Method function0InvokeMethod = null;
    private volatile Class<?> modifierCls = null;
    private volatile Class<?> composerCls = null;
    private volatile Object kotlinUnit = null;

    private volatile Object homeFactoryFn = null;
    private volatile Object homeUpdateFn = null;
    private volatile Object kgFactoryFn = null;
    private volatile Object kgUpdateFn = null;
    private volatile Object shadeFactoryFn = null;
    private volatile Object shadeUpdateFn = null;

    public ComposeBridge(HookContext ctx) {
        this.ctx = ctx;
    }

    public boolean init(ClassLoader cl) {
        if (androidViewMethod != null) return true;
        try {
            Class<?> avKt = HookBridge.findClassIfExists("androidx.compose.ui.viewinterop.AndroidView_androidKt", cl);
            Class<?> fn1Cls = HookBridge.findClassIfExists("kotlin.jvm.functions.Function1", cl);
            Class<?> fn0Cls = HookBridge.findClassIfExists("kotlin.jvm.functions.Function0", cl);
            Class<?> modCls = HookBridge.findClassIfExists("androidx.compose.ui.Modifier", cl);
            Class<?> compCls = HookBridge.findClassIfExists("androidx.compose.runtime.Composer", cl);
            Class<?> unitCls = HookBridge.findClassIfExists("kotlin.Unit", cl);
            if (avKt == null || fn1Cls == null || modCls == null || compCls == null || unitCls == null) return false;

            Method targetAv = null;
            for (Method m : avKt.getDeclaredMethods()) {
                if ("AndroidView".equals(m.getName()) && m.getParameterCount() == 6) {
                    Class<?>[] pts = m.getParameterTypes();
                    if (pts[0] == fn1Cls && pts[1] == modCls && pts[2] == fn1Cls
                            && pts[3] == compCls && pts[4] == int.class && pts[5] == int.class) {
                        targetAv = m;
                        break;
                    }
                }
            }
            if (targetAv == null) {
                HookBridge.log("CapsuleBar: AndroidView(6) method not found");
                return false;
            }
            targetAv.setAccessible(true);
            Field instField = unitCls.getDeclaredField("INSTANCE");
            instField.setAccessible(true);
            Object unitInst = instField.get(null);

            if (fn0Cls != null) {
                try {
                    Method inv0 = fn0Cls.getDeclaredMethod("invoke");
                    inv0.setAccessible(true);
                    function0InvokeMethod = inv0;
                } catch (Throwable ignored) {}
            }

            androidViewMethod = targetAv;
            modifierCls = modCls;
            composerCls = compCls;
            kotlinUnit = unitInst;

            homeFactoryFn = makeFactoryProxy(cl, fn1Cls, CapsuleViewManager.HOME_VIEW_TAG);
            homeUpdateFn = makeUpdateProxy(cl, fn1Cls, CapsuleViewManager.HOME_VIEW_TAG);
            kgFactoryFn = makeFactoryProxy(cl, fn1Cls, CapsuleViewManager.KG_VIEW_TAG);
            kgUpdateFn = makeUpdateProxy(cl, fn1Cls, CapsuleViewManager.KG_VIEW_TAG);
            shadeFactoryFn = makeFactoryProxy(cl, fn1Cls, CapsuleViewManager.SHADE_VIEW_TAG);
            shadeUpdateFn = makeUpdateProxy(cl, fn1Cls, CapsuleViewManager.SHADE_VIEW_TAG);
            return true;
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar initAndroidViewBridge fail: " + t);
            return false;
        }
    }

    public boolean isReady() {
        return androidViewMethod != null && composerCls != null && homeFactoryFn != null;
    }

    public boolean isShadeReady() {
        return androidViewMethod != null && composerCls != null && modifierCls != null && shadeFactoryFn != null;
    }

    public Object findComposerArg(Object[] args) {
        if (composerCls == null || args == null) return null;
        for (Object a : args) {
            if (composerCls.isInstance(a)) return a;
        }
        return null;
    }

    private Integer resolveTintFromIsAreaDark(Object isAreaDark, String slotTag) {
        if (isAreaDark == null) return null;
        try {
            android.graphics.Rect rect = ctx.viewManager.getSlotBoundsRect(slotTag);
            Method m = isAreaDark.getClass().getMethod("isDarkTheme", android.graphics.Rect.class);
            Object darkObj = m.invoke(isAreaDark, rect);
            if (darkObj instanceof Boolean) {
                return ((Boolean) darkObj) ? Color.WHITE : Color.BLACK;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private Integer resolveShadeAreaDarkTint(Object shadeVm) {
        if (shadeVm == null) return null;
        try {
            Object delegate = HookBridge.getObjectField(shadeVm, "isShadeAreaDark$delegate");
            Object stateObj = delegate;
            if (delegate != null) {
                Object inner = HookBridge.getObjectField(delegate, "$internalState");
                if (inner != null) stateObj = inner;
            }
            if (stateObj != null) {
                Method getVal = stateObj.getClass().getMethod("getValue");
                Object areaDark = getVal.invoke(stateObj);
                return resolveTintFromIsAreaDark(areaDark, CapsuleViewManager.SHADE_VIEW_TAG);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public void updateKeyguardTintFromArgs(Object[] args) {
        if (function0InvokeMethod == null || args == null) return;
        for (Object a : args) {
            if (a != null && a.getClass().getName().contains("Lambda")) {
                try {
                    Object res = function0InvokeMethod.invoke(a);
                    if (res instanceof Boolean) {
                        ctx.viewManager.updateKeyguardTint(((Boolean) res) ? Color.BLACK : Color.WHITE);
                        return;
                    }
                    Integer areaTint = resolveTintFromIsAreaDark(res, CapsuleViewManager.KG_VIEW_TAG);
                    if (areaTint != null) {
                        ctx.viewManager.updateKeyguardTint(areaTint);
                        return;
                    }
                } catch (Throwable ignored) {}
            }
        }
    }

    public void updateHomeTintFromArgs(Object[] args) {
        if (function0InvokeMethod == null || args == null) return;
        for (Object a : args) {
            if (a != null && a.getClass().getName().contains("Lambda")) {
                try {
                    Object res = function0InvokeMethod.invoke(a);
                    if (res instanceof Boolean) {
                        ctx.viewManager.updateHomeTint(((Boolean) res) ? Color.BLACK : Color.WHITE);
                        return;
                    }
                    Integer areaTint = resolveTintFromIsAreaDark(res, CapsuleViewManager.HOME_VIEW_TAG);
                    if (areaTint != null) {
                        ctx.viewManager.updateHomeTint(areaTint);
                        return;
                    }
                } catch (Throwable ignored) {}
            }
        }
    }

    public void updateShadeTintFromArgs(Object[] args) {
        if (args == null) return;
        boolean isTransparentHeader = false;
        Integer longTint = null;
        for (Object a : args) {
            if (a == null) continue;
            String cn = a.getClass().getName();
            if (cn.contains("ChipHighlightModel$Transparent")) {
                isTransparentHeader = true;
            }
            if (a instanceof Long) {
                long cv = (Long) a;
                if (cv != 0L) {
                    int argb = (int) (cv >>> 32);
                    if (Color.alpha(argb) > 0) {
                        longTint = argb;
                    }
                }
            }
        }
        Integer areaTint = (args.length > 0) ? resolveShadeAreaDarkTint(args[0]) : null;
        Integer resolved = isTransparentHeader
                ? (areaTint != null ? areaTint : longTint)
                : (longTint != null ? longTint : areaTint);
        if (resolved != null) {
            ctx.viewManager.updateShadeTint(resolved);
        }
    }

    public boolean invokeBatterySlot(Object composer, boolean isKeyguard) {
        if (!isReady() || composer == null) return false;
        try {
            Object factory = isKeyguard ? kgFactoryFn : homeFactoryFn;
            Object update = isKeyguard ? kgUpdateFn : homeUpdateFn;
            androidViewMethod.invoke(null, factory, null, update, composer, 0, 2);
            return true;
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar UnifiedBattery AndroidView fail: " + t);
            return false;
        }
    }

    public boolean invokeShadeSlot(Object composer) {
        if (!isShadeReady() || composer == null) return false;
        try {
            androidViewMethod.invoke(null, shadeFactoryFn, null, shadeUpdateFn, composer, 0, 2);
            return true;
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar ShadeHeader AndroidView fail: " + t);
            return false;
        }
    }

    private Object makeFactoryProxy(ClassLoader cl, Class<?> fn1Cls, final String tag) {
        return Proxy.newProxyInstance(cl, new Class<?>[]{fn1Cls}, new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                String mn = method.getName();
                if ("equals".equals(mn)) return proxy == (args != null && args.length > 0 ? args[0] : null);
                if ("hashCode".equals(mn)) return System.identityHashCode(proxy);
                if ("toString".equals(mn)) return "CapsuleBarFactory_" + tag;
                Context context = (args != null && args.length > 0 && args[0] instanceof Context) ? (Context) args[0] : null;
                return createComposeBatteryWrapper(context, tag);
            }
        });
    }

    private Object makeUpdateProxy(ClassLoader cl, Class<?> fn1Cls, final String tag) {
        final Object unit = kotlinUnit;
        return Proxy.newProxyInstance(cl, new Class<?>[]{fn1Cls}, new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                String mn = method.getName();
                if ("equals".equals(mn)) return proxy == (args != null && args.length > 0 ? args[0] : null);
                if ("hashCode".equals(mn)) return System.identityHashCode(proxy);
                if ("toString".equals(mn)) return "CapsuleBarUpdate_" + tag;
                if (args != null && args.length > 0) {
                    CircularStatusView cv = CapsuleViewManager.unwrapCapsuleView(args[0]);
                    if (cv != null) {
                        int wantTint = ctx.viewManager.resolveTintForTag(tag);
                        if (cv.tintColor != wantTint) {
                            cv.tintColor = wantTint;
                            cv.postInvalidate();
                        }
                        ctx.state.applySnapshotToView(cv);
                        cv.syncOffsetXLayout();
                    }
                }
                return unit;
            }
        });
    }

    private FrameLayout createComposeBatteryWrapper(Context context, String tag) {
        CapsuleViewManager vm = ctx.viewManager;
        vm.ensureControlReceiver(context);
        final CircularStatusView view = vm.createConfiguredView(context, tag);
        view.tintColor = vm.resolveTintForTag(tag);
        ctx.state.applySnapshotToView(view);

        FrameLayout wrapper = new FrameLayout(context) {
            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                if (view.getTranslationX() != 0f) {
                    view.setTranslationX(0f);
                }
            }
        };
        wrapper.setTag(CapsuleViewManager.COMPOSE_WRAPPER_TAG);
        wrapper.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        wrapper.setClipChildren(false);
        wrapper.setClipToPadding(false);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
        wrapper.addView(view, lp);
        view.syncOffsetXLayout();

        vm.registerAndBindView(context, view);
        if (CapsuleViewManager.HOME_VIEW_TAG.equals(tag)) {
            vm.setComposeHomeSlotMounted(true);
            CircularStatusView prev = vm.getPrimaryView();
            if (prev != null && prev != view) {
                ViewParent pp = prev.getParent();
                if (pp instanceof ViewGroup && !CapsuleViewManager.COMPOSE_WRAPPER_TAG.equals(((ViewGroup) pp).getTag())) {
                    ((ViewGroup) pp).removeView(prev);
                }
            }
            vm.setPrimaryView(view);
            wrapper.post(() -> protectComposeHostAncestors(wrapper));
        }
        HookBridge.log("CapsuleBar COMPOSE-SLOT-ATTACH tag=" + tag
                + " style=" + vm.getConfig().style + " offX=" + vm.getConfig().offsetXdp
                + " tint=" + Integer.toHexString(view.tintColor));
        return wrapper;
    }

    private void protectComposeHostAncestors(View wrapper) {
        try {
            ViewParent vp = wrapper.getParent();
            int depth = 0;
            while (vp instanceof View && depth < 5) {
                View pv = (View) vp;
                String cn = pv.getClass().getName().toLowerCase(Locale.US);
                boolean isHost = cn.contains("composeview")
                        || cn.contains("battery")
                        || CapsuleViewManager.HIDDEN_BATTERY_TAG.equals(pv.getTag());
                if (!isHost && pv.getId() != View.NO_ID && pv.getId() > 0) {
                    try {
                        String en = pv.getResources().getResourceEntryName(pv.getId()).toLowerCase(Locale.US);
                        if (en.contains("battery")) isHost = true;
                    } catch (Throwable ignored) {}
                }
                if (isHost) {
                    ctx.viewManager.markComposeHostView(pv);
                    if (CapsuleViewManager.HIDDEN_BATTERY_TAG.equals(pv.getTag())) {
                        pv.setTag(null);
                    }
                    if (pv.getAlpha() < 0.99f) pv.setAlpha(1f);
                    ViewGroup.LayoutParams hlp = pv.getLayoutParams();
                    if (hlp != null && (hlp.width == 0 || hlp.height == 0)) {
                        hlp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                        hlp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                        pv.setLayoutParams(hlp);
                    }
                    if (pv.getVisibility() != View.VISIBLE) {
                        pv.setVisibility(View.VISIBLE);
                    }
                }
                vp = pv.getParent();
                depth++;
            }
        } catch (Throwable ignored) {}
    }
}
