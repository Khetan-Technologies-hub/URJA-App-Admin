package com.khetantechnologies.urjaadmin.scoring

/** Where the editor's starting definition came from (ticket #19 review, presets removed by #43). */
enum class ScoringStartSource {
    /** The sport's saved definition. */
    STORED,
    /** Not saved yet: one counter and no buttons, so it can't be saved as is. */
    BLANK,
}

data class ScoringStart(val definition: ScoringDefinition, val source: ScoringStartSource)

object ScoringStarts {
    /** No buttons, so [ScoringRules] blocks saving until the owner adds some. */
    val BLANK = ScoringDefinition(listOf(ScoringCounter("points", "Points", main = true)), emptyList(), "{points}")

    /** What the editor opens with: the sport's [stored] definition, else [BLANK]. */
    fun startFor(stored: ScoringDefinition?): ScoringStart =
        if (stored != null) ScoringStart(stored, ScoringStartSource.STORED) else ScoringStart(BLANK, ScoringStartSource.BLANK)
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
