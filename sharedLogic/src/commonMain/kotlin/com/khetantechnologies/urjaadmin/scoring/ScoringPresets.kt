package com.khetantechnologies.urjaadmin.scoring

/**
 * Starter definitions to copy and edit (ticket #19). They are the same as the backend's
 * `functions/src/scoringPresets.ts` (URJA-App#114), which seeds them onto the sample sports.
 */
object ScoringPresets {
    private fun counter(key: String, label: String, main: Boolean = false, display: CounterDisplay = CounterDisplay.NUMBER) =
        ScoringCounter(key, label, display, main)

    private fun button(id: String, label: String, shortcut: String?, vararg effects: Pair<String, Int>) =
        ScoringButton(id, label, shortcut, effects.map { (counter, delta) -> ScoringEffect(counter, delta) })

    private fun goals() = ScoringDefinition(
        listOf(counter("goals", "Goals", main = true)),
        listOf(button("goal", "+1 Goal", "g", "goals" to 1), button("undo_goal", "−1 Goal", "u", "goals" to -1)),
        "{goals}",
    )

    private fun points(vararg steps: Int) = ScoringDefinition(
        listOf(counter("points", "Points", main = true)),
        steps.map { button("plus_$it", "+$it", "$it", "points" to it) } + button("minus_1", "−1", "u", "points" to -1),
        "{points}",
    )

    /** Preset name → definition, in the order they're offered. */
    val all: Map<String, ScoringDefinition> = linkedMapOf(
        "cricket" to ScoringDefinition(
            listOf(counter("runs", "Runs", main = true), counter("wickets", "Wickets"), counter("balls", "Balls", display = CounterDisplay.OVERS_FROM_BALLS)),
            listOf(
                button("dot", "Dot", "0", "balls" to 1),
                button("one", "1", "1", "runs" to 1, "balls" to 1),
                button("two", "2", "2", "runs" to 2, "balls" to 1),
                button("three", "3", "3", "runs" to 3, "balls" to 1),
                button("four", "4", "4", "runs" to 4, "balls" to 1),
                button("six", "6", "6", "runs" to 6, "balls" to 1),
                button("wide", "Wide", "w", "runs" to 1),
                button("no_ball", "No ball", "n", "runs" to 1),
                button("bye", "Bye", "b", "runs" to 1, "balls" to 1),
                button("wicket", "Wicket", "x", "wickets" to 1, "balls" to 1),
            ),
            "{runs}/{wickets} ({balls:overs})",
        ),
        "football" to goals(),
        "hockey" to goals(),
        "basketball" to points(1, 2, 3),
        "kabaddi" to ScoringDefinition(
            listOf(counter("points", "Points", main = true)),
            listOf(
                button("touch", "Touch +1", "1", "points" to 1),
                button("bonus", "Bonus +1", "b", "points" to 1),
                button("tackle", "Tackle +1", "t", "points" to 1),
                button("all_out", "All out +2", "a", "points" to 2),
                button("minus_1", "−1", "u", "points" to -1),
            ),
            "{points}",
        ),
        "kho_kho" to points(1),
        "badminton" to ScoringDefinition(
            listOf(counter("games", "Games", main = true, display = CounterDisplay.GAMES), counter("points", "Points")),
            listOf(
                button("point", "+1 Point", "p", "points" to 1),
                button("undo_point", "−1 Point", "u", "points" to -1),
                button("game", "Game won", "g", "games" to 1),
                button("undo_game", "−1 Game", "h", "games" to -1),
            ),
            "{games} ({points})",
        ),
        "wrestling" to points(1, 2, 4, 5),
        "chess" to ScoringDefinition(
            listOf(counter("wins", "Board wins", main = true), counter("draws", "Draws")),
            listOf(
                button("win", "Board win", "w", "wins" to 1),
                button("draw", "Draw", "d", "draws" to 1),
                button("undo_win", "−1 Win", "u", "wins" to -1),
                button("undo_draw", "−1 Draw", "e", "draws" to -1),
            ),
            "{wins}W {draws}D",
        ),
    )
}

/** Where the editor's starting definition came from (ticket #19 review). */
enum class ScoringStartSource {
    /** The sport's saved definition. */
    STORED,
    /** Not saved yet; a starter preset whose name matches the sport's ID. */
    PRESET,
    /** Not saved yet and no preset matches: one counter and no buttons, so it can't be saved as is. */
    BLANK,
}

data class ScoringStart(val definition: ScoringDefinition, val source: ScoringStartSource, val presetName: String? = null)

object ScoringStarts {
    /** No buttons, so [ScoringRules] blocks saving until the admin adds some or picks a preset. */
    val BLANK = ScoringDefinition(listOf(ScoringCounter("points", "Points", main = true)), emptyList(), "{points}")

    /**
     * What the editor opens with for [sportId]: its [stored] definition, else the preset with the
     * same name (`kho-kho` matches `kho_kho`), else [BLANK]. Never another sport's preset, so a
     * Save without looking can't give cricket basketball's buttons.
     */
    fun startFor(sportId: String, stored: ScoringDefinition?): ScoringStart {
        if (stored != null) return ScoringStart(stored, ScoringStartSource.STORED)
        val name = sportId.lowercase().replace('-', '_')
        val preset = ScoringPresets.all[name] ?: return ScoringStart(BLANK, ScoringStartSource.BLANK)
        return ScoringStart(preset, ScoringStartSource.PRESET, name)
    }
}

/** Effects typed as text: `runs+1, balls+1` or `points-1`. */
object EffectText {
    private val EFFECT = Regex("""^([a-z][a-z0-9_]*)\s*([+-])\s*(\d{1,2})$""")

    fun format(effects: List<ScoringEffect>): String =
        effects.joinToString(", ") { "${it.counter}${if (it.delta < 0) "-" else "+"}${kotlin.math.abs(it.delta)}" }

    /** The effects in [text], or `null` when a part can't be read. */
    fun parse(text: String): List<ScoringEffect>? = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { part ->
        val match = EFFECT.matchEntire(part) ?: return null
        val size = match.groupValues[3].toInt()
        ScoringEffect(match.groupValues[1], if (match.groupValues[2] == "-") -size else size)
    }
}
