package com.khetantechnologies.urjaadmin.scoring

import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * A sport's scoring definition (ticket #19), stored on `sports/{sportId}.scoring` by the backend
 * (URJA-App#114). The scorer portal (#21) builds `scoreA`/`scoreB` from it with [ScoringEngine].
 */
enum class CounterDisplay { NUMBER, OVERS_FROM_BALLS, GAMES }

data class ScoringCounter(val key: String, val label: String, val display: CounterDisplay = CounterDisplay.NUMBER, val main: Boolean = false)

data class ScoringEffect(val counter: String, val delta: Int)

data class ScoringButton(val id: String, val label: String, val shortcut: String? = null, val effects: List<ScoringEffect>)

data class ScoringDefinition(val counters: List<ScoringCounter>, val buttons: List<ScoringButton>, val scoreTemplate: String) {
    fun toJson(): JsonObject = buildJsonObject {
        put("counters", buildJsonArray {
            counters.forEach { counter ->
                add(buildJsonObject {
                    put("key", counter.key)
                    put("label", counter.label)
                    put("display", counter.display.name)
                    put("main", counter.main)
                })
            }
        })
        put("buttons", buildJsonArray {
            buttons.forEach { button ->
                add(buildJsonObject {
                    put("id", button.id)
                    put("label", button.label)
                    button.shortcut?.let { put("shortcut", it) }
                    put("effects", buildJsonArray {
                        button.effects.forEach { effect ->
                            add(buildJsonObject {
                                put("counter", effect.counter)
                                put("delta", effect.delta)
                            })
                        }
                    })
                })
            }
        })
        put("scoreTemplate", scoreTemplate)
    }

    companion object {
        /** Reads a stored definition; `null` when it's absent or not shaped like one. */
        fun fromJson(element: JsonElement?): ScoringDefinition? {
            val obj = element as? JsonObject ?: return null
            fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            val counters = (obj["counters"] as? JsonArray)?.map { item ->
                val c = item as? JsonObject ?: return null
                ScoringCounter(
                    key = c.str("key") ?: return null,
                    label = c.str("label") ?: return null,
                    display = CounterDisplay.entries.firstOrNull { it.name == c.str("display") } ?: return null,
                    main = (c["main"] as? JsonPrimitive)?.booleanOrNull ?: return null,
                )
            } ?: return null
            val buttons = (obj["buttons"] as? JsonArray)?.map { item ->
                val b = item as? JsonObject ?: return null
                ScoringButton(
                    id = b.str("id") ?: return null,
                    label = b.str("label") ?: return null,
                    shortcut = b.str("shortcut"),
                    effects = (b["effects"] as? JsonArray)?.map { effect ->
                        val e = effect as? JsonObject ?: return null
                        ScoringEffect(e.str("counter") ?: return null, (e["delta"] as? JsonPrimitive)?.intOrNull ?: return null)
                    } ?: return null,
                )
            } ?: return null
            return ScoringDefinition(counters, buttons, obj.str("scoreTemplate") ?: return null)
        }
    }
}

/**
 * Why a definition can't be saved. The names match the server's `details.reason` (URJA-App#114),
 * so the same message shows whichever side refuses. [SPORT_LIVE] only comes from the server.
 */
enum class ScoringBlockReason(val messageKey: String) {
    SCORING_INVALID(Strings.scoring_block_invalid),
    COUNTER_COUNT(Strings.scoring_block_counter_count),
    DUPLICATE_COUNTER(Strings.scoring_block_duplicate_counter),
    MAIN_COUNTER(Strings.scoring_block_main_counter),
    BUTTON_COUNT(Strings.scoring_block_button_count),
    DUPLICATE_BUTTON(Strings.scoring_block_duplicate_button),
    DUPLICATE_SHORTCUT(Strings.scoring_block_duplicate_shortcut),
    UNKNOWN_COUNTER(Strings.scoring_block_unknown_counter),
    TEMPLATE_UNKNOWN_COUNTER(Strings.scoring_block_template_unknown),
    TEMPLATE_TOO_LONG(Strings.scoring_block_template_too_long),
    SPORT_LIVE(Strings.scoring_block_sport_live),
    ;

    companion object {
        fun fromServer(code: String?): ScoringBlockReason? = entries.firstOrNull { it.name == code }
    }
}

/** One problem, with the path of the part it concerns, e.g. `buttons[2].effects[0].counter`. */
data class ScoringProblem(val reason: ScoringBlockReason, val path: String) {
    /** The message an organiser reads, naming the part in words ("button 3, effect 1"). */
    fun message(): String = LocalizationRegistry.t(reason.messageKey, ScoringPaths.describe(path))
}

/** Readable names for problem paths, from the shared rule or the server's `details.field`. */
object ScoringPaths {
    private val SEGMENT = Regex("""^([A-Za-z]+)(?:\[(\d+)])?$""")

    /**
     * `buttons[2].effects[0].delta` → "button 3, effect 1"; `counters[1].key` → "counter 2 key";
     * `scoreTemplate` → "the score text". A leading `scoring.` (the server's paths) is ignored.
     */
    fun describe(path: String): String {
        val parts = path.removePrefix("scoring.").split('.').mapNotNull { SEGMENT.matchEntire(it) }
        val words = mutableListOf<String>()
        var leaf: String? = null
        parts.forEach { match ->
            val name = match.groupValues[1]
            val number = match.groupValues[2].toIntOrNull()?.plus(1)
            when {
                name == "counters" && number != null -> words += LocalizationRegistry.t(Strings.scoring_part_counter, number)
                name == "buttons" && number != null -> words += LocalizationRegistry.t(Strings.scoring_part_button, number)
                name == "effects" && number != null -> words += LocalizationRegistry.t(Strings.scoring_part_effect, number)
                else -> leaf = name
            }
        }
        val leafText = when (leaf) {
            null, "counter", "delta" -> null
            "key" -> LocalizationRegistry.t(Strings.scoring_part_key)
            "label" -> LocalizationRegistry.t(Strings.scoring_part_label)
            "id" -> LocalizationRegistry.t(Strings.scoring_part_id)
            "shortcut" -> LocalizationRegistry.t(Strings.scoring_part_shortcut)
            "effects" -> LocalizationRegistry.t(Strings.scoring_part_effects)
            "display", "main" -> LocalizationRegistry.t(Strings.scoring_part_display)
            "scoreTemplate" -> LocalizationRegistry.t(Strings.scoring_part_template)
            "counters" -> LocalizationRegistry.t(Strings.scoring_counters)
            "buttons" -> LocalizationRegistry.t(Strings.scoring_buttons)
            else -> leaf
        }
        return (words + listOfNotNull(leafText)).joinToString(", ").ifEmpty { path }
    }
}

/** The shared scoring rules. Every limit matches the server's `parseScoring` (URJA-App#114). */
object ScoringRules {
    const val MAX_COUNTERS = 6
    const val MAX_BUTTONS = 12
    const val MAX_EFFECTS = 4
    const val MAX_DELTA = 10
    const val MAX_SCORE_LENGTH = 32
    const val MAX_TEMPLATE_LENGTH = 60
    const val COUNTER_LABEL_MAX = 20
    const val BUTTON_LABEL_MAX = 12
    /** Every counter at this value is the widest score the template can show. */
    const val SAMPLE_VALUE = 999

    private val COUNTER_KEY = Regex("^[a-z][a-z0-9_]{0,19}$")
    private val BUTTON_ID = Regex("^[a-z0-9_-]{1,20}$")
    private val SHORTCUT = Regex("^[a-z0-9]$")
    internal val PLACEHOLDER = Regex("""\{([a-z][a-z0-9_]*)(?::(overs))?\}""")

    /** Every problem, in the order the server checks them; empty when the definition can be saved. */
    fun validate(definition: ScoringDefinition): List<ScoringProblem> = buildList {
        val counters = definition.counters
        if (counters.size !in 1..MAX_COUNTERS) add(ScoringProblem(ScoringBlockReason.COUNTER_COUNT, "counters"))
        counters.forEachIndexed { index, counter ->
            if (!COUNTER_KEY.matches(counter.key)) add(ScoringProblem(ScoringBlockReason.SCORING_INVALID, "counters[$index].key"))
            if (counter.label.trim().length !in 1..COUNTER_LABEL_MAX) add(ScoringProblem(ScoringBlockReason.SCORING_INVALID, "counters[$index].label"))
        }
        val keys = mutableSetOf<String>()
        counters.forEachIndexed { index, counter ->
            if (!keys.add(counter.key)) add(ScoringProblem(ScoringBlockReason.DUPLICATE_COUNTER, "counters[$index].key"))
        }
        if (counters.isNotEmpty() && counters.count { it.main } != 1) add(ScoringProblem(ScoringBlockReason.MAIN_COUNTER, "counters"))

        val buttons = definition.buttons
        if (buttons.size !in 1..MAX_BUTTONS) add(ScoringProblem(ScoringBlockReason.BUTTON_COUNT, "buttons"))
        val ids = mutableSetOf<String>()
        val shortcuts = mutableSetOf<String>()
        buttons.forEachIndexed { index, button ->
            val path = "buttons[$index]"
            if (!BUTTON_ID.matches(button.id)) add(ScoringProblem(ScoringBlockReason.SCORING_INVALID, "$path.id"))
            else if (!ids.add(button.id)) add(ScoringProblem(ScoringBlockReason.DUPLICATE_BUTTON, "$path.id"))
            if (button.label.trim().length !in 1..BUTTON_LABEL_MAX) add(ScoringProblem(ScoringBlockReason.SCORING_INVALID, "$path.label"))
            button.shortcut?.let { shortcut ->
                if (!SHORTCUT.matches(shortcut)) add(ScoringProblem(ScoringBlockReason.SCORING_INVALID, "$path.shortcut"))
                else if (!shortcuts.add(shortcut)) add(ScoringProblem(ScoringBlockReason.DUPLICATE_SHORTCUT, "$path.shortcut"))
            }
            if (button.effects.size !in 1..MAX_EFFECTS) add(ScoringProblem(ScoringBlockReason.SCORING_INVALID, "$path.effects"))
            button.effects.forEachIndexed { effectIndex, effect ->
                if (effect.counter !in keys) add(ScoringProblem(ScoringBlockReason.UNKNOWN_COUNTER, "$path.effects[$effectIndex].counter"))
                if (effect.delta == 0 || effect.delta !in -MAX_DELTA..MAX_DELTA) {
                    add(ScoringProblem(ScoringBlockReason.SCORING_INVALID, "$path.effects[$effectIndex].delta"))
                }
            }
        }

        val template = definition.scoreTemplate.trim()
        if (template.isEmpty() || definition.scoreTemplate.length > MAX_TEMPLATE_LENGTH) {
            add(ScoringProblem(ScoringBlockReason.SCORING_INVALID, "scoreTemplate"))
        } else {
            val unknown = PLACEHOLDER.findAll(template).any { it.groupValues[1] !in keys }
            if (unknown) add(ScoringProblem(ScoringBlockReason.TEMPLATE_UNKNOWN_COUNTER, "scoreTemplate"))
            else if (sampleScore(definition).length > MAX_SCORE_LENGTH) add(ScoringProblem(ScoringBlockReason.TEMPLATE_TOO_LONG, "scoreTemplate"))
        }
    }

    /** The widest score this definition can show: every counter at [SAMPLE_VALUE]. */
    fun sampleScore(definition: ScoringDefinition): String =
        ScoringEngine.render(definition.scoreTemplate.trim(), definition.counters.associate { it.key to SAMPLE_VALUE })
}
