package com.tillmark.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tillmark.core.Calculator

private const val DONE = "Done"

private val rows = listOf(
    listOf(Calculator.CLEAR, "÷", "×", Calculator.BACKSPACE),
    listOf("7", "8", "9", "−"),
    listOf("4", "5", "6", "+"),
    listOf("1", "2", "3", Calculator.EQUALS),
    listOf("0", "00", ".", DONE),
)

/** What a screen reader says for keys whose symbol it may skip or misread. */
private val spokenNames = mapOf(
    Calculator.CLEAR to "Clear", Calculator.BACKSPACE to "Backspace", "÷" to "Divide", "×" to "Multiply",
    "−" to "Minus", "+" to "Plus", Calculator.EQUALS to "Equals", "." to "Point",
)

@Composable
fun Keypad(onKey: (String) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { key ->
                    val isNumber = key[0].isDigit() || key == "."
                    val (fill, ink) = when {
                        key == DONE -> scheme.primary to scheme.onPrimary
                        isNumber -> scheme.surfaceVariant to scheme.onSurface
                        else -> scheme.primaryContainer to scheme.onPrimaryContainer
                    }
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(10.dp)).background(fill)
                            .clickable(role = Role.Button) {
                                haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                                if (key == DONE) onDone() else onKey(key)
                            }
                            .semantics { spokenNames[key]?.let { contentDescription = it } },
                        contentAlignment = Alignment.Center,
                    ) {
                        val type = MaterialTheme.typography
                        Text(
                            key, color = ink, fontWeight = FontWeight.Medium,
                            style = if (key == DONE) type.titleMedium else type.titleLarge,
                        )
                    }
                }
            }
        }
    }
}
