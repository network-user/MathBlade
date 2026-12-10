package com.mathblade.core

import org.junit.Assert.*
import org.junit.Test

class LearningTest {
    @Test fun confidenceChangesQuestionsButAnswersChooseChapter() {
        assertNotEquals(diagnosticQuestion(0, SelfLevel.BEGINNING), diagnosticQuestion(0, SelfLevel.CHALLENGE))
        assertEquals(0, StudyProgress.place(List(8) { false }, SelfLevel.CHALLENGE).chapter)
        assertEquals(1, StudyProgress.place(List(8) { it < 2 }, SelfLevel.BEGINNING).chapter)
        assertEquals(3, StudyProgress.place(List(8) { true }, SelfLevel.CONFIDENT).chapter)
    }

    @Test fun practiceAndBossUnlockTopicsInOrder() {
        var path = StudyProgress()
        assertEquals(path, path.completeBoss())
        for (chapter in 0 until Topic.entries.size) {
            assertEquals(Topic.entries[chapter], path.currentTopic)
            path = path.completePractice().completeBoss()
            assertEquals(chapter + 1, path.chapter)
        }
        assertTrue(path.endless)
        assertEquals(2, path.completePractice().completeBoss().completeBoss().expedition)
    }

    @Test fun targetedPracticeRevisitsAWeakTopic() {
        val path = StudyProgress(chapter = 2, skill = listOf(14, 3, 20, 0))
        assertEquals(Topic.PRODUCTS, path.weakest)
        assertEquals(Topic.PRODUCTS, path.practiceTopic(1))
        val failed = path.record(Topic.SUMS, false, 1)
        assertEquals(11, failed.skill[0])
        assertTrue(failed.record(Topic.SUMS, true, 1).skill[0] > 11)
    }

    @Test fun everyGeneratedAnswerFitsTheKeypadAndDivisionIsExact() {
        for (topic in Topic.entries) for (level in 0..15) for (turn in 0..79) {
            val p = studyProblem(topic, level, 483, turn)
            assertTrue(p.result in 1..99_999)
            if (p.op == Operator.DIVIDE) assertEquals(0, p.left % p.right)
        }
        assertEquals("3 × 3 × 3 = 27", Problem(3, 3, Operator.POW).workedExample())
    }
}