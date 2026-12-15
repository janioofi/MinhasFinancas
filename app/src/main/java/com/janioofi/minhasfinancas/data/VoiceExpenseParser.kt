package com.janioofi.minhasfinancas.data

import java.text.Normalizer
import java.time.LocalDate

data class ParsedVoiceExpense(
    val title: String,
    val amountCents: Long?,
    val date: String?,
    val categoryId: String?
)

object VoiceExpenseParser {
    private val monthNumbers = mapOf(
        "janeiro" to 1, "fevereiro" to 2, "marco" to 3, "abril" to 4, "maio" to 5,
        "junho" to 6, "julho" to 7, "agosto" to 8, "setembro" to 9,
        "outubro" to 10, "novembro" to 11, "dezembro" to 12
    )
    private val numberWords = mapOf(
        "zero" to 0, "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2,
        "tres" to 3, "quatro" to 4, "cinco" to 5, "seis" to 6, "sete" to 7,
        "oito" to 8, "nove" to 9, "dez" to 10, "onze" to 11, "doze" to 12,
        "treze" to 13, "quatorze" to 14, "catorze" to 14, "quinze" to 15,
        "dezesseis" to 16, "dezessete" to 17, "dezoito" to 18, "dezenove" to 19,
        "vinte" to 20, "trinta" to 30, "quarenta" to 40, "cinquenta" to 50,
        "sessenta" to 60, "setenta" to 70, "oitenta" to 80, "noventa" to 90,
        "cem" to 100, "cento" to 100, "duzentos" to 200, "trezentos" to 300,
        "quatrocentos" to 400, "quinhentos" to 500, "seiscentos" to 600,
        "setecentos" to 700, "oitocentos" to 800, "novecentos" to 900
    )

    fun parse(
        transcript: String,
        categories: List<CategoryEntity>,
        today: LocalDate = LocalDate.now()
    ): ParsedVoiceExpense {
        val normalized = normalize(transcript)
        val category = categories
            .filterNot { it.isArchived }
            .sortedByDescending { normalize(it.name).length }
            .firstOrNull { normalize(it.name).let { name -> name.isNotBlank() && normalized.contains(name) } }

        var remainder = normalized
        val dateMatch = Regex("""\b(\d{1,2})[/-](\d{1,2})(?:[/-](\d{2,4}))?\b""").find(remainder)
        val textualDate = Regex("""\b(?:dia\s+)?(\d{1,2})\s+de\s+(janeiro|fevereiro|marco|abril|maio|junho|julho|agosto|setembro|outubro|novembro|dezembro)\b""")
            .find(remainder)
        val dayOnlyDate = if (dateMatch == null && textualDate == null) {
            Regex("""\bdia\s+(\d{1,2})\b""").find(remainder)
        } else null
        val date = when {
            Regex("""\bdepois de amanha\b""").containsMatchIn(remainder) -> today.plusDays(2)
            Regex("""\banteontem\b""").containsMatchIn(remainder) -> today.minusDays(2)
            Regex("""\bontem\b""").containsMatchIn(remainder) -> today.minusDays(1)
            Regex("""\bhoje\b""").containsMatchIn(remainder) -> today
            dateMatch != null -> {
                val day = dateMatch.groupValues[1].toIntOrNull()
                val month = dateMatch.groupValues[2].toIntOrNull()
                val yearText = dateMatch.groupValues[3]
                val year = when {
                    yearText.isBlank() -> today.year
                    yearText.length == 2 -> 2000 + (yearText.toIntOrNull() ?: 0)
                    else -> yearText.toIntOrNull() ?: today.year
                }
                runCatching { LocalDate.of(year, month ?: 1, day ?: 1) }.getOrNull()
            }
            textualDate != null -> runCatching {
                LocalDate.of(today.year, monthNumbers.getValue(textualDate.groupValues[2]), textualDate.groupValues[1].toInt())
            }.getOrNull()
            dayOnlyDate != null -> runCatching {
                LocalDate.of(today.year, today.monthValue, dayOnlyDate.groupValues[1].toInt())
            }.getOrNull()
            else -> null
        }
        dateMatch?.let { remainder = remainder.replaceRange(it.range, " ") }
        textualDate?.let { remainder = remainder.replaceRange(it.range, " ") }
        dayOnlyDate?.let { remainder = remainder.replaceRange(it.range, " ") }
        listOf("depois de amanha", "anteontem", "ontem", "hoje").forEach { phrase ->
            remainder = remainder.replace(phrase, " ")
        }

        val numericAmount = Regex("""(?<![\w/])(?:r\$\s*)?((?:\d{1,3}(?:\.\d{3})+|\d+)(?:,\d{1,2})?|\d+\.\d{1,2})(?:\s*reais?)?\b""")
            .find(remainder)
        val spokenAmount = if (numericAmount == null) {
            Regex("""\b([a-z]+(?:\s+e\s+[a-z]+){0,4})\s+reais?\b""")
                .find(remainder)
        } else null
        val amountCents = when {
            numericAmount != null -> parseNumericAmount(numericAmount.groupValues[1])
            spokenAmount != null -> parseSpokenNumber(spokenAmount.groupValues[1])?.times(100L)
            else -> null
        }
        numericAmount?.let { remainder = remainder.replaceRange(it.range, " ") }
        spokenAmount?.let { remainder = remainder.replaceRange(it.range, " ") }

        category?.let { remainder = remainder.replace(normalize(it.name), " ") }
        remainder = remainder
            .replace(Regex("""\b(r\$|reais?|centavos?|gastei|paguei|comprei|foi|valor|de|da|do|na|no|em|categoria|dia|no valor de)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '.', ',', '-', ':')
        val title = remainder.takeIf { it.isNotBlank() }
            ?.replaceFirstChar { it.titlecase() }.orEmpty()
        return ParsedVoiceExpense(title, amountCents, date?.toString(), category?.id)
    }

    private fun parseSpokenNumber(value: String): Int? {
        val parts = value.split(Regex("""\s+e\s+|\s+""")).filter { it.isNotBlank() }
        if (parts.isEmpty() || parts.any { it !in numberWords && it != "mil" }) return null
        val thousandIndex = parts.indexOf("mil")
        val total = if (thousandIndex >= 0) {
            val thousands = parts.take(thousandIndex).sumOf { numberWords[it] ?: 0 }.coerceAtLeast(1)
            thousands * 1000 + parts.drop(thousandIndex + 1).sumOf { numberWords[it] ?: 0 }
        } else parts.sumOf { numberWords.getValue(it) }
        return total.takeIf { it in 1..100_000 }
    }

    private fun parseNumericAmount(value: String): Long? {
        val normalized = when {
            value.contains(',') -> value.replace(".", "").replace(',', '.')
            Regex("""\.\d{3}$""").containsMatchIn(value) -> value.replace(".", "")
            else -> value
        }
        return normalized.toBigDecimalOrNull()?.movePointRight(2)?.toLong()
    }

    private fun normalize(value: String): String = Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("""\p{Mn}+"""), "")
        .replace(Regex("""[^\p{L}\p{N}/,$.\s-]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
}
