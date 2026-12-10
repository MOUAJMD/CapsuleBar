# CapsuleBar 模块化架构说明（v74）

## 目录结构

- `com.circular.evox.MainHook`：唯一调度入口（~50 行），负责初始化核心层、探测派系、执行 Hook 并输出诊断日志。
- `com.circular.evox.core`（跨厂商公共层）：
  - `CapsuleState`：电量、省电、Wi-Fi、移动数据、VPN、双卡信号与 4G/5G 制式快照。
  - `CapsuleViewManager`：活跃胶囊管理、配置读写与热更新广播、反色与锁屏显隐同步。
  - `QsTileBridge`：快捷磁贴捕获、列表回复与点击触发。
  - `ViewMountHelper`：基于 `HookDescriptor` 的原生图标隐藏、豁免区判断与容器挂载。
- `com.circular.evox.family`（派系隔离层）：
  - `HookDescriptor`：声明式类名与特征规则清单。
  - `RomFamily` / `BaseViewFamily`：派系接口与 8 阶段通用 Hook 引擎。
  - `RomPatch`：魔改类原生局部自探测补丁接口。
  - `FamilyDetector`：按优先级探测 `ClassLoader` 特征类并选择派系。
  - `OplusFamily`：ColorOS / OxygenOS / RealmeUI。
  - `MiuiFamily`：MIUI / HyperOS。
  - `OriginOsFamily`：vivo / iQOO OriginOS。
  - `AospComposeFamily` + `ComposeBridge`：Android 17+ Compose 状态栏/锁屏/顶栏。
  - `AospViewFamily`：类原生 View 兜底派系（EvoX / LineageOS / crDroid 等）。

## 后续扩展方式

1. **魔改类原生只改了类名**：在 `AospViewFamily.buildDescriptor()` 中直接追加一行类名。
2. **魔改类原生改了局部结构/方法**：实现 `RomPatch` 并在 `AospViewFamily.getPatches()` 中注册。
3. **新增厂商派系（如 OriginOS / OneUI）**：填入 `OriginOsFamily`（或新建 `XxxFamily extends BaseViewFamily`），在 `FamilyDetector` 中注册即可。
