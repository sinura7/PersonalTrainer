# ADR-035 — Phase 1 schema foundation

- **Status:** Accepted
- **Date:** 22 December 2026
- **Related:** [ADR-010](ADR-010-schema-reset-migrations.md),
  [ADR-031](ADR-031-trusted-server-sync-lane.md),
  [ADR-034](ADR-034-gym-profiles.md)

## Context

Temper needs a local home for three kinds of training that are not strength
sessions: a daily 10-minute morning/evening micro-routine, a structured
12-week Kinobody A/B cycle, and a Week 1 vs Week 12 capability check.
Those rows must survive backup/restore and, later, Temper Account sync.
Cloud sync stays paused until live row-level security is verified.

## Decision

1. **Room v8 → v9.** `TemperDatabase` migrates with `MIGRATION_TEMPER_8_9`.
   `fallbackToDestructiveMigration` stays banned. Existing v8 history is
   untouched.
2. **`micro_routine_checkins`.** One row per local day and slot
   (`MORNING` / `EVENING`). Status, completed items, captured zone, and
   `updatedAtMs`. Not a workout session and not a missed-work decision.
3. **`program_cycles`.** A 12-week cycle: Kinobody A/B split, blocks 1–3,
   deload weeks 4/8/12, and history scope `SHARED` or `PER_GYM`. A
   per-gym cycle may name a gym id. The stable Cotrelle id remains
   `gym-af-contrelle`; the display name stays **Anytime Fitness Cotrelle**.
4. **`capability_benchmarks`.** Week 1 `BASELINE` vs `WEEK_12` across
   squat depth/control, knee comfort under load, lower-back hold/load,
   single-leg RDL balance, dead hang, core holds, and RPT top-set
   strength. Last-write-wins on `updated_at`.
5. **Backup format v7** carries the three tables. v1–v6 files still
   decode; restore of an older file clears the new tables so the phone
   matches the file.
6. **Sync.** The three tables join the Temper Account lane with
   last-write-wins. ADR-031 hardening (transactional outbox, quarantine
   after 5 failed uploads, single-flight pass lock, enrolled user id on
   the phone) lands in the same packet. `AccountSyncGate.SYNC_PAUSED`
   stayed true in that packet. The SQL lives in
   `docs/supabase/phase-1-account-sync-ddl.sql`. The live apply and the
   later resume are recorded in
   [SYNC_RESUME_RUNBOOK.md](../supabase/SYNC_RESUME_RUNBOOK.md).

## Consequences

- Later UI packets read these tables; they do not invent a second store.
- Turning sync on still needs the owner's yes and a recorded live RLS
  check (ADR-031 decision 3).

## Review questions

- Does a missed evening stretch count as a missed workout? No.
- May this packet unpause sync? No.
- May the Cotrelle gym id change? No. History stays on `gym-af-contrelle`.
