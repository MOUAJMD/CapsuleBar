package com.circular.evox;

import android.os.Build;
import android.os.Process;

import com.circular.evox.core.CapsuleState;
import com.circular.evox.core.CapsuleViewManager;
import com.circular.evox.core.QsTileBridge;
import com.circular.evox.core.ViewMountHelper;
import com.circular.evox.family.FamilyDetector;
import com.circular.evox.family.HookContext;
import com.circular.evox.family.HookDescriptor;
import com.circular.evox.family.RomFamily;

/**
 * CapsuleBar SystemUI 注入调度入口（模块化架构）。
 *
 * 流程：
 * 1. 初始化跨厂商核心层（CapsuleState / QsTileBridge / CapsuleViewManager）
 * 2. 通过 FamilyDetector 基于 ClassLoader 特征类自动命中派系
 * 3. 构建该派系专属 HookDescriptor 并执行隔离后的各阶段 Hook
 * 4. 输出一行派系与命中统计日志，便于排查各系统适配情况
 */
public class MainHook {

    private final CapsuleState state = new CapsuleState();
    private final QsTileBridge tileBridge = new QsTileBridge();
    private final CapsuleViewManager viewManager = new CapsuleViewManager(state, tileBridge);
    private final FamilyDetector detector = new FamilyDetector();

    public MainHook() {
        state.attachViewManager(viewManager);
    }

    public void onSystemUiLoaded(ClassLoader cl) {
        HookBridge.log("CapsuleBar v117 (v9.0 · API 101) LOADED pid=" + Process.myPid()
                + " sdk=" + Build.VERSION.SDK_INT + " brand=" + Build.BRAND);

        viewManager.loadRemoteConfig();

        try {
            RomFamily family = detector.detect(cl);
            HookDescriptor descriptor = family.buildDescriptor();
            ViewMountHelper mountHelper = new ViewMountHelper(viewManager, descriptor);
            viewManager.attachMountHelper(mountHelper);

            HookContext ctx = new HookContext(state, viewManager, tileBridge, mountHelper, descriptor);
            family.installHooks(cl, ctx);

            String familySummary = family.getId() + " (" + family.getDisplayName() + ") " + ctx.formatDiagnostics();
            HookBridge.setActiveFamilySummary(familySummary);
            HookBridge.log("CapsuleBar ACTIVE family=" + familySummary);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar 初始化异常: " + t);
        }
    }
}
