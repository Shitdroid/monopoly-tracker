package com.monopolytracker.domain.rules

import com.monopolytracker.domain.model.BoardCurrency
import com.monopolytracker.domain.model.DigitStyle

object MoneyFormat {

    private val banglaDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    fun digits(value: Long, style: DigitStyle): String {
        val plain = groupDigits(value)
        if (style == DigitStyle.WESTERN) return plain
        val builder = StringBuilder(plain.length)
        plain.forEach { character ->
            builder.append(
                if (character in '0'..'9') banglaDigits[character - '0'] else character
            )
        }
        return builder.toString()
    }

    fun money(value: Long, currency: BoardCurrency, style: DigitStyle): String {
        val sign = if (value < 0) "-" else ""
        return sign + currency.symbol + digits(kotlin.math.abs(value), style)
    }

    private fun groupDigits(value: Long): String {
        val text = value.toString()
        if (text.length <= 3) return text
        val builder = StringBuilder()
        var counter = 0
        for (index in text.lastIndex downTo 0) {
            builder.append(text[index])
            counter++
            val remaining = index
            if (counter % 3 == 0 && remaining > 0) {
                builder.append(',')
            }
        }
        return builder.reverse().toString()
    }

    fun parseAmount(text: String): Long? {
        val normalized = text.map { character ->
            val banglaIndex = banglaDigits.indexOf(character)
            when {
                banglaIndex >= 0 -> ('0' + banglaIndex)
                character.isDigit() -> character
                else -> null
            }
        }.filterNotNull().joinToString("")
        return normalized.toLongOrNull()
    }
}
