# Temper MCP Server (Phase 2 MVP)

Chat-side server for Temper. It reads gym-scoped history and writes **draft program proposals**. It never assigns a program and never mutates an assigned `program_cycles` row.

This directory is standalone. It does not change the Android app.

## What it can do

Read tools:

| Tool | Purpose |
|---|---|
| `gym_list` | The five owner gyms. Cotrelle display name is **Anytime Fitness Cotrelle**; stable id is `gym-af-contrelle`. |
| `exercise_search` | Built-in catalog plus custom lifts. |
| `history_exercise_by_gym` | History in Temper `GymScope`: `MACHINE` / `CABLE` / `SMITH` / `HYPER_PRO` stay at that gym; `BARBELL` / `DUMBBELL` / `KETTLEBELL` / `BAND` / `BODYWEIGHT` / `OTHER` are shared. Unassigned machine sets never feed a gym. |
| `history_prs` | Machine records bucket per gym; free-weight records are global. |
| `program_list` | Assigned `program_cycles` and draft proposals. |

Proposal writes (immutable versions):

| Tool | Purpose |
|---|---|
| `program_propose` | Draft 12-week Kinobody A/B with week-by-week preview, planned gyms, deload weeks 4/8/12, and equipment flags. |
| `program_edit` | Creates version `n+1`. Assigned cycles are refused. |
| `program_preview` | Render one draft version. |
| `program_diff` | Exact diff between two draft versions. |

Deload **dose** (how much lighter weeks 4/8/12 are) is still a Phase 3 decision. The preview currently halves working sets as a placeholder and keeps the same lifts.

## Requirements

- Node.js 20+
- npm

## Install

```bash
cd mcp-server
npm install
```

## Environment

Copy `.env.example`. Defaults are safe:

| Variable | Meaning |
|---|---|
| `TEMPER_MCP_ADAPTER` | `memory` (default, seeded, no network) or `supabase` |
| `TEMPER_USER_ID` | Allen's Supabase user id. Required for `supabase`. Every query filters this value. |
| `SUPABASE_URL` | Temper Account project URL |
| `SUPABASE_ANON_KEY` | Publishable key, used with email/password or a user access token |
| `SUPABASE_EMAIL` | Temper Account email. Preferred for a long-lived local stdio server. RLS applies. |
| `SUPABASE_PASSWORD` | Temper Account password. Never log this. The server renews the session before the access token expires. |
| `SUPABASE_ACCESS_TOKEN` | User-scoped token. RLS applies. Expires after about an hour. |
| `SUPABASE_SERVICE_ROLE_KEY` | Server-side only. Never put this in MCP client config or chat. If used, queries still filter `TEMPER_USER_ID`. Live Temper Account currently grants tables to `authenticated`, so prefer email/password. |

The memory adapter is what tests use. It does not call live Supabase.

## Local run

Seeded, no credentials:

```bash
cd mcp-server
TEMPER_MCP_ADAPTER=memory npm start
```

The process speaks MCP over stdio. Point an MCP client at that command.

One-shot read against the same seed (no MCP client):

```bash
npx tsx src/cli.ts gym_list
npx tsx src/cli.ts history_exercise_by_gym ex-overhead-cable-triceps-extension gym-af-contrelle
```

## Tests

```bash
cd mcp-server
npm test
npm run typecheck
npm run build
```

The built-in catalog is generated from the Android sources:

```bash
npm run generate:catalog
npm run check:catalog
```

`src/seed/catalog.generated.ts` must stay identical to `DefaultExercises.kt` and `CatalogMeta.kt`. Catalog v11 is 157 lifts.

The suite proves:

- cable/machine history at Cotrelle never includes Weston
- barbell and pull-up history is shared across gyms
- unassigned machine sets (including a 120 kg ghost PR) never enter a gym's history or records
- `program_edit` / proposal inserts cannot change the assigned `cycle-kinobody-assigned` row
- the generated catalog matches Android Catalog v11

## MCP client registration

Example Cursor / Claude Desktop stdio config. Use the memory adapter until proposal tables exist on a rehearsal project.

```json
{
  "mcpServers": {
    "temper": {
      "command": "npx",
      "args": ["tsx", "src/index.ts"],
      "cwd": "/absolute/path/to/PersonalTrainer/mcp-server",
      "env": {
        "TEMPER_MCP_ADAPTER": "memory"
      }
    }
  }
}
```

For the Supabase adapter, add `TEMPER_USER_ID`, `SUPABASE_URL`, `SUPABASE_ANON_KEY`, and `SUPABASE_EMAIL` plus `SUPABASE_PASSWORD` **only in the server env**. A static `SUPABASE_ACCESS_TOKEN` still works. Do not paste keys or passwords into tool arguments.

## Data the adapter reads

Phase 1 remote tables (`docs/supabase/phase-1-account-sync-ddl.sql`):

- `program_cycles`
- `micro_routine_checkins` (not used by Phase 2 tools)
- `capability_benchmarks` (not used by Phase 2 tools)

Also:

- `custom_exercises` (packet 2)
- bundled built-in catalog (built-ins are never uploaded)
- `gyms`, `workout_sessions`, `set_logs`, `activity_sessions`, `activity_blocks`, `activity_strength_sets` when those tables exist

If `gyms` is missing, `gym_list` falls back to the five seeded owner gyms.

Proposal writes use `program_proposals` and `program_proposal_versions` from `src/schema/phase-2-mcp-proposal-ddl.sql`. History reads `activity_sessions.gym_id` after `docs/supabase/activity-sessions-gym-id.sql` is applied. Neither SQL file is applied to the live project in this packet.

## Safety

- Room on the phone stays the gym-floor source of truth.
- The MCP server proposes; Allen approves later (Phase 3 commit tools).
- Service-role keys stay in server environment variables.
- This packet does not unpause `AccountSyncGate.SYNC_PAUSED` and does not touch live Supabase.
