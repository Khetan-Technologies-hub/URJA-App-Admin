package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.model.MatchStatus
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AdminMatchMapperTest {
    private fun parse(text: String) = parseMatches(Json.parseToJsonElement(text))

    @Test
    fun mapsAFullServerMatch() {
        val matches = parse(
            """
            {"matches":[{
              "id":"m1","sport":"Football","stage":"Final","dayNumber":2,
              "dayLabel":"Day 2 · 14 Feb","startTimeLabel":"04:30 PM IST","countdownLabel":"in 2h",
              "clockOrDetail":"","venueId":"v1","venueName":"Main ground",
              "teamA":"Alpha College","teamAShort":"ALP","teamB":"Beta College","teamBShort":"BET",
              "scoreA":"2","scoreB":"1","status":"COMPLETED","isStreamed":true,"streamChannel":"YT",
              "streamViewers":120,"lockedAtLabel":null,"officialWinner":"Alpha College",
              "officialBonusAnswers":{"q1":"2+"},"kickoffAt":1739530800000,
              "bonusQuestions":[{"id":"q1","kind":"WINNING_MARGIN","prompt":"Margin?","pointsReward":10,
                "options":["1","2+"],"officialAnswer":"2+"}]
            }]}
            """,
        )!!

        val match = matches.single()
        assertEquals("m1", match.id)
        assertEquals(2, match.dayNumber)
        assertEquals(MatchStatus.COMPLETED, match.status)
        assertEquals(true, match.isStreamed)
        assertEquals(120, match.streamViewers)
        assertEquals("Alpha College", match.officialWinner)
        assertEquals(mapOf("q1" to "2+"), match.officialBonusAnswers)
        assertEquals(1739530800000, match.kickoffAtMillis)
        assertEquals(listOf("1", "2+"), match.bonusQuestions.single().options)
        assertNull(match.sportId)
    }

    @Test
    fun missingAndMistypedFieldsTakeDefaults() {
        val match = parse("""{"matches":[{"id":"m2","dayNumber":"two","status":"POSTPONED","isStreamed":"yes"}]}""")!!
            .single()

        assertEquals(0, match.dayNumber)
        assertEquals(MatchStatus.UPCOMING, match.status)
        assertEquals(false, match.isStreamed)
        assertEquals("", match.teamA)
        assertNull(match.kickoffAtMillis)
        assertTrue(match.bonusQuestions.isEmpty())
    }

    @Test
    fun skipsEntriesWithoutAnId() {
        val matches = parse("""{"matches":[{"sport":"Chess"},{"id":""},"oops",{"id":"ok"}]}""")!!
        assertEquals(listOf("ok"), matches.map { it.id })
    }

    @Test
    fun readsSportIdWhenPresent() {
        assertEquals("cricket", parse("""{"matches":[{"id":"m","sportId":"cricket"}]}""")!!.single().sportId)
        assertNull(parse("""{"matches":[{"id":"m","sportId":5}]}""")!!.single().sportId)
    }

    @Test
    fun draftsAreMarkedAndAMissingFlagMeansPublished() {
        // getAdminMatches returns drafts with `published: false`; getMatches had no flag.
        assertEquals(false, parse("""{"matches":[{"id":"m","published":false}]}""")!!.single().published)
        assertEquals(true, parse("""{"matches":[{"id":"m","published":true}]}""")!!.single().published)
        assertEquals(true, parse("""{"matches":[{"id":"m"}]}""")!!.single().published)
    }

    @Test
    fun aResultWithoutMatchesIsRejected() {
        assertNull(parse("""{"items":[]}"""))
        assertNull(parse("""[]"""))
    }
}
