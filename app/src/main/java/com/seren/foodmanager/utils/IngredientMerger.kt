package com.seren.foodmanager.utils

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object IngredientMerger {

    private val df = DecimalFormat("#.##", DecimalFormatSymbols(Locale.US))

    fun combineQuantities(q1: String, q2: String): String {
        return combineQuantities(listOf(q1, q2))
    }

    fun combineQuantities(quantities: List<String>): String {
        val merged = mutableMapOf<String, Double>()
        var qbCount = 0

        for (qStr in quantities) {
            val parts = qStr.split("+")
            for (p in parts) {
                val pt = p.trim().lowercase()
                if (pt.isEmpty()) continue

                if (pt == "q.b." || pt == "qb") {
                    qbCount++
                    continue
                }

                val parsed = parseAmount(pt)
                if (parsed != null) {
                    val (num, unit) = parsed
                    val (normUnit, multiplier) = normalizeUnit(unit)
                    val value = num * multiplier
                    merged[normUnit] = (merged[normUnit] ?: 0.0) + value
                } else {
                    // Stringa non parsabile come numero + unità, trattiamo la stringa stessa come chiave
                    merged[pt] = (merged[pt] ?: 0.0) + 1.0
                }
            }
        }

        val resultParts = mutableListOf<String>()

        // Formattiamo le quantità
        for ((unit, value) in merged.entries.sortedBy { it.key }) {
            if (value <= 0) continue
            val formatted = formatAmount(value, unit)
            resultParts.add(formatted)
        }

        if (qbCount > 0) {
            resultParts.add("q.b.")
        }

        return resultParts.joinToString(" + ")
    }

    private fun parseAmount(str: String): Pair<Double, String>? {
        // Cerca un numero (anche decimale) eventualmente seguito da testo
        // Regex per: numero (con . o ,), e poi tutto il resto
        val regex = Regex("^([\\d.,]+)\\s*(.*)\$")
        val match = regex.find(str)
        if (match != null) {
            val numStr = match.groupValues[1].replace(',', '.')
            val num = numStr.toDoubleOrNull() ?: return null
            val unitStr = match.groupValues[2].trim()
            return Pair(num, unitStr)
        }
        return null
    }

    private fun normalizeUnit(unit: String): Pair<String, Double> {
        return when (unit) {
            "kg", "chilo", "chili" -> Pair("g", 1000.0)
            "hg", "etto", "etti" -> Pair("g", 100.0)
            "g", "gr", "grammo", "grammi" -> Pair("g", 1.0)
            "mg", "milligrammo", "milligrammi" -> Pair("g", 0.001)

            "l", "litro", "litri" -> Pair("ml", 1000.0)
            "dl", "decilitro", "decilitri" -> Pair("ml", 100.0)
            "cl", "centilitro", "centilitri" -> Pair("ml", 10.0)
            "ml", "millilitro", "millilitri" -> Pair("ml", 1.0)

            "pz", "pezzo", "pezzi", "unità" -> Pair("pz", 1.0)
            "" -> Pair("pz", 1.0)

            // Plurali/Singolari comuni
            "cucchiai" -> Pair("cucchiaio", 1.0)
            "cchiaini" -> Pair("cucchiaino", 1.0)
            "cucchiaini" -> Pair("cucchiaino", 1.0)
            "fette" -> Pair("fetta", 1.0)
            "spicchi" -> Pair("spicchio", 1.0)
            "mazzetti" -> Pair("mazzetto", 1.0)
            "vasetti" -> Pair("vasetto", 1.0)
            "scatole" -> Pair("scatola", 1.0)
            "confezioni" -> Pair("confezione", 1.0)

            else -> Pair(unit, 1.0)
        }
    }

    private fun formatAmount(value: Double, unit: String): String {
        return when (unit) {
            "g" -> {
                if (value >= 1000) "${df.format(value / 1000.0)} kg"
                else "${df.format(value)} g"
            }
            "ml" -> {
                if (value >= 1000) "${df.format(value / 1000.0)} l"
                else "${df.format(value)} ml"
            }
            "pz" -> df.format(value)
            else -> "${df.format(value)} $unit"
        }
    }
}
