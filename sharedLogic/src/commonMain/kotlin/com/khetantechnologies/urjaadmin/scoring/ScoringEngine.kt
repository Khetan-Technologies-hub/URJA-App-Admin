package com.khetantechnologies.urjaadmin.scoring

/** Which side a button press scores for. */
enum class Side { A, B }

/**
 * The scoreboard state for one match: each side's counters and the presses so far, for Undo.
 * Immutable; every press returns a new board.
 */
data class Scoreboard(
    val definition: ScoringDefinition,
    val a: Map<String, Int>,
    val b: Map<String, Int>,
    /** The presses applied so far, newest last. Undo removes the newest. */
    val history: List<Pair<Side, String>> = emptyList(),
    /** The counters the board started from; Undo replays [history] from here. */
    val startA: Map<String, Int> = a,
    val startB: Map<String, Int> = b,
) {
    val scoreA: String get() = ScoringEngine.render(definition.scoreTemplate, a)
    val scoreB: String get() = ScoringEngine.render(definition.scoreTemplate, b)
    val canUndo: Boolean get() = history.isNotEmpty()
}

/**
 * Applies score buttons (ticket #19; used by the scorer portal, #21). Counters never go below 0, so
 * a correction button can't produce a negative score.
 */
object ScoringEngine {
    /**
     * A board at zero, or at [a]/[b] when resuming (for example the scorer portal continuing a
     * live match). Counters missing from [a]/[b] start at 0; unknown keys are dropped.
     */
    fun start(definition: ScoringDefinition, a: Map<String, Int> = emptyMap(), b: Map<String, Int> = emptyMap()): Scoreboard {
        fun fill(values: Map<String, Int>) = definition.counters.associate { it.key to (values[it.key] ?: 0).coerceAtLeast(0) }
        return Scoreboard(definition, fill(a), fill(b))
    }

    /** `18.2` for 110 balls: whole overs, then the balls of the current over. */
    fun oversFromBalls(balls: Int): String = "${balls / 6}.${balls % 6}"

    /** The score text for one side. Unknown placeholders render as empty text. */
    fun render(template: String, counters: Map<String, Int>): String =
        ScoringRules.PLACEHOLDER.replace(template) { match ->
            val value = counters[match.groupValues[1]] ?: return@replace ""
            if (match.groupValues[2] == "overs") oversFromBalls(value) else value.toString()
        }

    /**
     * Reads counters back from a score [text] built with [template], e.g. "164/4 (18.2)" →
     * runs 164, wickets 4, balls 110. Used to resume a live match (#21). `null` when the text
     * doesn't follow the template, or a counter appears twice with different values.
     */
    fun parse(template: String, text: String): Map<String, Int>? {
        val keys = mutableListOf<Pair<String, Boolean>>()
        val pattern = StringBuilder("^")
        var last = 0
        ScoringRules.PLACEHOLDER.findAll(template).forEach { match ->
            pattern.append(Regex.escape(template.substring(last, match.range.first)))
            val overs = match.groupValues[2] == "overs"
            pattern.append(if (overs) """(\d+)\.([0-5])""" else """(\d+)""")
            keys += match.groupValues[1] to overs
            last = match.range.last + 1
        }
        pattern.append(Regex.escape(template.substring(last))).append("$")
        val found = Regex(pattern.toString()).matchEntire(text.trim()) ?: return null
        val values = mutableMapOf<String, Int>()
        var group = 1
        for ((key, overs) in keys) {
            val value = if (overs) {
                val whole = found.groupValues[group++].toIntOrNull() ?: return null
                val balls = found.groupValues[group++].toInt()
                whole * 6 + balls
            } else {
                found.groupValues[group++].toIntOrNull() ?: return null
            }
            if (values[key]?.let { it != value } == true) return null
            values[key] = value
        }
        return values
    }

    /** Presses [buttonId] for [side]. An unknown button changes nothing. */
    fun press(board: Scoreboard, side: Side, buttonId: String): Scoreboard {
        val button = board.definition.buttons.firstOrNull { it.id == buttonId } ?: return board
        val counters = if (side == Side.A) board.a else board.b
        val updated = button.effects.fold(counters) { acc, effect ->
            if (effect.counter !in acc) acc else acc + (effect.counter to (acc.getValue(effect.counter) + effect.delta).coerceAtLeast(0))
        }
        val history = board.history + (side to buttonId)
        return if (side == Side.A) board.copy(a = updated, history = history) else board.copy(b = updated, history = history)
    }

    /** Undoes the newest press by replaying the rest from zero, so clamping at 0 stays exact. */
    fun undo(board: Scoreboard): Scoreboard {
        if (board.history.isEmpty()) return board
        val origin = Scoreboard(board.definition, board.startA, board.startB)
        return board.history.dropLast(1).fold(origin) { acc, (side, id) -> press(acc, side, id) }
    }
}
