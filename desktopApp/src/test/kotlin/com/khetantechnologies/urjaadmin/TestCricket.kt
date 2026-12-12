package com.khetantechnologies.urjaadmin

import com.khetantechnologies.urjaadmin.scoring.CounterDisplay
import com.khetantechnologies.urjaadmin.scoring.ScoringButton
import com.khetantechnologies.urjaadmin.scoring.ScoringCounter
import com.khetantechnologies.urjaadmin.scoring.ScoringDefinition
import com.khetantechnologies.urjaadmin.scoring.ScoringEffect

/** A cricket definition for the UI tests to feed in; the app ships no presets (#43). */
internal object TestCricket {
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
}
