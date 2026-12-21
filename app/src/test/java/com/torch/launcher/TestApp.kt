package com.torch.launcher

import android.app.Application

/**
 * 渲染测试专用 Application：不跑 TorchApp.onCreate 里的 MMKV/native 初始化，
 * Robolectric 在 JVM 上没有这些 .so，用空 Application 绕开即可。
 */
class TestApp : Application()
