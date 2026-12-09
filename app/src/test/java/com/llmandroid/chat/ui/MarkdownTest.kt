package com.llmandroid.chat.ui

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTest {
    @Test fun boldItalicCode() {
        val a = inlineMarkdown("Món **phở bò** và *bánh căn* với `code`", open = false)
        assertEquals("Món phở bò và bánh căn với code", a.text)
        val bold = a.spanStyles.first { it.item.fontWeight == FontWeight.Bold }
        assertEquals("phở bò", a.text.substring(bold.start, bold.end))
        val ital = a.spanStyles.first { it.item.fontStyle == FontStyle.Italic }
        assertEquals("bánh căn", a.text.substring(ital.start, ital.end))
    }

    @Test fun unclosedBoldWhileStreamingHidesMarker() {
        val a = inlineMarkdown("Món **phở b", open = true)
        assertEquals("Món phở b", a.text)
        assertTrue(a.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
    }

    @Test fun strayAsteriskStaysLiteral() {
        assertEquals("5 * 3 = 15", inlineMarkdown("5 * 3 = 15", open = false).text)
        assertEquals("a *b", inlineMarkdown("a *b", open = true).text)
    }

    @Test fun boldInsideListAndNestedItalic() {
        assertEquals("x y z", inlineMarkdown("**x *y* z**", open = false).text)
    }

    @Test fun blocks() {
        val b = parseMarkdown(
            "# Cà phê\n\nĐoạn một\ndòng hai\n\n- **Robusta**: đậm\n- Arabica\n1. Pha phin\n2) Uống\n\n> trích\n\n```\nval x = 1\n```\n---"
        )
        assertEquals(MdBlock.Heading(1, "Cà phê"), b[0])
        assertEquals(MdBlock.Paragraph("Đoạn một\ndòng hai"), b[1])
        assertEquals(MdBlock.ListItem("•", 0, "**Robusta**: đậm"), b[2])
        assertEquals(MdBlock.ListItem("•", 0, "Arabica"), b[3])
        assertEquals(MdBlock.ListItem("1.", 0, "Pha phin"), b[4])
        assertEquals(MdBlock.ListItem("2.", 0, "Uống"), b[5])
        assertEquals(MdBlock.Quote("trích"), b[6])
        assertEquals(MdBlock.Code("val x = 1"), b[7])
        assertEquals(MdBlock.Rule, b[8])
        assertEquals(9, b.size)
    }

    @Test fun unterminatedCodeFenceWhileStreaming() {
        assertEquals(listOf(MdBlock.Paragraph("Ví dụ:"), MdBlock.Code("print(1)")), parseMarkdown("Ví dụ:\n```python\nprint(1)"))
    }

    @Test fun plainCopy() {
        assertEquals("Tiêu đề\n\n• a\n• b đậm", markdownToPlain("## Tiêu đề\n- a\n- b **đậm**"))
    }
}
