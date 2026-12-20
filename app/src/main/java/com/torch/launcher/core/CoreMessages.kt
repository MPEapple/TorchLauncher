package com.torch.launcher.core

object CoreMessages {

    const val LOG_TAG = "[Torch] "

    fun log(msg: String): String = LOG_TAG + msg

    const val PREPARE_RUNTIME = "准备运行环境\n"
    const val LOAD_JRE_NATIVES = "加载 JRE 原生库\n"
    const val LOAD_RENDERER = "加载渲染器\n"
    fun workingDir(path: String) = "切换工作目录 $path\n"
    fun launchJvm(count: Int) = "启动 JVM，共 $count 个参数\n"
    fun launchFailed(type: String, message: String?) = "启动失败: $type: $message\n"
    fun classpathEntries(count: Int) = "classpath 条目 $count\n"
    fun extractPercent(percent: Int) = "[JRE] 解压 $percent%"

    fun emptyBody(url: String) = "空响应体 @ $url"
    fun lengthMismatch(done: Long, total: Long, url: String) = "长度不符 $done/$total @ $url"
    fun renameFailed(from: String, to: String) = "重命名失败 $from -> $to"
    const val ALL_MIRRORS_FAILED = "全部镜像失败"

    fun httpStatus(code: Int, url: String) = "HTTP $code @ $url"
    const val INCOMPLETE_DOWNLOAD = "分段未全部完成"
    const val LIBRARIES_FAILED = "依赖文件下载失败"
    const val ASSETS_FAILED = "资源文件下载失败"
    fun chunkFailed(start: Long, end: Long) = "分段失败 $start-$end"
    fun checksumMismatch(name: String) = "校验不通过 $name"
    fun taskFailed(url: String, reason: String?) = "下载失败 $url: $reason"

    fun loaderProfileFetching(loader: String) = "获取 $loader 配置"
    fun loaderLibraries(loader: String, count: Int) = "$loader 依赖 $count 个文件"
    fun loaderInstallerDownloading(loader: String) = "下载 $loader 安装器"
    fun missingInstallerProfile(path: String) = "安装包缺少 $path"
    const val NO_JAVA_FOR_FORGE = "找不到可用的 Java，无法执行 Forge 安装步骤"
    fun processorRunning(index: Int, total: Int) = "安装步骤 $index/$total"
    fun processorFailed(index: Int, code: Int) = "安装步骤 $index 失败，退出码 $code"
    fun processorCommand(name: String) = "执行 $name"
    fun downloadProgress(done: Int, total: Int) = "已下载 $done/$total"

    fun versionNotFound(id: String) = "找不到版本 $id"
    const val ARGUMENT_JSON_ONLY = "ArgumentNode 只支持 JSON"
    const val ARGUMENT_VALUE_MISSING = "arguments 项缺少 value"
    const val ARGUMENT_VALUE_UNSUPPORTED = "value 类型不支持"
    const val ARGUMENT_NODE_UNSUPPORTED = "arguments 项类型不支持"

    fun modpackMissing(field: String) = "不是整合包：$field"
    const val NOT_A_MODPACK = "认不出这个压缩包，没有 manifest.json 也没有 mods/"
    fun modpackDownloading(name: String) = "下载 $name"
    fun modpackExtracting(name: String) = "解压 $name"

    const val IMPORTED_SAVE_PREFIX = "导入存档-"
    const val IMPORTED_PACK_PREFIX = "导入整合包-"
    const val OPTIFINE_EMPTY = "未选择 OptiFine 版本"
    const val OPTIFINE_FETCH = "下载 OptiFine"
    const val OPTIFINE_FAILED = "OptiFine 下载失败"
}
