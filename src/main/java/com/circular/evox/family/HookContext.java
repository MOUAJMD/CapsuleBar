package com.circular.evox.family;

import com.circular.evox.core.CapsuleState;
import com.circular.evox.core.CapsuleViewManager;
import com.circular.evox.core.QsTileBridge;
import com.circular.evox.core.ViewMountHelper;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 传给每个 RomFamily 与 RomPatch 的运行上下文，封装公共核心组件与诊断统计。
 */
public final class HookContext {

    public final CapsuleState state;
    public final CapsuleViewManager viewManager;
    public final QsTileBridge tileBridge;
    public final ViewMountHelper mountHelper;
    public final HookDescriptor descriptor;
    public final Set<Class<?>> hookedClasses = new HashSet<>();

    private final Map<String, Integer> stageHits = new LinkedHashMap<>();

    public HookContext(CapsuleState state,
                       CapsuleViewManager viewManager,
                       QsTileBridge tileBridge,
                       ViewMountHelper mountHelper,
                       HookDescriptor descriptor) {
        this.state = state;
        this.viewManager = viewManager;
        this.tileBridge = tileBridge;
        this.mountHelper = mountHelper;
        this.descriptor = descriptor;
    }

    public void recordHit(String stage) {
        recordHits(stage, 1);
    }

    public void recordHits(String stage, int delta) {
        if (delta <= 0) return;
        Integer cur = stageHits.get(stage);
        stageHits.put(stage, (cur == null ? 0 : cur) + delta);
    }

    public String formatDiagnostics() {
        if (stageHits.isEmpty()) return "hits=none";
        StringBuilder sb = new StringBuilder("hits={");
        boolean first = true;
        for (Map.Entry<String, Integer> e : stageHits.entrySet()) {
            if (!first) sb.append(", ");
            sb.append(e.getKey()).append('=').append(e.getValue());
            first = false;
        }
        sb.append('}');
        return sb.toString();
    }
}
