package com.circular.evox.family;

/**
 * 轻量级魔改补丁接口：
 * 用于处理“某类原生 90% 遵循 AOSP 规范、仅局部 1~2 处魔改结构/方法”的场景。
 * 每个补丁独立探测自身特征类是否存在；不存在时静默跳过，零副作用。
 */
public interface RomPatch {

    String getName();

    boolean matches(ClassLoader cl);

    void apply(ClassLoader cl, HookContext ctx);
}
