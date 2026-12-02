package com.sovereignedge.silentpath

import com.sovereignedge.silentpath.data.Companion
import com.sovereignedge.silentpath.data.Entry
import com.sovereignedge.silentpath.data.Kind
import com.sovereignedge.silentpath.data.Setup
import com.sovereignedge.silentpath.data.Style
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionTest {
    private var id = 0L
    private fun entry(kind: Kind, title: String, region: String, category: String = "c", doneAt: Long = 0, locksAfter: String = "") =
        Entry(++id, kind, region, category, title, "", "", id.toInt(), doneAt, locksAfter = locksAfter, missable = if (locksAfter.isEmpty()) "" else "Gone")

    @Test
    fun followsTheStoryAndSuggestsWhatIsNearby() {
        val placed = listOf(
            entry(Kind.STORY, "One", "Tutorial", "Tutorial", doneAt = 10),
            entry(Kind.STORY, "Two", "Level D", "Level D"),
            entry(Kind.STORY, "Three", "Level D", "Level D"),
            entry(Kind.PUZZLE, "Robot", "Level D"),
            entry(Kind.PUZZLE, "Solved already", "Level D", doneAt = 5),
            entry(Kind.FILE, "Note", "Level D"),
            entry(Kind.FTP, "Elsewhere", "Level B"),
            entry(Kind.SITE, "Wiki", "Level D", category = "Story path"),
            entry(Kind.SITE, "Odd site", "Level D", category = "Optional"),
        )
        val standing = Companion.standing(placed, Setup(nearby = 2))
        assertEquals("Two", standing.next?.title)
        assertEquals("One", standing.last?.title)
        assertEquals("Level D", standing.chapter)
        assertEquals(0 to 2, standing.chapterDone to standing.chapterTotal)
        assertEquals("Level D", standing.region)
        // Only goals are suggested: with puzzles off, the robot is skipped.
        assertEquals(listOf("Odd site", "Note"), Companion.standing(placed, Setup(goals = setOf("SITE", "FILE"), nearby = 2)).nearby.map { it.title })
        // Two suggestions, mixed kinds, nothing done and nothing from another level; optional places first.
        assertEquals(listOf("Robot", "Odd site"), standing.nearby.map { it.title })
        assertEquals(listOf("Robot", "Odd site", "Note", "Wiki"), Companion.standing(placed, Setup(nearby = 8)).nearby.map { it.title })
    }

    @Test
    fun warnsAboutWhatTheNextQuestsLockOut() {
        val placed = listOf(
            entry(Kind.STORY, "A", "Velen", doneAt = 1),
            entry(Kind.STORY, "B", "Velen"),
            entry(Kind.STORY, "C", "Velen"),
            entry(Kind.STORY, "D", "Velen", "Act II"),
            entry(Kind.STORY, "E", "Velen", "Act II"),
            entry(Kind.STORY, "F", "Velen", "c"),
            entry(Kind.SITE, "Locks at C", "Velen", locksAfter = "C"),
            entry(Kind.SITE, "Locks at B", "Velen", locksAfter = "b"),
            entry(Kind.SITE, "Locks at E (too far)", "Velen", locksAfter = "E"),
            entry(Kind.SITE, "Locks at F (same act)", "Velen", locksAfter = "F"),
            entry(Kind.SITE, "Locked at A, already past", "Velen", locksAfter = "A"),
            entry(Kind.FILE, "Not a goal", "Velen", locksAfter = "B"),
        )
        val warnings = Companion.standing(placed, Setup(goals = setOf("SITE"))).warnings
        assertEquals(listOf("Locks at B" to "B", "Locks at C" to "C", "Locks at F (same act)" to "F"), warnings.map { it.first.title to it.second.title })
    }

    @Test
    fun stylesSetDefaultsAndSetupSurvivesSaving() {
        assertEquals(setOf("STORY", "PUZZLE"), Style.goalsFor(listOf("first")))
        assertEquals(8, Style.nearbyFor(listOf("first", "complete")))
        assertTrue("FTP" in Style.goalsFor(listOf("first", "explore")))
        val setup = Setup(styles = listOf("first", "explore"), goals = setOf("SITE"), ending = "true", help = "hint", notes = "Blind", nearby = 2, hideAhead = false, stepByStep = false)
        assertEquals(setup, Setup.parse(setup.toJson()))
        assertEquals("First run + Explorer", setup.styleLine())
        assertEquals("going for The End (true ending)  ·  puzzles open at: a hint  ·  Blind", setup.buildLine())
        assertEquals(Setup(), Setup.parse(""))
        assertNull(Companion.standing(emptyList(), Setup()).next)
    }
}
