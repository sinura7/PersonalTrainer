package com.sinura.personaltrainer.domain

/**
 * Incoming assigned programs never overwrite an active cycle or a live
 * session. The phone stores them as proposed until Plan accepts.
 */
object ProgramAcceptPolicy {
    data class Incoming(
        val id: String,
        val status: ProgramCycleStatus,
    )

    data class Local(
        val id: String,
        val status: ProgramCycleStatus,
    )

    fun storedStatus(
        incoming: Incoming,
        localSameId: Local?,
        active: Local?,
    ): ProgramCycleStatus {
        if (localSameId?.status == ProgramCycleStatus.ACTIVE &&
            incoming.id == localSameId.id
        ) {
            return incoming.status
        }
        if (incoming.status == ProgramCycleStatus.ACTIVE ||
            incoming.status == ProgramCycleStatus.PROPOSED
        ) {
            if (active != null && active.id != incoming.id) {
                return ProgramCycleStatus.PROPOSED
            }
            if (active == null) {
                return ProgramCycleStatus.PROPOSED
            }
        }
        return incoming.status
    }

    fun reviewNeeded(proposed: Local?, active: Local?): Boolean =
        proposed != null && proposed.status == ProgramCycleStatus.PROPOSED &&
            proposed.id != active?.id

    fun acceptBlocked(sessionLive: Boolean): Boolean = sessionLive

    fun canAccept(
        proposed: Local?,
        sessionLive: Boolean,
    ): Boolean = proposed != null &&
        proposed.status == ProgramCycleStatus.PROPOSED &&
        !acceptBlocked(sessionLive)
}
