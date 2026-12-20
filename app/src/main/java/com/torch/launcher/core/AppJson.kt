package com.torch.launcher.core

import kotlinx.serialization.json.Json

/**
 * 全仓统一的 JSON 配置。
 *
 * 早期各文件各自 `Json { ignoreUnknownKeys = true; isLenient = true }`，共 20 余处重复，
 * 改一处容错策略要全仓找。统一收口在这里。
 */
val AppJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/** 需要人读/需要 diff 的 JSON（备份索引、导出布局）。 */
val AppJsonPretty: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    prettyPrint = true
}
