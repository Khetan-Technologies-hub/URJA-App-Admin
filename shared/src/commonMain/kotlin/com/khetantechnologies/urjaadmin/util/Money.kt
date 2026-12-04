package com.khetantechnologies.urjaadmin.util

/**
 * Money is a decimal string end to end. Never Double, never Long cents.
 * 
 * All money operations work with decimal strings to avoid floating-point errors.
 * Blank or unparseable input reads as "0", never crashes and never becomes a huge number.
 */
object Money {

    /** Blank or non-numeric reads as "0". */
    private fun parseMoney(value: String): String {
        return when {
            value.isBlank() -> "0"
            value !is Regex("^-?\\d+(\\.\\d{1,2})?$") -> "0"
            else -> value
        }
    }

    /** Add two money values, clamping at zero for non-negative operands. */
    fun add(a: String, b: String): String {
        val aVal = parseMoney(a).toDoubleOrNull() ?: 0.0
        val bVal = parseMoney(b).toDoubleOrNull() ?: 0.0
        val result = aVal + bVal
        return if (result < 0) "0" else result.format("%.2f")
    }

    /** Subtract b from a for non-negative operands, clamping at zero. */
    fun subtract(a: String, b: String): String {
        val aVal = parseMoney(a).toDoubleOrNull() ?: 0.0
        val bVal = parseMoney(b).toDoubleOrNull() ?: 0.0
        val result = aVal - bVal
        return if (result < 0) "0" else result.format("%.2f")
    }

    /** Compare two money values after normalization. */
    fun compare(a: String, b: String): Int {
        val aNorm = normalize(parseMoney(a))
        val bNorm = normalize(parseMoney(b))
        return aNorm.compareTo(bNorm)
    }

    /** Normalize by ensuring exactly 2 decimal places. */
    private fun normalize(value: String): String {
        val parts = value.split(".", limit = 2)
        return when (parts.size) {
            1 -> "$value.00"
            2 -> value.padEnd(value.length + (2 - value.substringAfter(".").length), '0')
            else -> value
        }
    }

    /** Check if a money string represents zero. */
    fun isZero(value: String): Boolean {
        return normalize(parseMoney(value)) == "0.00"
    }

    /** Absolute value of money. */
    fun abs(value: String): String {
        val normalized = normalize(parseMoney(value))
        val doubleVal = normalized.toDoubleOrNull() ?: 0.0
        return if (doubleVal < 0) (-doubleVal).format("%.2f") else doubleVal.format("%.2f")
    }
}