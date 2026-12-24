import { createClient, type SupabaseClient } from '@supabase/supabase-js';
import { ownerGyms } from '../domain/gyms.js';
import { createRefreshingFetch, type SupabaseUserSession } from '../supabaseAuth.js';
import type {
  ExerciseRecord,
  GymEquipmentRecord,
  GymRecord,
  HistorySetRow,
  ProgramCycleRecord,
  ProgramCycleStatus,
  ProgramHistoryScope,
  ProgramProposalRecord,
  ProgramProposalVersionRecord,
  ProgramSnapshot,
  ProgramSplitKind,
} from '../domain/types.js';
import { BUILTIN_CATALOG } from '../seed/catalog.generated.js';
import { AssignedProgramImmutableError, NotFoundError, TemperMcpError } from './errors.js';
import { customExerciseFromRemote } from './memoryRepository.js';
import type { TemperRepository } from './port.js';

export interface SupabaseAdapterOptions {
  url: string;
  key: string;
  accessToken: string | null;
  userId: string;
  usingServiceRole: boolean;
  client?: SupabaseClient;
  session?: SupabaseUserSession;
}

type QueryResult<T> = { data: T[] | null; error: { message: string; code?: string } | null };

/**
 * PostgREST adapter. Every remote query is filtered by Allen's `user_id`.
 * The service-role key, if used, stays in this process and is never returned
 * from a tool. Proposal writes go to draft tables only — never `program_cycles`.
 */
export class SupabaseTemperRepository implements TemperRepository {
  readonly adapterKind = 'supabase' as const;
  readonly userId: string;
  private readonly client: SupabaseClient;
  private readonly usingServiceRole: boolean;

  constructor(options: SupabaseAdapterOptions) {
    this.userId = options.userId;
    this.usingServiceRole = options.usingServiceRole;
    this.client =
      options.client ??
      createClient(options.url, options.key, {
        auth: { persistSession: false, autoRefreshToken: false },
        ...(options.session
          ? { global: { fetch: createRefreshingFetch(options.session) } }
          : options.accessToken
            ? { global: { headers: { Authorization: `Bearer ${options.accessToken}` } } }
            : {}),
      });
  }

  async listGyms(): Promise<GymRecord[]> {
    const rows = await this.selectUserRows<Record<string, unknown>>('gyms');
    if (rows === 'missing') {
      return ownerGyms(Date.now());
    }
    return rows
      .map(mapGym)
      .filter((gym) => gym.archivedAtMs === null)
      .sort((a, b) => a.sortOrder - b.sortOrder);
  }

  async listExercises(): Promise<ExerciseRecord[]> {
    const customs = await this.selectUserRows<Record<string, unknown>>('custom_exercises', {
      deletedNull: true,
    });
    const customRows = customs === 'missing' ? [] : customs.map((row) => customExerciseFromRemote({
      id: String(row.id),
      name: String(row.name),
      muscle_group: String(row.muscle_group ?? ''),
      notes: String(row.notes ?? ''),
      equipment: String(row.equipment ?? 'OTHER'),
      load_type: String(row.load_type ?? 'EXTERNAL'),
      movement_key: (row.movement_key as string | null) ?? null,
      image_key: (row.image_key as string | null) ?? null,
      name_key: String(row.name_key ?? String(row.name).toLowerCase()),
    }));
    return [...BUILTIN_CATALOG, ...customRows];
  }

  async getExercise(exerciseId: string): Promise<ExerciseRecord | undefined> {
    const all = await this.listExercises();
    return all.find((exercise) => exercise.id === exerciseId);
  }

  async listHistorySets(exerciseId?: string): Promise<HistorySetRow[]> {
    const [sessions, logs, activitySessions, blocks, activitySets] = await Promise.all([
      this.selectUserRows<Record<string, unknown>>('workout_sessions', { deletedNull: true }),
      this.selectUserRows<Record<string, unknown>>('set_logs', { deletedNull: true }),
      this.selectUserRows<Record<string, unknown>>('activity_sessions', { deletedNull: true }),
      this.selectUserRows<Record<string, unknown>>('activity_blocks', { deletedNull: true }),
      this.selectUserRows<Record<string, unknown>>('activity_strength_sets', { deletedNull: true }),
    ]);

    const sessionRows = sessions === 'missing' ? [] : sessions;
    const logRows = logs === 'missing' ? [] : logs;
    const sessionById = new Map(sessionRows.map((row) => [String(row.id), row]));

    const fromLogs: HistorySetRow[] = logRows.flatMap((set) => {
      const session = sessionById.get(String(set.session_id));
      if (!session || session.finished_at == null) return [];
      const exercise = String(set.exercise_id);
      if (exerciseId && exercise !== exerciseId) return [];
      return [
        {
          setId: String(set.id),
          sessionId: String(set.session_id),
          exerciseId: exercise,
          gymId: (session.gym_id as string | null) ?? null,
          weightKg: Number(set.weight_kg),
          reps: Number(set.reps),
          rpe: set.rpe == null ? null : Number(set.rpe),
          isWarmup: Boolean(set.is_warmup),
          completedAt: Number(set.completed_at),
          durationSeconds: set.duration_seconds == null ? null : Number(set.duration_seconds),
          source: 'set_logs' as const,
        },
      ];
    });

    const activitySessionRows = activitySessions === 'missing' ? [] : activitySessions;
    const blockRows = blocks === 'missing' ? [] : blocks;
    const activitySetRows = activitySets === 'missing' ? [] : activitySets;
    const activityById = new Map(activitySessionRows.map((row) => [String(row.id), row]));
    const blockById = new Map(blockRows.map((row) => [String(row.id), row]));

    const fromActivity: HistorySetRow[] = activitySetRows.flatMap((set) => {
      const block = blockById.get(String(set.block_id));
      if (!block?.session_id || !block.exercise_id) return [];
      const session = activityById.get(String(block.session_id));
      if (!session || String(session.status) !== 'COMPLETED') return [];
      const exercise = String(block.exercise_id);
      if (exerciseId && exercise !== exerciseId) return [];
      return [
        {
          setId: String(set.id),
          sessionId: String(block.session_id),
          exerciseId: exercise,
          gymId: (session.gym_id as string | null) ?? null,
          weightKg: Number(set.weight_kg),
          reps: Number(set.reps),
          rpe: set.rpe == null ? null : Number(set.rpe),
          isWarmup: Boolean(set.is_warmup),
          completedAt: Number(set.completed_at_ms),
          durationSeconds: null,
          source: 'activity_strength_sets' as const,
        },
      ];
    });

    return [...fromLogs, ...fromActivity];
  }

  async listProgramCycles(): Promise<ProgramCycleRecord[]> {
    const rows = await this.selectUserRows<Record<string, unknown>>('program_cycles', {
      deletedNull: true,
    });
    if (rows === 'missing') return [];
    return rows.map(mapCycle);
  }

  async getProgramCycle(cycleId: string): Promise<ProgramCycleRecord | undefined> {
    const cycles = await this.listProgramCycles();
    return cycles.find((cycle) => cycle.id === cycleId);
  }

  async listGymEquipment(): Promise<GymEquipmentRecord[]> {
    const rows = await this.selectUserRows<Record<string, unknown>>('gym_equipment', {
      deletedNull: true,
    });
    if (rows === 'missing') return [];
    return rows.map((row) => ({
      gymId: String(row.gym_id),
      exerciseId: String(row.exercise_id),
      available: Boolean(row.available),
      machineName: (row.machine_name as string | null) ?? null,
    }));
  }

  async listProposals(): Promise<ProgramProposalRecord[]> {
    const rows = await this.selectUserRows<Record<string, unknown>>('program_proposals', {
      deletedNull: true,
    });
    if (rows === 'missing') return [];
    return rows.map(mapProposal);
  }

  async getProposal(proposalId: string): Promise<ProgramProposalRecord | undefined> {
    const proposals = await this.listProposals();
    return proposals.find((proposal) => proposal.id === proposalId);
  }

  async getProposalVersion(
    proposalId: string,
    version: number,
  ): Promise<ProgramProposalVersionRecord | undefined> {
    const versions = await this.listProposalVersions(proposalId);
    return versions.find((row) => row.version === version);
  }

  async listProposalVersions(proposalId: string): Promise<ProgramProposalVersionRecord[]> {
    const rows = await this.selectUserRows<Record<string, unknown>>('program_proposal_versions', {
      deletedNull: true,
      extraEq: { proposal_id: proposalId },
    });
    if (rows === 'missing') return [];
    return rows.map(mapVersion).sort((a, b) => a.version - b.version);
  }

  async insertProposal(input: {
    id: string;
    name: string;
    snapshot: ProgramSnapshot;
    summary: string;
    nowMs: number;
  }): Promise<ProgramProposalVersionRecord> {
    await this.assertNotAssigned(input.id);
    const proposalInsert = await this.client.from('program_proposals').insert({
      id: input.id,
      user_id: this.userId,
      name: input.name,
      status: 'DRAFT',
      current_version: 1,
      created_at_ms: input.nowMs,
      updated_at_ms: input.nowMs,
      deleted_at_ms: null,
    });
    this.throwIfWriteFailed('program_proposals', proposalInsert.error);

    const versionRow = {
      proposal_id: input.id,
      user_id: this.userId,
      version: 1,
      summary: input.summary,
      snapshot_json: JSON.stringify(input.snapshot),
      created_at_ms: input.nowMs,
      created_by: 'chat',
      deleted_at_ms: null,
    };
    const versionInsert = await this.client.from('program_proposal_versions').insert(versionRow);
    this.throwIfWriteFailed('program_proposal_versions', versionInsert.error);
    return mapVersion(versionRow);
  }

  async appendProposalVersion(input: {
    proposalId: string;
    snapshot: ProgramSnapshot;
    summary: string;
    nowMs: number;
  }): Promise<ProgramProposalVersionRecord> {
    await this.assertNotAssigned(input.proposalId);
    const proposal = await this.getProposal(input.proposalId);
    if (!proposal) throw new NotFoundError('proposal', input.proposalId);
    if (proposal.status !== 'DRAFT') {
      throw new AssignedProgramImmutableError(input.proposalId);
    }
    const nextVersion = proposal.currentVersion + 1;
    const versionRow = {
      proposal_id: input.proposalId,
      user_id: this.userId,
      version: nextVersion,
      summary: input.summary,
      snapshot_json: JSON.stringify(input.snapshot),
      created_at_ms: input.nowMs,
      created_by: 'chat',
      deleted_at_ms: null,
    };
    const versionInsert = await this.client.from('program_proposal_versions').insert(versionRow);
    this.throwIfWriteFailed('program_proposal_versions', versionInsert.error);

    const update = await this.client
      .from('program_proposals')
      .update({
        name: input.snapshot.name,
        current_version: nextVersion,
        updated_at_ms: input.nowMs,
      })
      .eq('id', input.proposalId)
      .eq('user_id', this.userId)
      .eq('status', 'DRAFT');
    this.throwIfWriteFailed('program_proposals', update.error);
    return mapVersion(versionRow);
  }

  /** Exposed for tests: service role is a process secret, never a tool field. */
  usesServiceRole(): boolean {
    return this.usingServiceRole;
  }

  private async assertNotAssigned(programId: string): Promise<void> {
    const cycle = await this.getProgramCycle(programId);
    if (cycle && (cycle.status === 'ACTIVE' || cycle.status === 'COMPLETED')) {
      throw new AssignedProgramImmutableError(programId);
    }
  }

  private async selectUserRows<T>(
    table: string,
    options: { deletedNull?: boolean; extraEq?: Record<string, string> } = {},
  ): Promise<T[] | 'missing'> {
    let query = this.client.from(table).select('*').eq('user_id', this.userId);
    if (options.deletedNull) {
      query = query.is('deleted_at_ms', null);
    }
    if (options.extraEq) {
      for (const [column, value] of Object.entries(options.extraEq)) {
        query = query.eq(column, value);
      }
    }
    const result = (await query) as QueryResult<T>;
    if (result.error) {
      if (isMissingRelation(result.error)) return 'missing';
      throw new TemperMcpError('SUPABASE_QUERY', `${table}: ${result.error.message}`);
    }
    return result.data ?? [];
  }

  private throwIfWriteFailed(table: string, error: { message: string; code?: string } | null): void {
    if (!error) return;
    if (isMissingRelation(error)) {
      throw new TemperMcpError(
        'PROPOSAL_TABLES_MISSING',
        `${table} is not on this project yet. Apply mcp-server/src/schema/phase-2-mcp-proposal-ddl.sql after owner review. Assigned program_cycles are never written.`,
      );
    }
    throw new TemperMcpError('SUPABASE_WRITE', `${table}: ${error.message}`);
  }
}

function isMissingRelation(error: { message: string; code?: string }): boolean {
  const message = error.message.toLowerCase();
  return (
    error.code === '42P01' ||
    error.code === 'PGRST205' ||
    message.includes('does not exist') ||
    message.includes('could not find the table')
  );
}

function mapGym(row: Record<string, unknown>): GymRecord {
  return {
    id: String(row.id),
    name: String(row.name),
    shortName: String(row.short_name ?? row.shortName ?? ''),
    badge: String(row.badge ?? ''),
    sortOrder: Number(row.sort_order ?? row.sortOrder ?? 0),
    archivedAtMs: row.archived_at_ms == null && row.archivedAtMs == null
      ? null
      : Number(row.archived_at_ms ?? row.archivedAtMs),
    createdAtMs: Number(row.created_at_ms ?? row.createdAtMs ?? 0),
    updatedAtMs: Number(row.updated_at_ms ?? row.updatedAtMs ?? 0),
  };
}

function mapCycle(row: Record<string, unknown>): ProgramCycleRecord {
  return {
    id: String(row.id),
    name: String(row.name),
    splitKind: (String(row.split_kind) as ProgramSplitKind) || 'KINOBODY_AB',
    startEpochDay: Number(row.start_epoch_day),
    weeks: Number(row.weeks),
    currentWeek: Number(row.current_week),
    blockIndex: Number(row.block_index),
    isDeload: Boolean(row.is_deload),
    historyScope: (String(row.history_scope) as ProgramHistoryScope) || 'SHARED',
    gymId: (row.gym_id as string | null) ?? null,
    status: (String(row.status) as ProgramCycleStatus) || 'ACTIVE',
    createdAtMs: Number(row.created_at_ms),
    updatedAtMs: Number(row.updated_at_ms),
  };
}

function mapProposal(row: Record<string, unknown>): ProgramProposalRecord {
  return {
    id: String(row.id),
    name: String(row.name),
    status: 'DRAFT',
    currentVersion: Number(row.current_version),
    createdAtMs: Number(row.created_at_ms),
    updatedAtMs: Number(row.updated_at_ms),
  };
}

function mapVersion(row: Record<string, unknown>): ProgramProposalVersionRecord {
  const snapshotRaw = row.snapshot_json;
  const snapshot =
    typeof snapshotRaw === 'string'
      ? (JSON.parse(snapshotRaw) as ProgramSnapshot)
      : (snapshotRaw as ProgramSnapshot);
  return {
    proposalId: String(row.proposal_id),
    version: Number(row.version),
    summary: String(row.summary ?? ''),
    snapshot,
    createdAtMs: Number(row.created_at_ms),
    createdBy: 'chat',
  };
}

export function assertUserScope(filters: Array<{ column: string; value: string }>, userId: string): void {
  const scoped = filters.some((filter) => filter.column === 'user_id' && filter.value === userId);
  if (!scoped) {
    throw new TemperMcpError('USER_SCOPE', 'Supabase queries must filter user_id.');
  }
}
