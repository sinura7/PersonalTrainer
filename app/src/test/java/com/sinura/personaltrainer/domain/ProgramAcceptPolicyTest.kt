package com.sinura.personaltrainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramAcceptPolicyTest {
    private val active = ProgramAcceptPolicy.Local("cycle-live", ProgramCycleStatus.ACTIVE)
    private val proposed = ProgramAcceptPolicy.Local("cycle-new", ProgramCycleStatus.PROPOSED)

    @Test
    fun incomingAssignedProgramStaysProposedWhenAnotherCycleIsActive() {
        val stored = ProgramAcceptPolicy.storedStatus(
            incoming = ProgramAcceptPolicy.Incoming("cycle-new", ProgramCycleStatus.ACTIVE),
            localSameId = null,
            active = active,
        )
        assertEquals(ProgramCycleStatus.PROPOSED, stored)
    }

    @Test
    fun firstAssignedProgramStillWaitsForReview() {
        val stored = ProgramAcceptPolicy.storedStatus(
            incoming = ProgramAcceptPolicy.Incoming("cycle-new", ProgramCycleStatus.ACTIVE),
            localSameId = null,
            active = null,
        )
        assertEquals(ProgramCycleStatus.PROPOSED, stored)
    }

    @Test
    fun liveSessionBlocksAccept() {
        assertTrue(ProgramAcceptPolicy.acceptBlocked(sessionLive = true))
        assertFalse(ProgramAcceptPolicy.canAccept(proposed, sessionLive = true))
        assertTrue(ProgramAcceptPolicy.canAccept(proposed, sessionLive = false))
    }

    @Test
    fun reviewIsNeededOnlyForADifferentProposedCycle() {
        assertTrue(ProgramAcceptPolicy.reviewNeeded(proposed, active))
        assertFalse(ProgramAcceptPolicy.reviewNeeded(null, active))
    }
}
