package com.circular.evox.family;

/**
 * 厂商 / 渲染派系策略接口。
 * 启动时由 FamilyDetector 按优先级探测，命中后由该派系接管全部 SystemUI Hook。
 */
public interface RomFamily {

    /** 稳定标识（用于日志与诊断），如 "OplusFamily"、"MiuiFamily"、"AospComposeFamily" */
    String getId();

    /** 人类可读名称，如 "ColorOS / OxygenOS / RealmeUI" */
    String getDisplayName();

    /** 探测优先级（数值越小越先探测，AospViewFamily 作为兜底优先级最低） */
    int getPriority();

    /** 基于 ClassLoader 特征类（辅以系统属性）判断当前 SystemUI 是否属于该派系 */
    boolean matches(ClassLoader cl);

    /** 构建该派系专属的声明式类名与特征规则清单 */
    HookDescriptor buildDescriptor();

    /** 执行该派系的全部 Hook 阶段 */
    void installHooks(ClassLoader cl, HookContext ctx);
}
