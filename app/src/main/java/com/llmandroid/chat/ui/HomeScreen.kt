@file:OptIn(ExperimentalFoundationApi::class)

package com.llmandroid.chat.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.llmandroid.chat.AppViewModel
import com.llmandroid.chat.ModelItem
import com.llmandroid.chat.ModelStatus

private sealed interface HomeDialog {
    data class Download(val item: ModelItem) : HomeDialog
    data class Cancel(val item: ModelItem) : HomeDialog
    data class Delete(val item: ModelItem) : HomeDialog
    data object About : HomeDialog
}

@Composable
fun HomeScreen(vm: AppViewModel) {
    val stats by vm.deviceStats.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<HomeDialog?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importModel)
    }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val ready = vm.models.filter { it.status == ModelStatus.Ready }
    val loading = vm.models.filter { it.status is ModelStatus.Downloading }
    val remote = vm.models.filter { it.status == ModelStatus.NotDownloaded }

    fun open(item: ModelItem) {
        when (item.status) {
            ModelStatus.Ready -> vm.openSetup(item)
            ModelStatus.NotDownloaded -> dialog = HomeDialog.Download(item)
            is ModelStatus.Downloading -> dialog = HomeDialog.Cancel(item)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = top + 8.dp, bottom = bottom + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    CircleButton(Icons.Filled.Menu, "Menu", { menu = true })
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Color.White) {
                        DropdownMenuItem(
                            text = { Text("Nhập tệp GGUF từ máy") },
                            leadingIcon = { Icon(Icons.Outlined.FolderOpen, null, tint = BlueInk) },
                            onClick = { menu = false; picker.launch(arrayOf("*/*")) },
                        )
                        DropdownMenuItem(
                            text = { Text("Làm mới danh sách") },
                            leadingIcon = { Icon(Icons.Outlined.Refresh, null, tint = GreenInk) },
                            onClick = { menu = false; vm.refresh() },
                        )
                        DropdownMenuItem(
                            text = { Text("Giới thiệu") },
                            leadingIcon = { Icon(Icons.Outlined.Info, null, tint = YellowInk) },
                            onClick = { menu = false; dialog = HomeDialog.About },
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                DeviceChip(stats)
            }
        }
        item {
            Row(Modifier.padding(top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo(52.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("AI Chat", style = MaterialTheme.typography.headlineMedium, color = Ink, fontWeight = FontWeight.Medium)
                    Text(
                        "Chạy hoàn toàn trên máy · RAM ${fmtGb(stats.totalRamBytes)} GB",
                        style = MaterialTheme.typography.bodyMedium, color = Muted,
                    )
                }
            }
        }
        vm.importProgress?.let { p ->
            item {
                Column(Modifier.fillMaxWidth().glass().padding(16.dp)) {
                    Text("Đang nhập tệp…", style = MaterialTheme.typography.labelLarge, color = Ink)
                    Spacer(Modifier.height(8.dp))
                    val m = Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                    if (p < 0) LinearProgressIndicator(m, color = DriveBlue, trackColor = DriveBlue.copy(alpha = 0.15f))
                    else LinearProgressIndicator(
                        progress = { p }, modifier = m, color = DriveBlue, trackColor = DriveBlue.copy(alpha = 0.15f),
                    )
                }
            }
        }
        section("Đã tải về", "Chạm để trò chuyện, giữ để xoá", ready) { item ->
            ModelCard(item, stats.totalRamBytes, { open(item) }, { dialog = HomeDialog.Delete(item) })
        }
        section("Đang tải", null, loading) { item -> ModelCard(item, stats.totalRamBytes, { open(item) }, {}) }
        section("Có thể tải", "Mô hình mở, tải trực tiếp từ Hugging Face", remote) { item ->
            ModelCard(item, stats.totalRamBytes, { open(item) }, {})
        }
        item {
            Text(
                "Cũng có thể chép tệp .gguf bằng adb vào\n/sdcard/Android/data/com.llmandroid.chat/files/models/",
                Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = Muted,
            )
        }
    }

    when (val d = dialog) {
        is HomeDialog.Download -> ConfirmDialog(
            title = "Tải ${d.item.title}?",
            text = "Bản ${d.item.quant}, dung lượng ${fmtBytes(d.item.sizeBytes)}. Nên dùng Wi-Fi. " +
                "Tệp được tải bằng trình tải xuống của hệ thống nên vẫn tiếp tục khi bạn thoát app.",
            confirm = "Tải về", onConfirm = { vm.download(d.item) }, onDismiss = { dialog = null },
        )
        is HomeDialog.Cancel -> ConfirmDialog(
            title = "Huỷ tải ${d.item.title}?", text = "Phần đã tải sẽ bị xoá.",
            confirm = "Huỷ tải", dismiss = "Tiếp tục tải",
            onConfirm = { vm.cancelDownload(d.item) }, onDismiss = { dialog = null },
        )
        is HomeDialog.Delete -> ConfirmDialog(
            title = "Xoá ${d.item.file?.name}?", text = "Giải phóng ${fmtBytes(d.item.sizeBytes)}. Có thể tải lại sau.",
            confirm = "Xoá", onConfirm = { vm.delete(d.item) }, onDismiss = { dialog = null },
        )
        HomeDialog.About -> ConfirmDialog(
            title = "AI Chat",
            text = "Chat với mô hình ngôn ngữ chạy hoàn toàn trên máy, dựa trên thư viện llama.cpp " +
                "(ví dụ examples/llama.android). Không gửi dữ liệu trò chuyện ra ngoài.\n\n" +
                "Thư mục mô hình:\n${vm.store.modelsDir.absolutePath}",
            confirm = "Đóng", dismiss = null, onConfirm = {}, onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

@Composable
private fun ConfirmDialog(
    title: String, text: String, confirm: String, dismiss: String? = "Thôi",
    onConfirm: () -> Unit, onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = Card24,
        title = { Text(title, color = Ink) },
        text = { Text(text, color = Muted) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = BlueInk) } },
        dismissButton = dismiss?.let { { TextButton(onClick = onDismiss) { Text(it, color = Muted) } } },
    )
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    title: String, hint: String?, list: List<ModelItem>, card: @Composable (ModelItem) -> Unit,
) {
    if (list.isEmpty()) return
    item(key = "h-$title") {
        Column(Modifier.padding(top = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Ink)
            hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
        }
    }
    items(list, key = { it.key }) { card(it) }
}

@Composable
private fun ModelCard(item: ModelItem, totalRam: Long, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = Card24
    Row(
        Modifier.fillMaxWidth().clip(shape).glass(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            when (val s = item.status) {
                ModelStatus.Ready -> Badge(DriveGreen) { Icon(Icons.Filled.PlayArrow, "Mở", Modifier.size(28.dp), tint = GreenInk) }
                ModelStatus.NotDownloaded -> Badge(DriveBlue) {
                    Icon(Icons.Outlined.CloudDownload, "Tải", Modifier.size(24.dp), tint = BlueInk)
                }
                is ModelStatus.Downloading -> {
                    if (s.total > 0 && s.soFar > 0) CircularProgressIndicator(
                        progress = { s.fraction }, modifier = Modifier.size(50.dp), strokeWidth = 3.dp,
                        color = DriveBlue, trackColor = DriveBlue.copy(alpha = 0.15f),
                    ) else CircularProgressIndicator(Modifier.size(50.dp), strokeWidth = 3.dp, color = DriveBlue)
                    Text("${(s.fraction * 100).toInt()}%", color = BlueInk, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val meta = buildList {
                add(item.owner)
                item.hf?.let {
                    add("${fmtCount(it.likes.toLong())} thích")
                    add("${fmtCount(it.downloads)} lượt tải")
                    fmtHfDate(it.lastModified).takeIf { d -> d.isNotEmpty() }?.let(::add)
                }
            }.joinToString(" · ")
            Text(meta, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val s = item.status
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Tag(item.quant, DriveBlue, BlueInk)
                when {
                    s is ModelStatus.Downloading && s.waiting -> Tag("đang chờ mạng", DriveYellow, YellowInk)
                    s is ModelStatus.Downloading -> Tag(
                        "${fmtBytes(s.soFar)}/${fmtBytes(s.total)}" + (s.etaSec?.let { " · ${fmtEta(it)}" } ?: ""),
                        DriveGreen, GreenInk,
                    )
                    else -> Tag(fmtBytes(item.sizeBytes), DriveGreen, GreenInk)
                }
                if (item.note.isNotBlank() && s !is ModelStatus.Downloading) Tag(item.note, DriveYellow, YellowInk)
            }
            if (totalRam > 0 && item.sizeBytes > totalRam * 0.55) {
                Text("Có thể không đủ RAM trên máy này", style = MaterialTheme.typography.bodySmall, color = Danger)
            }
        }
        if (item.status == ModelStatus.Ready) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(34.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.NorthEast, null, Modifier.size(16.dp), tint = Ink)
            }
        }
    }
}

@Composable
private fun Badge(color: Color, content: @Composable () -> Unit) {
    Box(Modifier.size(50.dp).background(color.copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) { content() }
}
