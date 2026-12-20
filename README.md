# 火把

Minecraft Java 版 Android 启动器（arm64，横屏）。Compose 界面，运行时桥接层基于 Fold Craft Launcher。

## 命名对照

| 项目 | 值 |
| --- | --- |
| 应用名 | 火把 |
| applicationId / namespace | `com.torch.launcher` |
| Kotlin 包根 | `com.torch.launcher` |
| 工程名 | `TorchLauncher` |
| 版本 | 2.0.0 (versionCode 2) |
| 日志前缀 | `[Torch] ` |

## 包结构

```
com.torch.launcher
├── core            常量、设置、路径、网络、版本解析、安装、运行时、实例、模组、存档
├── ui              MainScreen / VersionPickerDialog / theme
├── feature         home / versions / detail / game / settings
└── MainActivity, TorchApp
```

`core` 内部分层：`network`（镜像与 HTTP）、`version`（清单与继承合并）、`install`（下载与校验）、`runtime`（JRE、环境变量、参数、启动）、`instance` / `mod` / `save`。

## 不能改名的包

以下包的名称被 native 层按字符串硬绑定，改名会导致 JNI 找不到符号：

- `com.tungsten.fclauncher.bridge` — `libpojavexec.so` 导出的 `Java_com_tungsten_fclauncher_bridge_FCLBridge_*`
- `org.lwjgl.glfw.CallbackBridge` — native 按类名反射查找
- `org.libsdl.app` — `libSDL2.so` / `libSDL3.so` 的 JNI 入口
- `com.oracle.dalvik.VMLauncher` — JVM 启动入口

这些是上游 FCL 的原样文件，不属于本项目命名空间。

## 构建

需要 JDK 17、Android SDK 35、Gradle 8.9。`app/src/main/jniLibs/arm64-v8a` 与 `app/src/main/assets/runtime` 是运行时资源，体积约 140 MB。

## 许可

运行时桥接层与图形层来自 Fold Craft Launcher（GPLv3）。分发时须遵守 GPLv3。
