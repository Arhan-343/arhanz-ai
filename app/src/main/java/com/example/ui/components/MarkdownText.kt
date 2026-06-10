package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MarkdownText(
    text: String,
    textColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val parsedBlocks = parseMarkdown(text)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        parsedBlocks.forEach { block ->
            when (block) {
                is MarkdownBlock.CodeBlock -> {
                    CodeContainer(
                        code = block.code,
                        language = block.language,
                        accentColor = accentColor,
                        onCopy = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = android.content.ClipData.newPlainText("Arhan Code Sync", block.code)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Code copied securely!", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
                is MarkdownBlock.RegularTextBlock -> {
                    val annotatedString = buildAnnotatedString {
                        var currentIndex = 0
                        val boldRegex = Regex("\\*\\*(.*?)\\*\\*")
                        val italicRegex = Regex("\\*(.*?)\\*")
                        
                        // We do a simple inline replacement for Bold/Italics
                        val rawText = block.text
                        var matches = boldRegex.findAll(rawText).toList()
                        var lastIndex = 0

                        for (match in matches) {
                            append(rawText.substring(lastIndex, match.range.first))
                            val start = length
                            append(match.groupValues[1])
                            addStyle(
                                style = SpanStyle(fontWeight = FontWeight.Bold, color = accentColor),
                                start = start,
                                end = length
                            )
                            lastIndex = match.range.last + 1
                        }
                        append(rawText.substring(lastIndex))
                    }

                    if (annotatedString.isNotEmpty()) {
                        Text(
                            text = annotatedString,
                            color = textColor,
                            fontSize = 15.sp,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 22.sp
                        )
                    }
                }
                is MarkdownBlock.BulletBlock -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "• ",
                            color = accentColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text(
                            text = block.text,
                            color = textColor,
                            fontSize = 15.sp,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 22.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CodeContainer(
    code: String,
    language: String,
    accentColor: Color,
    onCopy: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0D0E15))
            .border(1.dp, accentColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
    ) {
        // Code Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF161824))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = language.uppercase().ifEmpty { "CODE" },
                color = accentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
                fontFamily = FontFamily.Monospace
            )
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Copy code snippit",
                    tint = Color.Gray,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        // Script content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Text(
                text = code.trim(),
                color = Color(0xFFE2E8F0),
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 18.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

sealed class MarkdownBlock {
    data class RegularTextBlock(val text: String) : MarkdownBlock()
    data class CodeBlock(val code: String, val language: String) : MarkdownBlock()
    data class BulletBlock(val text: String) : MarkdownBlock()
}

fun parseMarkdown(raw: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val lines = raw.split("\n")
    
    var inCodeBlock = false
    var currentLanguage = ""
    val accumulator = StringBuilder()

    for (line in lines) {
        if (line.trim().startsWith("```")) {
            if (inCodeBlock) {
                // Ending code bracket block
                blocks.add(MarkdownBlock.CodeBlock(accumulator.toString(), currentLanguage))
                accumulator.clear()
                inCodeBlock = false
            } else {
                // Starting code bracket block
                inCodeBlock = true
                currentLanguage = line.trim().removePrefix("```").trim()
            }
        } else {
            if (inCodeBlock) {
                accumulator.append(line).append("\n")
            } else {
                val trimmed = line.trim()
                when {
                    trimmed.startsWith("- ") -> {
                        blocks.add(MarkdownBlock.BulletBlock(trimmed.substring(2)))
                    }
                    trimmed.startsWith("* ") -> {
                        blocks.add(MarkdownBlock.BulletBlock(trimmed.substring(2)))
                    }
                    trimmed.isNotEmpty() -> {
                        blocks.add(MarkdownBlock.RegularTextBlock(line))
                    }
                }
            }
        }
    }
    
    // Catch cleanup fallback
    if (inCodeBlock && accumulator.isNotEmpty()) {
        blocks.add(MarkdownBlock.CodeBlock(accumulator.toString(), currentLanguage))
    } else if (!inCodeBlock && accumulator.isNotEmpty()) {
        blocks.add(MarkdownBlock.RegularTextBlock(accumulator.toString()))
    }
    
    return blocks
}
