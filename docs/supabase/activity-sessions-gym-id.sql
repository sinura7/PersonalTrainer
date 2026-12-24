-- Temper Account sync — activity_sessions.gym_id
-- Idempotent. Commit this file in the repository. Apply to the live project
-- only after the owner has reviewed it.
--
-- Room already stores gymId on activity_sessions locally. This adds the
-- matching remote column so account sync and the MCP history tools can read
-- the same gym assignment. Existing rows stay NULL (Unassigned) until a
-- phone pushes a gym.
--
-- Index matches program_cycles: (user_id, gym_id).

ALTER TABLE public.activity_sessions
    ADD COLUMN IF NOT EXISTS gym_id TEXT;

CREATE INDEX IF NOT EXISTS activity_sessions_user_gym_idx
    ON public.activity_sessions (user_id, gym_id);
