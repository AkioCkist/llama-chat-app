@file:OptIn(ExperimentalMaterial3Api::class)

package com.llmandroid.chat.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arm.aichat.gguf.FileType
import com.llmandroid.chat.AppViewModel
import com.llmandroid.chat.ChatMessage
import com.llmandroid.chat.ChatPhase
import kotlinx.coroutines.launch
import java.util.Locale

private class QuickAction(val icon: ImageVector, val label: String, val color: Color, val ink: Color, val starter: String)

private val QUICK_ACTIONS = listOf(
    QuickAction(Icons.Outlined.Summarize, "Tóm tắt", DriveBlue, BlueInk, "Tóm tắt đoạn văn sau thành 3 ý chính:\n"),
    QuickAction(Icons.Outlined.Translate, "Dịch", DriveGreen, GreenInk, "Dịch sang tiếng Anh: "),
    QuickAction(Icons.Outlined.EditNote, "Làm thơ", DriveYellow, YellowInk, "Viết một bài thơ lục bát ngắn về "),
    QuickAction(Icons.Outlined.Code, "Giải thích code", DriveLavender, LavenderInk, "Giải thích đoạn code sau:\n"),
    QuickAction(Icons.Outlined.Lightbulb, "Ý tưởng", DriveSky, BlueInk, "Gợi ý 5 ý tưởng cho "),
)

private val UserShape = RoundedCornerShape(22.dp, 6.dp, 22.dp, 22.dp)
private val AiShape = RoundedCornerShape(6.dp, 22.dp, 22.dp, 22.dp)

@Composable
fun ChatScreen(vm: AppViewModel) {
    val stats by vm.deviceStats.collectAsStateWithLifecycle()
    val item = vm.selected
    var input by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var showCard by remember { mutableStateOf(false) }
    var statsShown by remember { mutableStateOf(setOf<Long>()) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    val busy = vm.phase == ChatPhase.Prefill || vm.phase == ChatPhase.Generating

    // Keep the screen on while the model is working, like a video player does
    val view = LocalView.current
    DisposableEffect(busy) {
        view.keepScreenOn = busy
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(vm.messages.size) {
        if (vm.messages.isNotEmpty()) listState.animateScrollToItem(0)
    }

    Column(Modifier.fillMaxSize()) {
        // Header: round back button, model name + device line, round info button
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại", vm::back)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    item?.title ?: "Trò chuyện", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val hot = (stats.batteryTempC ?: 0f) >= 40f
                Text(
                    listOfNotNull(
                        item?.quant,
                        stats.batteryTempC?.let { String.format(Locale.US, "%.0f°C", it) },
                        "RAM ${fmtGb(stats.usedRamBytes)}/${fmtGb(stats.totalRamBytes)} GB",
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium, color = if (hot) Danger else Muted, maxLines = 1,
                )
            }
            CircleButton(Icons.Outlined.Info, "Thông tin mô hình", { showCard = true; vm.loadModelCard() })
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (vm.phase) {
                ChatPhase.Loading, ChatPhase.SystemPrompt -> CenterInfo {
                    Logo(72.dp)
                    Spacer(Modifier.height(20.dp))
                    Text(
                        if (vm.phase == ChatPhase.Loading) "Đang nạp mô hình…" else "Đang xử lý lời nhắc hệ thống…",
                        style = MaterialTheme.typography.titleMedium, color = Ink,
                    )
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        Modifier.width(160.dp).clip(RoundedCornerShape(50)),
                        color = DriveBlue, trackColor = DriveBlue.copy(alpha = 0.15f),
                    )
                    item?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(fmtBytes(it.sizeBytes), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                ChatPhase.Error -> CenterInfo {
                    Text("Có lỗi", style = MaterialTheme.typography.titleLarge, color = Danger)
                    Spacer(Modifier.height(8.dp))
                    Text(vm.chatError ?: "", textAlign = TextAlign.Center, color = Ink)
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("Quay lại", onClick = vm::back)
                }
                else -> if (vm.messages.isEmpty()) Greeting(vm) else LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.Bottom),
                ) {
                    items(vm.messages.asReversed(), key = { it.id }) { m ->
                        Box(Modifier.animateItem()) {
                            if (m.fromUser) UserBubble(m)
                            else AssistantBubble(
                                m, showStats = m.id in statsShown,
                                onToggleStats = {
                                    statsShown = if (m.id in statsShown) statsShown - m.id else statsShown + m.id
                                },
                                onCopy = { copy(context, markdownToPlain(m.text)); vm.message = "Đã sao chép" },
                            )
                        }
                    }
                }
            }
            // "Jump to latest" button, shown when the user has scrolled up to read
            val atBottom by remember {
                derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 60 }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = vm.messages.isNotEmpty() && !atBottom,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut(),
            ) {
                CircleButton(
                    Icons.Filled.ArrowDownward, "Xuống tin mới nhất",
                    { scope.launch { listState.animateScrollToItem(0) } }, tint = BlueInk,
                )
            }
        }

        // Bottom: quick actions (empty chat only) + pill input with round send button
        Column(Modifier.navigationBarsPadding().imePadding().padding(bottom = 12.dp)) {
            AnimatedVisibility(
                visible = vm.messages.isEmpty() && vm.phase == ChatPhase.Ready,
                enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically(),
            ) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QUICK_ACTIONS.forEach { qa ->
                        QuickTile(qa) {
                            // cursor at the end, so typing continues the starter text
                            input = TextFieldValue(qa.starter, TextRange(qa.starter.length)); focus.requestFocus()
                        }
                    }
                }
            }
            val pill = RoundedCornerShape(28.dp)
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(pill, GlassStrong).padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                val canType = vm.phase == ChatPhase.Ready || busy
                BasicTextField(
                    value = input, onValueChange = { input = it },
                    enabled = canType, maxLines = 5,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
                    cursorBrush = SolidColor(DriveBlue),
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp).focusRequester(focus),
                    decorationBox = { inner ->
                        Box {
                            if (input.text.isEmpty()) Text(
                                if (canType) "Hỏi mình bất cứ điều gì…" else "Đang chuẩn bị…",
                                style = MaterialTheme.typography.bodyLarge, color = Muted,
                            )
                            inner()
                        }
                    },
                )
                Spacer(Modifier.width(8.dp))
                val enabled = busy || (vm.phase == ChatPhase.Ready && input.text.isNotBlank())
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .then(if (enabled) Modifier.background(BrandBrush) else Modifier.background(Color(0xFFE6EAF1)))
                        .clickable(enabled = enabled) { if (busy) vm.stop() else { vm.send(input.text); input = TextFieldValue() } },
                    contentAlignment = Alignment.Center,
                ) {
                    val tint = if (enabled) Color.White else Muted
                    if (busy) Icon(Icons.Filled.Stop, "Dừng", Modifier.size(22.dp), tint = tint)
                    else Icon(Icons.Filled.ArrowUpward, "Gửi", Modifier.size(22.dp), tint = tint)
                }
            }
        }
    }

    if (showCard) {
        ModalBottomSheet(onDismissRequest = { showCard = false }, containerColor = Color.White) { ModelCardSheet(vm) }
    }
}

@Composable
private fun Greeting(vm: AppViewModel) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo(64.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                Text("Xin chào!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Light, color = Ink)
                Text(
                    "Mình có thể giúp gì cho bạn?", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = Ink,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Mô hình chạy ngay trên máy, không cần mạng. Nạp xong trong " +
                String.format(Locale.US, "%.1f", vm.loadTimeMs / 1000.0) + " giây.",
            style = MaterialTheme.typography.bodyMedium, color = Muted,
        )
        if (vm.systemPrompt.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().glass().padding(16.dp)) {
                Text("Lời nhắc hệ thống", style = MaterialTheme.typography.labelLarge, color = BlueInk)
                Spacer(Modifier.height(4.dp))
                Text(
                    vm.systemPrompt, style = MaterialTheme.typography.bodyMedium, color = Ink,
                    maxLines = 4, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun QuickTile(qa: QuickAction, onClick: () -> Unit) {
    Column(
        Modifier.width(104.dp).clip(Card24).glass(Card24, GlassStrong).clickable(onClick = onClick).padding(12.dp),
    ) {
        Box(
            Modifier.size(40.dp).background(qa.color.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(qa.icon, null, Modifier.size(22.dp), tint = qa.ink) }
        Spacer(Modifier.height(10.dp))
        Text(qa.label, style = MaterialTheme.typography.labelLarge, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier.height(52.dp).clip(RoundedCornerShape(50))
            .then(if (enabled) Modifier.background(BrandBrush) else Modifier.background(Color(0xFFE6EAF1)))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val c = if (enabled) Color.White else Muted
        icon?.let { Icon(it, null, Modifier.size(22.dp), tint = c); Spacer(Modifier.width(10.dp)) }
        Text(text, color = c, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("chat", text))
}

@Composable
private fun CenterInfo(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) { content() }
}

@Composable
private fun UserBubble(m: ChatMessage) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Box(Modifier.widthIn(max = 320.dp).glass(UserShape, GlassStrong)) {
            SelectionContainer {
                Text(
                    m.text, Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyLarge, color = Ink,
                )
            }
        }
        Text(
            fmtTime(m.timeMs), Modifier.padding(top = 4.dp, end = 6.dp),
            style = MaterialTheme.typography.labelSmall, color = Muted,
        )
    }
}

@Composable
private fun AssistantBubble(m: ChatMessage, showStats: Boolean, onToggleStats: () -> Unit, onCopy: () -> Unit) {
    val thinking = m.streaming && m.text.isEmpty()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        AiAvatar(active = m.streaming)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth().glass(AiShape).animateContentSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
                if (thinking) {
                    ThinkingIndicator(m.timeMs)
                } else {
                    // Same node for the whole life of the message, so the reveal can finish smoothly after
                    // generation ends. Text is copied with the button below (no selection: keeps frames cheap).
                    StreamingText(m.text, m.streaming, MaterialTheme.typography.bodyLarge, Ink)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val info = when {
                    thinking -> fmtTime(m.timeMs)
                    m.streaming && m.liveTps > 0 ->
                        "${m.tokens} token · ${String.format(Locale.US, "%.1f", m.liveTps)} token/giây"
                    else -> "${fmtTime(m.timeMs)} · ${m.tokens} token"
                }
                Text(info, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Muted)
                AnimatedVisibility(visible = !m.streaming, enter = fadeIn()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallAction(Icons.Outlined.ContentCopy, "Sao chép", false, onCopy)
                        if (m.stats != null) SmallAction(Icons.Outlined.Speed, "Thống kê", showStats, onToggleStats)
                    }
                }
            }
            val st = m.stats
            AnimatedVisibility(visible = showStats && st != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                if (st != null) Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatCell("Token đầu", String.format(Locale.US, "%.2f", st.ttftMs / 1000.0), "giây", BlueInk)
                    StatCell("Tốc độ sinh", String.format(Locale.US, "%.2f", st.decodeTps), "token/giây", GreenInk)
                    StatCell("Thời lượng", String.format(Locale.US, "%.2f", st.durationMs / 1000.0), "giây", YellowInk)
                }
            }
        }
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape)
            .background(if (selected) DriveBlue.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.7f), shape)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(15.dp), tint = if (selected) BlueInk else Muted)
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) BlueInk else Ink)
    }
}

@Composable
private fun StatCell(label: String, value: String, unit: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = color)
        Text(unit, style = MaterialTheme.typography.labelSmall, color = Muted)
    }
}

@Composable
private fun ModelCardSheet(vm: AppViewModel) {
    val item = vm.selected ?: return
    val meta = vm.modelCard
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Thông tin mô hình", style = MaterialTheme.typography.titleLarge)
        InfoRow("Tệp", item.file?.name)
        InfoRow("Dung lượng", fmtBytes(item.sizeBytes))
        InfoRow("Nguồn", item.catalog?.repo ?: item.owner)
        InfoRow("Thời gian nạp", String.format(Locale.US, "%.1f giây", vm.loadTimeMs / 1000.0))
        HorizontalDivider()
        if (meta == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Đang đọc metadata GGUF…", color = Muted)
            }
        } else {
            InfoRow("Tên", meta.basic.name ?: meta.basic.nameLabel)
            InfoRow("Kích thước", meta.basic.sizeLabel)
            InfoRow("Kiến trúc", meta.architecture?.architecture)
            InfoRow("Lượng tử hoá", meta.architecture?.fileType?.let { FileType.fromCode(it).label })
            InfoRow("Ngữ cảnh huấn luyện", meta.dimensions?.contextLength?.let { "$it token" })
            InfoRow("Số lớp", meta.dimensions?.blockCount?.toString())
            InfoRow("Chiều nhúng", meta.dimensions?.embeddingSize?.toString())
            InfoRow(
                "Đầu chú ý",
                meta.attention?.let { a -> a.headCount?.let { h -> "$h (KV ${a.headCountKv ?: h})" } },
            )
            InfoRow("Từ vựng", meta.architecture?.vocabSize?.toString())
            InfoRow("Chat template", if (meta.tokenizer?.chatTemplate.isNullOrBlank()) "không có" else "có")
            InfoRow("Giấy phép", meta.author?.license)
            InfoRow("Tổ chức", meta.author?.organization)
            InfoRow("Phiên bản GGUF", meta.version.label)
        }
        HorizontalDivider()
        InfoRow("Lời nhắc hệ thống", vm.systemPrompt.ifBlank { "(không)" })
    }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row {
        Text(label, Modifier.width(150.dp), color = Muted, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
