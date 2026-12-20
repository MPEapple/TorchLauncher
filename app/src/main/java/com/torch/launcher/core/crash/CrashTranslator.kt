package com.torch.launcher.core.crash

/**
 * 把崩溃日志里冷冰冰的异常翻译成用户能看懂的诊断。
 *
 * 这里刻意不依赖 Android / Compose，方便在 JVM 单测里直接验证规则。
 */

enum class CrashConfidence {
    HIGH,
    MEDIUM,
    LOW,
}

data class CrashDiagnosis(
    val summary: String,
    val reason: String,
    val suspect: String? = null,
    val causes: List<String> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val confidence: CrashConfidence = CrashConfidence.MEDIUM,
)

object CrashTranslator {

    private data class Context(
        val headline: String,
        val stackText: String,
        val text: String,
        val javaVersion: String?,
        val allocatedMb: Int?,
        val modCount: Int?,
        val suspect: String?,
    ) {
        val lowerText: String = text.lowercase()
        val lowerHeadline: String = headline.lowercase()
    }

    private data class Rule(
        val matches: (Context) -> Boolean,
        val build: (Context) -> CrashDiagnosis,
    )

    fun translate(report: CrashAnalyzer.Report): CrashDiagnosis {
        val ctx = Context(
            headline = report.headline,
            stackText = report.stack.joinToString("\n"),
            text = report.text,
            javaVersion = report.javaVersion,
            allocatedMb = report.allocatedMb,
            modCount = report.modCount,
            suspect = suspectFrom(report),
        )
        return rules.firstOrNull { it.matches(ctx) }
            ?.build
            ?.invoke(ctx)
            ?: fallback(ctx)
    }

    private val rules: List<Rule> = listOf(
        Rule(
            matches = { it.lowerText.contains("outofmemoryerror") || it.lowerText.contains("java heap space") },
            build = { ctx ->
                val mem = ctx.allocatedMb?.let { "当前分配上限是 ${it}MB；" }.orEmpty()
                CrashDiagnosis(
                    summary = "内存不够用了",
                    reason = "${mem}游戏在申请内存时被系统拒绝，通常会让启动直接中断。",
                    suspect = ctx.suspect,
                    causes = listOfNotNull(
                        "分配内存上限偏低",
                        if (ctx.modCount != null) "实例里装了 ${ctx.modCount} 个模组，占用可能偏高" else "模组或资源包占用偏高",
                        "设备后台应用占了不少内存",
                    ),
                    suggestions = listOf(
                        "在实例设置里把分配内存稍微调高，别超过设备可用内存",
                        "关掉后台应用后再启动",
                        "先禁用大型资源包或新增模组，确认是不是它们把内存吃满了",
                    ),
                    confidence = CrashConfidence.HIGH,
                )
            },
        ),
        Rule(
            matches = { it.lowerText.contains("unsupportedclassversionerror") },
            build = { ctx ->
                val java = ctx.javaVersion?.let { "当前运行时是 $it；" }.orEmpty()
                CrashDiagnosis(
                    summary = "Java 版本太低了",
                    reason = "${java}有 class 文件是用更高版本的 Java 编译的，当前运行时加载不了。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "模组要求 Java 17 或更高，但实例绑定的 JRE 偏旧",
                        "下载到了面向更高版本 Java 的模组文件",
                    ),
                    suggestions = listOf(
                        "在实例设置里切换到 Java 17 / 21（按模组说明选择）",
                        "确认下载的是 Java 版模组，不是基岩版插件",
                        "切换 JRE 后重新启动实例",
                    ),
                    confidence = CrashConfidence.HIGH,
                )
            },
        ),
        Rule(
            matches = {
                it.lowerText.contains("nodedependencyfoundexception") ||
                    it.lowerText.contains("classnotfoundexception") ||
                    it.lowerText.contains("noclassdeffounderror") ||
                    it.lowerText.contains("missing dependency") ||
                    it.lowerText.contains("requires mod")
            },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "好像缺了某个前置模组",
                    reason = "游戏找到了一个模组，但它依赖的另一个模组不在实例里，或者依赖文件已经损坏。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "没有安装日志里提到的前置模组",
                        "前置模组版本和当前游戏版本不匹配",
                        "模组 jar 下载不完整，里面少了类文件",
                    ),
                    suggestions = listOf(
                        "按日志里的 mod id 安装对应前置",
                        "检查前置模组是否支持当前 MC 版本和加载器",
                        "重新下载这个模组文件，再放进 mods 目录",
                    ),
                    confidence = CrashConfidence.HIGH,
                )
            },
        ),
        Rule(
            matches = { it.lowerText.contains("duplicate mod") || it.lowerText.contains("already present") },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "同一个模组装了两份",
                    reason = "加载器发现了重复的同 id 模组，不知道该用哪一个，于是直接停下了。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "mods 目录里同时放了同名模组的不同版本",
                        "整合包解压时原有模组没清干净",
                    ),
                    suggestions = listOf(
                        "在模组列表里删除重复项，只保留一个版本",
                        "重新导入整合包，避免和旧文件混在一起",
                    ),
                    confidence = CrashConfidence.HIGH,
                )
            },
        ),
        Rule(
            matches = {
                it.lowerText.contains("modfileexception") ||
                    it.lowerText.contains("loadingmodlistexception") ||
                    it.lowerText.contains("failed to load mod file")
            },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "Forge 没能读懂这个模组文件",
                    reason = "加载器在解析模组的文件清单或元数据时被挡住了，游戏还没真正开始加载。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "jar 里缺少 Forge 需要的元数据",
                        "文件下载不完整，或者根本不是 jar 格式",
                        "模组要求的 Forge 版本和实例不一致",
                    ),
                    suggestions = listOf(
                        "删除这个模组文件后重新下载",
                        "确认实例使用的 Forge 版本与模组要求一致",
                        "把可疑模组暂时移出 mods 目录，确认是不是它",
                    ),
                    confidence = CrashConfidence.MEDIUM,
                )
            },
        ),
        Rule(
            matches = {
                it.lowerText.contains("mixinapplyerror") ||
                    it.lowerText.contains("mixinconfigurationexception") ||
                    (it.lowerText.contains("mixin") &&
                        (it.lowerText.contains("failed") || it.lowerText.contains("conflict")))
            },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "模组之间的补丁打架了",
                    reason = "Mixin 在往游戏代码里插补丁时失败，通常是两个模组改了同一处，或模组和游戏版本不匹配。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "两个模组修改了同一段游戏代码",
                        "模组使用的映射和当前 MC 版本不同",
                        "加载器版本偏旧，不认识新的 mixin 写法",
                    ),
                    suggestions = listOf(
                        "把加载器和相关模组都更新到配套版本",
                        "先禁用最近新增的模组，定位是哪两个在打架",
                        "在日志里搜索 mixin 目标类名，发给模组作者",
                    ),
                    confidence = CrashConfidence.MEDIUM,
                )
            },
        ),
        Rule(
            matches = {
                it.lowerText.contains("nosuchmethoderror") ||
                    it.lowerText.contains("nosuchfielderror")
            },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "模组调用了不存在的方法",
                    reason = "代码想调用一个方法或字段，但当前加载的版本里已经没有它了，典型的版本错配。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "模组和它的前置不是同一套版本",
                        "同一个库在实例里出现了多个版本",
                        "模组还没适配当前 Minecraft 版本",
                    ),
                    suggestions = listOf(
                        "把日志里提到的模组和前置一起更新到配套版本",
                        "检查 mods 目录里有没有重复的库文件",
                        "必要时回退到实例原本支持的模组版本",
                    ),
                    confidence = CrashConfidence.MEDIUM,
                )
            },
        ),
        Rule(
            matches = {
                it.lowerText.contains("modloadingexception") ||
                    it.lowerText.contains("failed to load mod") ||
                    it.lowerText.contains("incompatible") ||
                    it.lowerText.contains("wrong minecraft version")
            },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "模组和游戏版本对不上",
                    reason = "某个模组声明支持的游戏版本或加载器与当前实例不一致，加载阶段被拦下了。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "模组是为别的 MC 版本编译的",
                        "模组要求的加载器（Fabric / Forge / NeoForge）和实例不同",
                        "一次装了太多模组，其中有一个拖垮了整体",
                    ),
                    suggestions = listOf(
                        "换用与当前 MC 版本一致的模组版本",
                        "确认实例的加载器类型和模组要求一致",
                        "先只留新加的模组逐个启动，定位是谁在捣乱",
                    ),
                    confidence = CrashConfidence.MEDIUM,
                )
            },
        ),
        Rule(
            matches = {
                it.lowerText.contains("glfw") ||
                    it.lowerText.contains("opengl") ||
                    it.lowerText.contains("lwjgl") ||
                    it.lowerText.contains("egl")
            },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "画面渲染没能启动",
                    reason = "图形接口初始化失败，游戏还没进世界就停在了黑屏前的那一步。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "当前渲染器和设备兼容性不好",
                        "设备不支持所需的 OpenGL ES 版本",
                        "其他应用正占着图形资源",
                    ),
                    suggestions = listOf(
                        "在设置里换一个渲染器试试",
                        "关闭其他占用 GPU 的应用后重启",
                        "确认系统 WebView / 图形驱动是最新的",
                    ),
                    confidence = CrashConfidence.MEDIUM,
                )
            },
        ),
        Rule(
            matches = { it.lowerText.contains("unsatisfiedlinkerror") },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "少了一块运行时的零件",
                    reason = "有一段本地代码（.so）没找到或加载失败，通常是运行时资源不完整。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "安装包里的运行时文件缺失",
                        "设备架构与运行时不匹配",
                    ),
                    suggestions = listOf(
                        "重新安装火把或修复运行时组件",
                        "确认使用的是 arm64 版本安装包",
                        "重启设备后再试一次",
                    ),
                    confidence = CrashConfidence.HIGH,
                )
            },
        ),
        Rule(
            matches = {
                it.lowerText.contains("zipexception") ||
                    it.lowerText.contains("eofexception") ||
                    it.lowerText.contains("checksum") ||
                    it.lowerText.contains("corrupt")
            },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "有个文件可能是坏的",
                    reason = "读取压缩包或存档时数据对不上，常见于下载中断或传输过程中损坏。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "模组 / 资源包没下载完整",
                        "存档文件在拷贝时损坏",
                    ),
                    suggestions = listOf(
                        "删除对应文件后重新下载",
                        "如果涉及存档，先备份再尝试修复",
                        "检查设备剩余存储空间是否足够",
                    ),
                    confidence = CrashConfidence.MEDIUM,
                )
            },
        ),
        Rule(
            matches = {
                it.lowerText.contains("filenotfoundexception") ||
                    it.lowerText.contains("accessdeniedexception") ||
                    it.lowerText.contains("permission denied")
            },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "游戏找不到或打不开文件",
                    reason = "启动时需要读取某个文件或目录，但路径不存在、被占用，或者当前没有权限。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "实例目录被移动或删掉了文件",
                        "存储权限不足，或分区处于只读状态",
                        "文件正被其他应用占用",
                    ),
                    suggestions = listOf(
                        "确认实例目录完整，最近没有搬动过它",
                        "检查火把的存储权限和剩余空间",
                        "重启设备后再启动一次",
                    ),
                    confidence = CrashConfidence.MEDIUM,
                )
            },
        ),
        Rule(
            matches = { it.lowerText.contains("stackoverflowerror") },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "配置或模组逻辑绕进死循环了",
                    reason = "调用一层套一层停不下来，把栈空间吃光了。常见于配置递归、模组互相调用或渲染后处理。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "某个模组的配置项自己引用了自己",
                        "两个模组互相触发形成循环",
                        "Java 栈空间偏小（相对少见）",
                    ),
                    suggestions = listOf(
                        "先备份，再重置最近改过的模组配置",
                        "逐个禁用最近新增的模组定位来源",
                        "如果日志里反复出现同一段堆栈，把它发给模组作者",
                    ),
                    confidence = CrashConfidence.MEDIUM,
                )
            },
        ),
        Rule(
            matches = { it.lowerText.contains("classcastexception") },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "两个模组对同一个对象理解不一致",
                    reason = "代码把一个对象当成了另一种类型来用，通常是模组之间对同一份数据做了不兼容的修改。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "两个模组同时改了玩家的数据或界面元素",
                        "模组版本和当前游戏版本错配",
                        "混装了不同加载器的模组",
                    ),
                    suggestions = listOf(
                        "回想最近一起安装的模组，逐个禁用定位",
                        "确认模组都是给同一个加载器和 MC 版本准备的",
                        "把冲突双方更新到最新兼容版本",
                    ),
                    confidence = CrashConfidence.MEDIUM,
                )
            },
        ),
        Rule(
            matches = { it.lowerText.contains("nullpointerexception") },
            build = { ctx ->
                CrashDiagnosis(
                    summary = "代码撞上了一个空值",
                    reason = "某个模组或游戏逻辑拿到了预期之外的数据，直接崩了。这类问题通常要看调用栈才准。",
                    suspect = ctx.suspect,
                    causes = listOf(
                        "模组配置里少了必要字段",
                        "两个模组互相改了对方的数据",
                        "模组本身在这个版本有 bug",
                    ),
                    suggestions = listOf(
                        "看看下面的嫌疑对象，尝试更新或临时移除它",
                        "备份存档后重置该模组的配置文件",
                        "把诊断和原始日志一起发给模组作者",
                    ),
                    confidence = CrashConfidence.LOW,
                )
            },
        ),
    )

    private fun fallback(ctx: Context): CrashDiagnosis = CrashDiagnosis(
        summary = "这份日志还没被火把看懂",
        reason = "没有匹配到已知模式，但原始调用栈在下面，通常能看出是谁触发的。",
        suspect = ctx.suspect,
        causes = listOf("可能是新模组、少见冲突，或这份日志不是标准崩溃报告"),
        suggestions = listOf(
            "把诊断和原始日志一起分享给模组作者",
            "先禁用最近新增的模组，再启动试试",
        ),
        confidence = CrashConfidence.LOW,
    )

    private fun suspectFrom(report: CrashAnalyzer.Report): String? {
        val modId = Regex("""Mod id: ['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
            .find(report.headline)
            ?.groupValues
            ?.getOrNull(1)
        if (!modId.isNullOrBlank()) return modId

        val frame = Regex("""at\s+([\w.$]+)""")
        for (line in report.stack) {
            val clazz = frame.find(line)?.groupValues?.getOrNull(1) ?: continue
            if (IGNORED_PREFIXES.any { clazz.startsWith(it) }) continue
            val parts = clazz.split('.').filter { it.isNotBlank() }
            if (parts.size < 3) continue
            return parts.dropLast(1).take(3).joinToString(".")
        }
        return null
    }

    private val IGNORED_PREFIXES = listOf(
        "java.",
        "javax.",
        "kotlin.",
        "net.minecraft.",
        "com.mojang.",
        "org.lwjgl.",
        "org.apache.",
        "org.spongepowered.",
        "cpw.mods.",
        "net.fabricmc.",
        "io.netty.",
    )
}
