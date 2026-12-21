package com.vayla.assistant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed class ContentBlock {
    data class Prose(val text: String) : ContentBlock()
    data class Code(val language: String, val code: String) : ContentBlock()
}

private fun parseMarkdownBlocks(raw: String): List<ContentBlock> {
    val blocks = mutableListOf<ContentBlock>()
    val regex = Regex("```([a-zA-Z0-9_+.-]*)\\n([\\s\\S]*?)```")
    var lastIndex = 0
    for (match in regex.findAll(raw)) {
        if (match.range.first > lastIndex) {
            val prose = raw.substring(lastIndex, match.range.first).trim()
            if (prose.isNotEmpty()) blocks.add(ContentBlock.Prose(prose))
        }
        val lang = match.groupValues[1].ifBlank { "code" }
        val code = match.groupValues[2].trimEnd()
        blocks.add(ContentBlock.Code(lang, code))
        lastIndex = match.range.last + 1
    }
    if (lastIndex < raw.length) {
        val tail = raw.substring(lastIndex).trim()
        if (tail.isNotEmpty()) blocks.add(ContentBlock.Prose(tail))
    }
    if (blocks.isEmpty() && raw.isNotBlank()) {
        blocks.add(ContentBlock.Prose(raw))
    }
    return blocks
}

@Composable
fun MarkdownMessageContent(
    text: String,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    val blocks = remember(text) { parseMarkdownBlocks(text) }
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is ContentBlock.Prose -> {
                    Text(
                        text = formatInlineMarkdown(block.text, textColor),
                        style = MaterialTheme.typography.bodyMedium.copy(color = textColor)
                    )
                }

                is ContentBlock.Code -> {
                    var copied by remember(block.code) { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF040812))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0C172D))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = block.language.uppercase(),
                                color = Color(0xFF38BDF8),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(block.code))
                                    copied = true
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy code",
                                    tint = if (copied) Color(0xFF34D399) else Color(0xFF94A3B8),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = block.code,
                            color = Color(0xFFE2E8F0),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatInlineMarkdown(prose: String, baseColor: Color): AnnotatedString {
    return buildAnnotatedString {
        val lines = prose.split("\n")
        lines.forEachIndexed { idx, line ->
            val cleanLine = when {
                line.startsWith("### ") -> line.removePrefix("### ")
                line.startsWith("## ") -> line.removePrefix("## ")
                line.startsWith("# ") -> line.removePrefix("# ")
                line.startsWith("- ") -> "• ${line.removePrefix("- ")}"
                line.startsWith("* ") -> "• ${line.removePrefix("* ")}"
                else -> line
            }
            val isHeading = line.startsWith("#")
            val tokenRegex = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`)")
            var cursor = 0
            for (m in tokenRegex.findAll(cleanLine)) {
                if (m.range.first > cursor) {
                    val seg = cleanLine.substring(cursor, m.range.first)
                    withStyle(
                        SpanStyle(
                            color = baseColor,
                            fontWeight = if (isHeading) FontWeight.Bold else FontWeight.Normal
                        )
                    ) { append(seg) }
                }
                val token = m.value
                if (token.startsWith("**")) {
                    withStyle(SpanStyle(color = baseColor, fontWeight = FontWeight.Bold)) {
                        append(token.removeSurrounding("**"))
                    }
                } else {
                    withStyle(
                        SpanStyle(
                            color = Color(0xFF38BDF8),
                            fontFamily = FontFamily.Monospace,
                            background = Color(0x2200E5FF)
                        )
                    ) { append(token.removeSurrounding("`")) }
                }
                cursor = m.range.last + 1
            }
            if (cursor < cleanLine.length) {
                withStyle(
                    SpanStyle(
                        color = baseColor,
                        fontWeight = if (isHeading) FontWeight.Bold else FontWeight.Normal
                    )
                ) { append(cleanLine.substring(cursor)) }
            }
            if (idx < lines.lastIndex) append("\n")
        }
    }
}
