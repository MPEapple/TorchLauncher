package com.torch.launcher.core.download

import com.torch.launcher.core.CoreMessages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class DownloadQueue(
    private val downloader: FileDownloader,
    private val totalConcurrency: Int = DEFAULT_TOTAL_CONCURRENCY,
) {

    data class Item(
        val mirrors: List<String>,
        val target: File,
        val sha1: String? = null,
        val size: Long = 0,
        val name: String = target.name,
    )

    data class Report(
        val totalFiles: Int,
        val doneFiles: Int,
        val totalBytes: Long,
        val doneBytes: Long,
        val speed: Long,
        val current: String,
    ) {
        val fraction: Float
            get() = when {
                totalBytes > 0 -> (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
                totalFiles > 0 -> doneFiles.toFloat() / totalFiles
                else -> 0f
            }
    }

    suspend fun run(
        items: List<Item>,
        onReport: (Report) -> Unit = {},
    ): List<Pair<Item, String>> = coroutineScope {
        val unique = dedupe(items)
        val totalBytes = unique.sumOf { it.size }
        val doneBytes = AtomicLong(0)
        val doneFiles = AtomicInteger(0)
        val failures = ConcurrentHashMap<Item, String>()
        val meter = SpeedMeter()
        val total = Semaphore(totalConcurrency)
        val currentName = AtomicReference("")

        onReport(Report(unique.size, 0, totalBytes, 0, 0, ""))

        for (item in unique) {
            launch {
                total.withPermit {
                    currentName.set(item.name)
                    try {

                        if (item.target.isFile && item.target.length() > 0 &&
                            (item.size <= 0 || item.target.length() == item.size)
                        ) {
                            doneBytes.addAndGet(item.target.length())
                            doneFiles.incrementAndGet()
                            return@withPermit
                        }

                        downloader.download(item.mirrors, item.target, item.sha1, item.size) { delta ->
                            doneBytes.addAndGet(delta)
                            meter.add(delta)
                        }
                        doneFiles.incrementAndGet()
                    } catch (c: CancellationException) {
                        throw c
                    } catch (t: Throwable) {
                        failures[item] = t.message ?: t.javaClass.simpleName
                    } finally {
                        onReport(
                            Report(
                                totalFiles = unique.size,
                                doneFiles = doneFiles.get(),
                                totalBytes = totalBytes,
                                doneBytes = doneBytes.get(),
                                speed = meter.sample(),
                                current = currentName.get().ifBlank { item.name },
                            )
                        )
                    }
                }
            }
        }

        failures.map { (k, v) -> k to v }
    }

    private fun dedupe(items: List<Item>): List<Item> {
        val seen = HashSet<String>(items.size)
        val out = ArrayList<Item>(items.size)
        for (it in items) {
            val key = it.target.absolutePath
            if (seen.add(key)) out.add(it)
        }
        return out
    }

    suspend fun downloadOnce(url: String, target: File) {
        downloader.download(mirrors = listOf(url), target = target)
    }

    suspend fun downloadMirrors(urls: List<String>, target: File) {
        downloader.download(mirrors = urls, target = target)
    }

    companion object {
        const val DEFAULT_TOTAL_CONCURRENCY = 24
    }
}

suspend fun DownloadQueue.retryFailed(
    failed: List<Pair<DownloadQueue.Item, String>>,
    onReport: (DownloadQueue.Report) -> Unit = {},
): List<Pair<DownloadQueue.Item, String>> {
    val items = failed.map { it.first }
    if (items.isEmpty()) return emptyList()
    return run(items, onReport)
}
