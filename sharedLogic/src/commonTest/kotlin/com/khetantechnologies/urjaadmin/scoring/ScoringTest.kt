package com.khetantechnologies.urjaadmin.scoring

import com.khetantechnologies.urjaadmin.catalog.CatalogKind
import com.khetantechnologies.urjaadmin.catalog.CatalogRecord
import com.khetantechnologies.urjaadmin.catalog.CatalogRepository
import com.khetantechnologies.urjaadmin.catalog.CatalogStore
import com.khetantechnologies.urjaadmin.catalog.ScoringSaveOutcome
import com.khetantechnologies.urjaadmin.catalog.UpsertResult
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Scoring definitions, rules and engine (ticket #19). */
class ScoringTest {
    private val cricket = ScoringPresets.all.getValue("cricket")

    private fun reasons(definition: ScoringDefinition) = ScoringRules.validate(definition).map { it.reason }.toSet()

    @Test
    fun everyPresetIsValidAndRoundTripsThroughJson() {
        ScoringPresets.all.forEach { (name, preset) ->
            assertEquals(emptyList(), ScoringRules.validate(preset), name)
            assertEquals(preset, ScoringDefinition.fromJson(preset.toJson()), name)
            assertTrue(ScoringRules.sampleScore(preset).length <= ScoringRules.MAX_SCORE_LENGTH, name)
        }
        assertEquals(9, ScoringPresets.all.size)
    }

    @Test
    fun eachRuleHasItsOwnReasonMatchingTheServer() {
        val counters = cricket.counters
        assertTrue(ScoringBlockReason.COUNTER_COUNT in reasons(cricket.copy(counters = emptyList())))
        assertTrue(ScoringBlockReason.DUPLICATE_COUNTER in reasons(cricket.copy(counters = counters + counters[0].copy(main = false))))
        assertTrue(ScoringBlockReason.MAIN_COUNTER in reasons(cricket.copy(counters = counters.map { it.copy(main = false) })))
        assertTrue(ScoringBlockReason.BUTTON_COUNT in reasons(cricket.copy(buttons = emptyList())))
        val thirteen = (1..13).map { ScoringButton("b$it", "+1", null, listOf(ScoringEffect("runs", 1))) }
        assertTrue(ScoringBlockReason.BUTTON_COUNT in reasons(cricket.copy(buttons = thirteen)))
        assertTrue(ScoringBlockReason.DUPLICATE_BUTTON in reasons(cricket.copy(buttons = listOf(cricket.buttons[0], cricket.buttons[0].copy(shortcut = null)))))
        assertTrue(ScoringBlockReason.DUPLICATE_SHORTCUT in reasons(cricket.copy(buttons = listOf(cricket.buttons[0], cricket.buttons[1].copy(shortcut = cricket.buttons[0].shortcut)))))
        assertTrue(ScoringBlockReason.UNKNOWN_COUNTER in reasons(cricket.copy(buttons = listOf(ScoringButton("x", "X", null, listOf(ScoringEffect("extras", 1)))))))
        assertTrue(ScoringBlockReason.TEMPLATE_UNKNOWN_COUNTER in reasons(cricket.copy(scoreTemplate = "{runs}/{extras}")))
        assertTrue(ScoringBlockReason.TEMPLATE_TOO_LONG in reasons(cricket.copy(scoreTemplate = "{runs} runs for {wickets} wickets in {balls:overs} overs")))
        assertTrue(ScoringBlockReason.SCORING_INVALID in reasons(cricket.copy(buttons = listOf(ScoringButton("z", "Zero", null, listOf(ScoringEffect("runs", 0)))))))
        assertTrue(ScoringBlockReason.SCORING_INVALID in reasons(cricket.copy(counters = counters.map { if (it.main) it.copy(key = "Runs") else it })))
    }

    @Test
    fun cricketButtonsBuildTheScoreAndUndoReplays() {
        var board = ScoringEngine.start(cricket)
        listOf("four", "six", "wide", "wicket", "dot").forEach { board = ScoringEngine.press(board, Side.A, it) }
        assertEquals("11/1 (0.4)", board.scoreA)
        assertEquals("0/0 (0.0)", board.scoreB)
        board = ScoringEngine.press(board, Side.B, "one")
        assertEquals("1/0 (0.1)", board.scoreB)
        board = ScoringEngine.undo(board)
        assertEquals("0/0 (0.0)", board.scoreB)
        board = ScoringEngine.undo(board)
        assertEquals("11/1 (0.3)", board.scoreA)
        assertEquals(4, board.history.size)
    }

    @Test
    fun countersNeverGoBelowZeroAndUndoStaysExact() {
        val basketball = ScoringPresets.all.getValue("basketball")
        var board = ScoringEngine.start(basketball)
        board = ScoringEngine.press(board, Side.A, "minus_1")
        assertEquals("0", board.scoreA)
        board = ScoringEngine.press(board, Side.A, "plus_3")
        board = ScoringEngine.undo(board)
        assertEquals("0", board.scoreA)
        assertEquals("164/4 (18.2)", ScoringEngine.render(cricket.scoreTemplate, mapOf("runs" to 164, "wickets" to 4, "balls" to 110)))
    }

    @Test
    fun aBoardCanResumeFromCurrentCounters() {
        var board = ScoringEngine.start(cricket, a = mapOf("runs" to 100, "wickets" to 2, "balls" to 60))
        assertEquals("100/2 (10.0)", board.scoreA)
        board = ScoringEngine.press(board, Side.A, "six")
        board = ScoringEngine.undo(board)
        assertEquals("100/2 (10.0)", board.scoreA)
    }

    @Test
    fun effectsReadAndWriteAsText() {
        assertEquals(listOf(ScoringEffect("runs", 6), ScoringEffect("balls", 1)), EffectText.parse("runs+6, balls + 1"))
        assertEquals(listOf(ScoringEffect("points", -1)), EffectText.parse("points-1"))
        assertEquals(null, EffectText.parse("runs*2"))
        assertEquals("runs+6, balls+1", EffectText.format(listOf(ScoringEffect("runs", 6), ScoringEffect("balls", 1))))
    }

    private class FakeRepo(var failWith: AdminCallException? = null) : CatalogRepository {
        val sent = mutableListOf<Map<String, JsonElement>>()
        override suspend fun listCatalog(): Map<CatalogKind, List<CatalogRecord>> =
            CatalogKind.entries.associateWith { emptyList() }
        override suspend fun upsert(kind: CatalogKind, id: String, fields: Map<String, JsonElement>, platform: AdminPlatform): UpsertResult {
            sent += fields
            failWith?.let { throw it }
            return UpsertResult(id, created = false, changed = true)
        }
    }

    @Test
    fun saveSendsOnlyTheScoringAndShowsSportLive() = runTest {
        val repo = FakeRepo()
        val store = CatalogStore(repo, AdminPlatform.DESKTOP)
        assertIs<ScoringSaveOutcome.Saved>(store.saveScoring("cricket", cricket))
        assertEquals(setOf("scoring"), repo.sent.single().keys)
        assertEquals(cricket, ScoringDefinition.fromJson(repo.sent.single()["scoring"] as JsonObject))

        repo.failWith = AdminCallException(AdminCallError.NOT_ALLOWED_NOW, "A match of this sport is live", serverReason = "SPORT_LIVE")
        val refused = store.saveScoring("cricket", cricket)
        assertEquals(ScoringSaveOutcome.Failed(AdminCallError.NOT_ALLOWED_NOW, ScoringBlockReason.SPORT_LIVE), refused)
        assertEquals("SPORT_LIVE", store.state.value.saveServerReason)

        val blocked = store.saveScoring("cricket", cricket.copy(buttons = emptyList()))
        assertIs<ScoringSaveOutcome.Blocked>(blocked)
        assertEquals(2, repo.sent.size)
    }

    @Test
    fun anUnsetSportStartsFromItsOwnPresetOrBlankNeverAnotherSports() {
        val saved = ScoringPresets.all.getValue("chess")
        assertEquals(ScoringStart(saved, ScoringStartSource.STORED), ScoringStarts.startFor("cricket", saved))

        val cricket = ScoringStarts.startFor("cricket", null)
        assertEquals(ScoringStartSource.PRESET, cricket.source)
        assertEquals(ScoringPresets.all.getValue("cricket"), cricket.definition)
        assertEquals("kho_kho", ScoringStarts.startFor("kho-kho", null).presetName)

        // No preset named "athletics_400m": a blank start that the shared rule won't let you save.
        val athletics = ScoringStarts.startFor("athletics_400m", null)
        assertEquals(ScoringStartSource.BLANK, athletics.source)
        assertEquals(listOf(ScoringBlockReason.BUTTON_COUNT), ScoringRules.validate(athletics.definition).map { it.reason })
    }

    @Test
    fun problemPathsReadAsWords() {
        assertEquals("button 3, effect 1", ScoringPaths.describe("buttons[2].effects[0].delta"))
        assertEquals("counter 2, key", ScoringPaths.describe("counters[1].key"))
        assertEquals("button 1, shortcut", ScoringPaths.describe("scoring.buttons[0].shortcut"))
        assertEquals("the score text", ScoringPaths.describe("scoreTemplate"))
        assertEquals(
            "Check button 3, label: a value is missing or not allowed.",
            ScoringProblem(ScoringBlockReason.SCORING_INVALID, "buttons[2].label").message(),
        )
    }
}
