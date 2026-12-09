package com.llmandroid.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Small Markdown subset that chat models actually produce: headings, bullet and numbered lists,
 * block quotes, fenced code, horizontal rules, and inline **bold**, *italic*, `code`, ~~strike~~.
 * Works on partial text while streaming: an unclosed marker styles the rest of the block instead of
 * showing raw asterisks that then jump into bold.
 */
sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class ListItem(val marker: String, val indent: Int, val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val text: String) : MdBlock
    data object Rule : MdBlock
}

private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
private val BULLET = Regex("^(\\s*)[-*+•]\\s+(.*)$")
private val NUMBERED = Regex("^(\\s*)(\\d{1,3})[.)]\\s+(.*)$")
private val RULE = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")

fun parseMarkdown(src: String): List<MdBlock> {
    val out = mutableListOf<MdBlock>()
    val para = StringBuilder()
    fun flush() {
        if (para.isNotBlank()) out += MdBlock.Paragraph(para.toString().trimEnd())
        para.clear()
    }
    val lines = src.split('\n')
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith("```") -> {
                flush()
                val code = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trimStart().startsWith("```")) {
                    if (code.isNotEmpty()) code.append('\n')
                    code.append(lines[i])
                    i++
                }
                out += MdBlock.Code(code.toString())
            }
            line.isBlank() -> flush()
            RULE.matches(line) -> { flush(); out += MdBlock.Rule }
            HEADING.matches(trimmed) -> {
                flush()
                val m = HEADING.find(trimmed)!!
                out += MdBlock.Heading(m.groupValues[1].length, m.groupValues[2])
            }
            NUMBERED.matches(line) -> {
                flush()
                val m = NUMBERED.find(line)!!
                out += MdBlock.ListItem("${m.groupValues[2]}.", m.groupValues[1].length / 2, m.groupValues[3])
            }
            BULLET.matches(line) -> {
                flush()
                val m = BULLET.find(line)!!
                out += MdBlock.ListItem("•", m.groupValues[1].length / 2, m.groupValues[2])
            }
            trimmed.startsWith(">") -> { flush(); out += MdBlock.Quote(trimmed.removePrefix(">").trimStart()) }
            else -> {
                // a line continuing a list item (no blank line between) belongs to that item
                val last = out.lastOrNull()
                if (para.isEmpty() && last is MdBlock.ListItem && line.startsWith("  ")) {
                    out[out.lastIndex] = last.copy(text = last.text + "\n" + trimmed)
                } else {
                    if (para.isNotEmpty()) para.append('\n')
                    para.append(line)
                }
            }
        }
        i++
    }
    flush()
    return out
}

private val CODE_SPAN = SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x1A0B57D0), fontSize = 14.sp)

/** Inline markdown to AnnotatedString. [open] = text may still grow (streaming). */
fun inlineMarkdown(s: String, open: Boolean): AnnotatedString = buildAnnotatedString {
    var i = 0
    val plain = StringBuilder()
    fun emitPlain() { if (plain.isNotEmpty()) { append(plain.toString()); plain.clear() } }
    while (i < s.length) {
        val c = s[i]
        val marker = when {
            s.startsWith("**", i) -> "**"
            s.startsWith("__", i) -> "__"
            s.startsWith("~~", i) -> "~~"
            c == '`' -> "`"
            c == '*' && i + 1 < s.length && !s[i + 1].isWhitespace() -> "*"
            else -> null
        }
        if (marker == null) { plain.append(c); i++; continue }
        val start = i + marker.length
        val end = s.indexOf(marker, start).let { e ->
            // "*" must not match the first half of a "**"
            if (marker == "*" && e >= 0 && s.startsWith("**", e)) -1 else e
        }
        val closed = end > start
        if (!closed && !(open && marker != "*")) { plain.append(c); i++; continue }
        emitPlain()
        val inner = if (closed) s.substring(start, end) else s.substring(start)
        val style = when (marker) {
            "**", "__" -> SpanStyle(fontWeight = FontWeight.Bold)
            "~~" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
            "`" -> CODE_SPAN
            else -> SpanStyle(fontStyle = FontStyle.Italic)
        }
        pushStyle(style)
        if (marker == "`") append(inner) else append(inlineMarkdown(inner, open && !closed))
        pop()
        i = if (closed) end + marker.length else s.length
    }
    emitPlain()
}

/** Fades the last [fadeChars] characters in, [frac] = sub-character progress (0..1) for smooth motion. */
fun AnnotatedString.withFadeTail(color: Color, fadeChars: Int, frac: Float): AnnotatedString {
    if (isEmpty()) return this
    return buildAnnotatedString {
        append(this@withFadeTail)
        val n = length
        for (k in maxOf(0, n - fadeChars) until n) {
            val a = ((n - k - 1 + frac) / fadeChars).coerceIn(0f, 1f)
            addStyle(SpanStyle(color = color.copy(alpha = a)), k, k + 1)
        }
    }
}

@Composable
fun MarkdownBlocks(
    text: String,
    streaming: Boolean,
    style: TextStyle,
    color: Color,
    fadeChars: Int = 0,
    fadeFrac: Float = 0f,
) {
    val blocks = parseMarkdown(text)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEachIndexed { idx, b ->
            val last = idx == blocks.lastIndex
            val open = streaming && last
            fun AnnotatedString.tail() = if (last && fadeChars > 0) withFadeTail(color, fadeChars, fadeFrac) else this
            when (b) {
                is MdBlock.Paragraph -> Text(inlineMarkdown(b.text, open).tail(), style = style, color = color)
                is MdBlock.Heading -> Text(
                    inlineMarkdown(b.text, open).tail(),
                    style = when (b.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp)
                        else -> MaterialTheme.typography.titleMedium
                    }.copy(fontWeight = FontWeight.SemiBold),
                    color = color,
                    modifier = Modifier.padding(top = 4.dp),
                )
                is MdBlock.ListItem -> Row(Modifier.padding(start = (b.indent * 16).dp)) {
                    Text(
                        b.marker, style = style, color = Blue,
                        modifier = Modifier.width(if (b.marker == "•") 18.dp else 26.dp),
                    )
                    Text(inlineMarkdown(b.text, open).tail(), style = style, color = color, modifier = Modifier.weight(1f))
                }
                is MdBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(Blue.copy(alpha = 0.5f), RoundedCornerShape(2.dp)))
                    Text(
                        inlineMarkdown(b.text, open).tail(), style = style.copy(fontStyle = FontStyle.Italic),
                        color = Muted, modifier = Modifier.padding(start = 10.dp),
                    )
                }
                is MdBlock.Code -> Box(
                    Modifier.fillMaxWidth()
                        .background(Color(0xFFEEF2F8), RoundedCornerShape(10.dp))
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                ) {
                    Text(
                        AnnotatedString(b.text).tail(),
                        style = style.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp),
                        color = Color(0xFF1F1F1F), softWrap = false,
                    )
                }
                MdBlock.Rule -> HorizontalDivider(Modifier.padding(vertical = 4.dp))
            }
        }
    }
}

/** Markdown with its syntax removed, for "copy" (keeps list markers and line breaks). */
fun markdownToPlain(src: String): String {
    val blocks = parseMarkdown(src)
    val sb = StringBuilder()
    blocks.forEachIndexed { i, b ->
        if (i > 0) sb.append(if (b is MdBlock.ListItem && blocks[i - 1] is MdBlock.ListItem) "\n" else "\n\n")
        sb.append(
            when (b) {
                is MdBlock.Paragraph -> inlineMarkdown(b.text, false).text
                is MdBlock.Heading -> inlineMarkdown(b.text, false).text
                is MdBlock.ListItem -> "  ".repeat(b.indent) + b.marker + " " + inlineMarkdown(b.text, false).text
                is MdBlock.Quote -> inlineMarkdown(b.text, false).text
                is MdBlock.Code -> b.text
                MdBlock.Rule -> "—"
            }
        )
    }
    return sb.toString()
}
