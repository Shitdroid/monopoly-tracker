package com.monopolytracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monopolytracker.domain.model.BoardCurrency
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.rules.MoneyFormat

@Composable
fun AmountKeypad(
    value: String,
    onValueChange: (String) -> Unit,
    currency: BoardCurrency,
    digitStyle: DigitStyle,
    presets: List<Long>,
    modifier: Modifier = Modifier
) {
    val display = MoneyFormat.parseAmount(value)?.let { MoneyFormat.money(it, currency, digitStyle) }
        ?: currency.symbol + " 0"

    Column(modifier.fillMaxWidth()) {
        Text(
            display,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            presets.take(4).forEach { preset ->
                FilterChip(
                    selected = false,
                    onClick = { onValueChange(preset.toString()) },
                    label = { Text(MoneyFormat.money(preset, currency, digitStyle)) }
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            presets.drop(4).take(4).forEach { preset ->
                FilterChip(
                    selected = false,
                    onClick = { onValueChange(preset.toString()) },
                    label = { Text(MoneyFormat.money(preset, currency, digitStyle)) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("00", "0", "⌫")
        )
        rows.forEach { keys ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                keys.forEach { key ->
                    Button(
                        onClick = {
                            when (key) {
                                "⌫" -> onValueChange(value.dropLast(1))
                                "00" -> if (value.isNotEmpty()) onValueChange(value + "00")
                                else -> {
                                    val next = if (value == "0") key else value + key
                                    if (next.length <= 9) onValueChange(next)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(key, fontSize = 18.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { onValueChange("") }, modifier = Modifier.weight(1f)) {
                Text("Clear")
            }
            Spacer(Modifier.width(2.dp))
            Text(
                MoneyFormat.digits(value.length.toLong(), digitStyle),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }
    }
}
