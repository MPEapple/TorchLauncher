package com.torch.launcher.core.install

enum class InstallStage {
    Resolve,
    Libraries,
    Client,
    Assets,
    Natives,
    Done,
}

data class InstallProgress(
    val stage: InstallStage,
    val detail: String = "",
    val done: Int = 0,
    val total: Int = -1,
    val bytesDone: Long = 0,
) {
    val fraction: Float
        get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
}
