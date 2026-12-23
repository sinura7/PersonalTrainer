package com.sinura.personaltrainer.domain

/**
 * What Temper Account may do.
 *
 * Sync was paused on 22 September 2026 after the whole-app audit found that a
 * sync pass could delete rows on this phone. Packet S0b made the pull update
 * rows in place. On 23 December 2026 the live Temper project
 * `iefnyqwjjctrssmtpndj` passed the Phase 1 RLS, grant, and advisor checks,
 * and the owner asked to turn sync back on. [SYNC_PAUSED] is now false, so a
 * signed-in Temper Debug build runs upload and download passes again.
 *
 * In-app account deletion stays off. It deletes the cloud rows first and then
 * calls an Auth endpoint Supabase does not offer to a signed-in user, so even
 * a run that reached the network would leave the account behind with its data
 * gone. It comes back with a server-side delete.
 *
 * Each flag is read once, where the app is wired, and passed down as a plain
 * value, so tests can exercise both sides of it.
 */
object AccountSyncGate {
    /** Sync passes run when Temper Account is signed in and the phone is online. */
    const val SYNC_PAUSED: Boolean = false

    /** Settings → Account offers deletion in the app. Off: it says how to ask instead. */
    const val IN_APP_DELETE_AVAILABLE: Boolean = false
}
