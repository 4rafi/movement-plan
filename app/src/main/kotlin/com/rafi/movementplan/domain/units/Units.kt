package com.rafi.movementplan.domain.units

import java.util.Locale
import kotlin.math.floor
import kotlin.math.round

/** Metric is the only stored system. Imperial is a display conversion. */
object Units {
    const val LB_PER_KG = 2.2046226218
    const val CM_PER_INCH = 2.54
    const val METRIC = "METRIC"
    const val IMPERIAL = "IMPERIAL"

    data class FeetInches(val feet: Int, val inches: Double)

    fun kgToLb(kg: Double): Double = kg * LB_PER_KG

    fun lbToKg(lb: Double): Double = lb / LB_PER_KG

    fun cmToInches(cm: Double): Double = cm / CM_PER_INCH

    fun inchesToCm(inches: Double): Double = inches * CM_PER_INCH

    fun cmToFeetInches(cm: Double): FeetInches {
        val total = cmToInches(cm)
        val feet = floor(total / 12.0).toInt()
        val inches = total - feet * 12.0
        return FeetInches(feet, inches)
    }

    fun feetInchesToCm(feet: Int, inches: Double): Double = inchesToCm(feet * 12.0 + inches)

    fun bmi(weightKg: Double, heightCm: Double): Double? {
        if (heightCm <= 0.0 || weightKg <= 0.0) return null
        val metres = heightCm / 100.0
        return weightKg / (metres * metres)
    }

    fun round1(value: Double): Double = round(value * 10.0) / 10.0

    fun parseDouble(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()

    fun weightToKg(text: String, units: String): Double? {
        val value = parseDouble(text) ?: return null
        if (value <= 0.0) return null
        return if (units == IMPERIAL) lbToKg(value) else value
    }

    fun heightToCm(text: String): Double? {
        val value = parseDouble(text) ?: return null
        return value.takeIf { it > 0.0 }
    }

    fun formatWeightValue(kg: Double, units: String): String {
        val shown = if (units == IMPERIAL) kgToLb(kg) else kg
        return String.format(Locale.US, "%.1f", round1(shown))
    }

    fun weightSuffix(units: String): String = if (units == IMPERIAL) "lb" else "kg"

    fun formatWeight(kg: Double, units: String): String =
        formatWeightValue(kg, units) + " " + weightSuffix(units)

    fun formatSignedWeight(deltaKg: Double, units: String): String {
        val shown = round1(if (units == IMPERIAL) kgToLb(deltaKg) else deltaKg)
        val number = String.format(Locale.US, "%.1f", kotlin.math.abs(shown))
        val sign = when {
            shown < 0.0 -> "\u2212"
            shown > 0.0 -> "+"
            else -> ""
        }
        return sign + number
    }

    fun formatHeight(cm: Double, units: String): String {
        if (units == IMPERIAL) {
            val feet = cmToFeetInches(cm)
            val inches = round1(feet.inches)
            val inchText = if (inches % 1.0 == 0.0) inches.toInt().toString() else
                String.format(Locale.US, "%.1f", inches)
            return "${feet.feet} ft $inchText in"
        }
        val rounded = round1(cm)
        val number = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else
            String.format(Locale.US, "%.1f", rounded)
        return "$number cm"
    }

    fun formatBmi(bmi: Double): String = String.format(Locale.US, "%.1f", round1(bmi))
}
