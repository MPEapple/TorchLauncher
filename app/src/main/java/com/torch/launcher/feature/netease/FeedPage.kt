package com.torch.launcher.feature.netease

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.torch.launcher.R
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.AppJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val NOTICE_URL = "https://raw.githubusercontent.com/57678989/TorchLauncher/main/notice.json"
private const val NOTICE_ASSET = "notice.json"

data class NoticeItem(val title: String, val body: String, val date: String)

@Composable
fun FeedPage() {
    var items by remember { mutableStateOf<List<NoticeItem>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }

    val context = LocalContext.current

    LaunchedEffect(retry) {
        items = null
        failed = false
        reason = ""
        val outcome = withContext(Dispatchers.IO) {
            runCatching { parse(AppGraph.http.getString(NOTICE_URL)) }
                .recoverCatching { parse(context.assets.open(NOTICE_ASSET).bufferedReader().use { it.readText() }) }
        }
        outcome.onSuccess { items = it }
            .onFailure {
                failed = true
                reason = it.message ?: it.javaClass.simpleName
            }
    }

    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.nt_feed),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp),
        )

        when {
            failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.feed_failed),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (reason.isNotBlank()) {
                        Text(
                            reason.take(120),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        stringResource(R.string.action_retry),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .clickable { retry++ },
                    )
                }
            }

            items == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.padding(8.dp), strokeWidth = 2.dp)
            }

            items.isNullOrEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.feed_empty),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items.orEmpty()) { n ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(n.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            if (n.date.isNotBlank()) {
                                Text(
                                    n.date,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (n.body.isNotBlank()) {
                                Text(
                                    n.body,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parse(text: String): List<NoticeItem> {
    val arr = AppJson
        .parseToJsonElement(text).jsonArray
    return arr.mapNotNull { el ->
        val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
        NoticeItem(
            title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            body = o["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            date = o["date"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }
}
