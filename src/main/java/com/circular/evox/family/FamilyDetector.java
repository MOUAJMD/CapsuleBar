package com.circular.evox.family;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 派系探测器：按优先级依次探测 ClassLoader 中的特征类，选择最匹配的一套 RomFamily。
 *
 * 新增派系只需在此处 register() 一行即可，互不干扰。
 */
public final class FamilyDetector {

    private final List<RomFamily> families = new ArrayList<>();

    public FamilyDetector() {
        // 1. 厂商特化派系（优先匹配）
        register(new OplusFamily());
        register(new MiuiFamily());
        register(new OriginOsFamily()); // 空壳预留，填入特征类后自动激活

        // 2. Android 17+ Compose 派系
        register(new AospComposeFamily());

        // 3. 通用类原生 View 兜底派系（必须存在）
        register(new AospViewFamily());

        families.sort(Comparator.comparingInt(RomFamily::getPriority));
    }

    public void register(RomFamily family) {
        if (family != null) {
            families.add(family);
        }
    }

    public RomFamily detect(ClassLoader cl) {
        for (RomFamily f : families) {
            try {
                if (f.matches(cl)) {
                    return f;
                }
            } catch (Throwable ignored) {}
        }
        return new AospViewFamily();
    }
}
