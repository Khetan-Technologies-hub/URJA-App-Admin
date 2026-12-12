package com.khetantechnologies.urjaadmin.scoring

/** Scoring definitions the tests build themselves; the app ships none (#43). */
internal object TestScoring {
    private fun counter(key: String, label: String, main: Boolean = false, display: CounterDisplay = CounterDisplay.NUMBER) =
        ScoringCounter(key, label, display, main)

    private fun button(id: String, label: String, shortcut: String?, vararg effects: Pair<String, Int>) =
        ScoringButton(id, label, shortcut, effects.map { (counter, delta) -> ScoringEffect(counter, delta) })

    val cricket = ScoringDefinition(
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
    )

    val basketball = ScoringDefinition(
        listOf(counter("points", "Points", main = true)),
        listOf(1, 2, 3).map { button("plus_$it", "+$it", "$it", "points" to it) } + button("minus_1", "−1", "u", "points" to -1),
        "{points}",
    )

    val chess = ScoringDefinition(
        listOf(counter("wins", "Board wins", main = true), counter("draws", "Draws")),
        listOf(
            button("win", "Board win", "w", "wins" to 1),
            button("draw", "Draw", "d", "draws" to 1),
            button("undo_win", "−1 Win", "u", "wins" to -1),
            button("undo_draw", "−1 Draw", "e", "draws" to -1),
        ),
        "{wins}W {draws}D",
    )
}
