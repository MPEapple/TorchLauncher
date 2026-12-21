# 火把启动器 / Torch Launcher

一个跑在 Android（arm64）上的 Minecraft Java 版启动器。自带 JRE、支持模组加载器、联机大厅和手机本地开服。

A Minecraft Java Edition launcher for Android (arm64). Bundles its own JRE, supports mod loaders,
an online lobby, and hosting a server directly on the phone.

---

## 功能 / Features

- **游戏安装**：下载原版 / Fabric / Forge / OptiFine，带 SHA-1 校验与断点续传。
  Install vanilla / Fabric / Forge / OptiFine with SHA-1 verification and resumable downloads.
- **下载镜像**：默认 BMCLAPI，失败降级到 CERNET、Mojang 官方；模组、光影、资源包走 MCIM 镜像。
  BMCLAPI by default, falling back to CERNET and Mojang; mods, shaders, resource packs via MCIM.
- **多账号**：微软正版、外置登录（Yggdrasil）、离线账号，按账号类型自动换肤。
  Microsoft, Yggdrasil and offline accounts, with skin sync per account type.
- **联机大厅**：房间、准备、开局、好友、邀请、聊天。只做信令，游戏流量交给 P2P。
  Rooms, ready/start, friends, invites, chat. Signalling only; game traffic goes over P2P.
- **手机开服**：下载服务端核心、同意 EULA、用内置 JRE 启动，同一 WiFi 下可连。
  Download a server core, accept the EULA, launch with the bundled JRE, join over the same WiFi.
- **内置 JRE**：自带 Java 8 / 17 / 21 / 25（arm64），按 MC 版本自动选择。
  Ships Java 8 / 17 / 21 / 25 for arm64, selected per Minecraft version.
- **触控操控**：自绘输入桥与可编辑按键布局，适配手机操作。
  Custom touch input bridge and editable control layouts.
- **崩溃分析**：读取崩溃日志，给出可读的排查线索。
  Reads crash logs and turns them into readable hints.

## 技术栈 / Tech stack

Kotlin · Jetpack Compose · Material 3 · Coroutines / Flow · OkHttp · kotlinx.serialization ·
Coil 3 · MMKV · C / JNI（VMLauncher、触控与渲染桥）。Android minSdk 26 / targetSdk 35。

## 命名对照 / Naming

| 项 / Item | 值 / Value |
| --- | --- |
| 应用名 / App name | 火把 / Torch |
| applicationId / namespace | `com.torch.launcher` |
| Kotlin 包根 / Package root | `com.torch.launcher` |
| 版本 / Version | 2.0.2 (versionCode 202) |
| 日志前缀 / Log prefix | `[Torch] ` |

## 项目结构 / Layout

```
com.torch.launcher
├── core       常量、设置、路径、网络、版本、安装、运行时、实例、模组、存档、大厅、开服
├── feature    首页、游戏、下载、联机、好友、皮肤、设置等界面
├── ui         MainScreen / 导航 / 主题
└── MainActivity, TorchApp
```

`core` 的每个子目录负责一块能力，`AppGraph.kt` 统一装配依赖。
Each subfolder under `core` owns one capability; `AppGraph.kt` wires them together.

## 不能改名的包 / Packages you must not rename

以下包被 native 层按字符串硬绑定，改名会导致 JNI 找不到符号：
These packages are hard-bound by name in native code; renaming breaks JNI lookup:

- `com.tungsten.fclauncher.bridge` — `libpojavexec.so` 导出的 `Java_com_tungsten_fclauncher_bridge_FCLBridge_*`
- `org.lwjgl.glfw.CallbackBridge` — native 按类名反射查找 / reflective lookup by class name
- `org.libsdl.app` — `libSDL2.so` / `libSDL3.so` 的 JNI 入口 / JNI entry point
- `com.oracle.dalvik.VMLauncher` — JVM 启动入口 / JVM launch entry

这些是上游原样文件，不属于本项目命名空间。
These are upstream files kept as-is, outside this project's namespace.

## 构建 / Build

需要 JDK 17、Android SDK 35、Gradle 8.9。`app/src/main/jniLibs/arm64-v8a` 与
`app/src/main/assets/runtime` 是运行时资源，体积约 140 MB。

Requires JDK 17, Android SDK 35, Gradle 8.9. Runtime assets under
`app/src/main/jniLibs/arm64-v8a` and `app/src/main/assets/runtime` are about 140 MB.

```bash
./gradlew assembleDebug   # 开发包，不混淆不加密 / debug, no obfuscation
./gradlew test            # 单元测试 / unit tests
```

项目 Apache-2.0 全开源，源码公开可见，混淆与加密无意义；debug 与 release 均不启用 R8，保持代码可读、便于排查。
The project is Apache-2.0 open source; obfuscation and encryption add no value. Both debug and release builds skip R8 to keep code readable and debuggable.

## 签名密钥 / Signing keys

发布签名密钥**不随源码分发**，本仓库（含构建配置）不含任何 keystore、口令或签名配置，
也不提供密钥供第三方签名。签名只在私有环境临时进行，密钥存于私有仓库，构建后即从工作区清除。

Release signing keys are **never distributed with the source**. This repository contains no keystore,
password, or signing configuration, and provides no keys for third-party signing. Signing happens
temporarily in a private environment; keys live in a private repository and are purged from the
workspace after each build.

## 许可 / License

本项目采用 Torch Open License v1.0：以 Apache License 2.0 为基底，第 1 至 9 节逐字沿用，
另加第 10 节，限制自动化系统与人工智能程序在未经书面许可的情况下使用、参考或衍生本作品。
全文见 [LICENSE](LICENSE)。

Licensed under the Torch Open License v1.0, based on Apache License 2.0 with an
additional section 10 restricting use by automated systems and artificial-intelligence
programs without prior written permission. See [LICENSE](LICENSE).

启动桥接层与图形运行时基于 Amethyst（LGPL-3.0）及自研实现，未使用 GPL 代码。
The launch bridge and graphics runtime are based on Amethyst (LGPL-3.0) plus our own code; no GPL code is used.

联机服务端为私有部署，不随客户端分发。
The lobby server is deployed privately and is not distributed with the client.

第三方组件（Amethyst / EasyTier / Pojav / LWJGL 及各渲染器）的版权与许可声明，
统一见应用内「设置 → 关于 → 开源许可」。
Attributions for third-party components live in the app under Settings → About → Open source licenses.

## 说明 / Notes

持续开发中，部分功能（如实时服务器控制台）尚未实现，界面里已如实标注。
Work in progress; some features (e.g. a live server console) are not implemented and are labelled as such.

开服的进程保活、native 启动依赖具体机型，需真机验证。
Server keep-alive and native launch depend on the device and need on-device testing.
