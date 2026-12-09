package com.llmandroid.chat.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.llmandroid.chat.AppViewModel
import com.llmandroid.chat.PromptPresets

private val MODES = listOf("Không", "Mẫu", "Tự viết", "Gần đây")

@Composable
fun SetupScreen(vm: AppViewModel) {
    val item = vm.selected ?: return
    val stats by vm.deviceStats.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableIntStateOf(1) }
    var presetIdx by rememberSaveable { mutableIntStateOf(0) }
    var custom by rememberSaveable { mutableStateOf("") }
    val recents = remember { vm.store.recentPrompts() }
    var recentIdx by rememberSaveable { mutableIntStateOf(0) }
    var maxTokens by rememberSaveable { mutableFloatStateOf(1024f) }

    val prompt = when (mode) {
        1 -> PromptPresets.all[presetIdx].text
        2 -> custom.trim()
        3 -> recents.getOrNull(recentIdx).orEmpty()
        else -> ""
    }
    val canStart = when (mode) { 2 -> custom.isNotBlank(); 3 -> recents.isNotEmpty(); else -> true }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại", vm::back)
            Text(
                "Thiết lập", Modifier.weight(1f).padding(horizontal = 12.dp),
                style = MaterialTheme.typography.titleLarge, color = Ink,
            )
            DeviceChip(stats)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth().glass().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo(44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${item.quant} · ${fmtBytes(item.sizeBytes)} · ${item.file?.name}",
                        style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Lời nhắc hệ thống", style = MaterialTheme.typography.titleLarge, color = Ink)
            Text(
                "Dặn mô hình về phong cách, giọng điệu và ngôn ngữ của câu trả lời.",
                style = MaterialTheme.typography.bodyMedium, color = Muted,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MODES.forEachIndexed { i, label ->
                    val sel = mode == i
                    val shape = RoundedCornerShape(50)
                    Box(
                        Modifier.weight(1f).height(40.dp).clip(shape)
                            .then(if (sel) Modifier.background(BrandBrush) else Modifier.glass(shape, GlassStrong))
                            .clickable { mode = i },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                            color = if (sel) Color.White else Ink,
                        )
                    }
                }
            }
            when (mode) {
                0 -> Text("Mô hình trả lời theo mặc định, không có lời dặn.", color = Muted)
                1 -> PromptPresets.all.forEachIndexed { i, p ->
                    PromptCard("${p.emoji}  ${p.name}", p.text, presetIdx == i) { presetIdx = i }
                }
                2 -> Box(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp), GlassStrong).padding(16.dp)) {
                    BasicTextField(
                        value = custom, onValueChange = { custom = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
                        cursorBrush = SolidColor(DriveBlue),
                        decorationBox = { inner ->
                            Box {
                                if (custom.isEmpty()) Text(
                                    "Ví dụ: Bạn là hướng dẫn viên du lịch Đà Lạt, trả lời vui vẻ, ngắn gọn…",
                                    style = MaterialTheme.typography.bodyLarge, color = Muted,
                                )
                                inner()
                            }
                        },
                    )
                }
                3 -> if (recents.isEmpty()) {
                    Text("Chưa có lời nhắc tự viết nào.", color = Muted)
                } else recents.forEachIndexed { i, p ->
                    PromptCard("Lời nhắc ${i + 1}", p, recentIdx == i) { recentIdx = i }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Info, null, Modifier.size(16.dp), tint = Muted)
                Spacer(Modifier.width(6.dp))
                Text(
                    "Không phải mô hình nào cũng làm theo lời nhắc hệ thống.",
                    style = MaterialTheme.typography.bodySmall, color = Muted,
                )
            }
            Column(Modifier.fillMaxWidth().glass().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Độ dài tối đa mỗi câu trả lời", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Ink)
                    Tag("${maxTokens.toInt()} token", DriveBlue, BlueInk)
                }
                Slider(
                    value = maxTokens, onValueChange = { maxTokens = it }, valueRange = 128f..2048f, steps = 14,
                    colors = SliderDefaults.colors(
                        thumbColor = DriveBlue, activeTrackColor = DriveBlue,
                        inactiveTrackColor = DriveBlue.copy(alpha = 0.15f),
                        activeTickColor = Color.White.copy(alpha = 0.6f), inactiveTickColor = DriveBlue.copy(alpha = 0.3f),
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        PrimaryButton(
            "Bắt đầu trò chuyện",
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            enabled = canStart, icon = Icons.Filled.PlayArrow,
        ) { vm.startChat(prompt, maxTokens.toInt()) }
    }
}

@Composable
private fun PromptCard(title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) Color.White else Glass, shape)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) DriveBlue else Color.White, shape)
            .clickable(onClick = onClick).animateContentSize().padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                color = if (selected) BlueInk else Ink,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                body, style = MaterialTheme.typography.bodySmall, color = Muted,
                maxLines = if (selected) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(22.dp).background(DriveBlue, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, null, Modifier.size(14.dp), tint = Color.White)
            }
        }
    }
}
