import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js';
import { z } from 'zod';
import { redactSecrets } from './config.js';
import type { TemperRepository } from './repository/port.js';
import {
  exerciseSearch,
  gymList,
  historyExerciseByGym,
  historyPrs,
  programDiff,
  programEdit,
  programList,
  programPreview,
  programPropose,
  type ToolResult,
} from './tools/handlers.js';

function asMcp(result: ToolResult) {
  const payload = {
    ok: result.ok,
    data: result.data ?? null,
    error: result.error ?? null,
    text: redactSecrets(result.text),
  };
  return {
    content: [{ type: 'text' as const, text: JSON.stringify(payload, null, 2) }],
    isError: !result.ok,
  };
}

const weekdayEnum = z.enum([
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
]);

export function createTemperMcpServer(repo: TemperRepository): McpServer {
  const server = new McpServer({
    name: 'temper-mcp-server',
    version: '0.2.0',
  });

  server.tool('gym_list', 'List the five owner gyms. Cotrelle keeps id gym-af-contrelle.', {}, async () =>
    asMcp(await gymList(repo)),
  );

  server.tool(
    'exercise_search',
    'Search built-in catalog and custom exercises by name, alias, or equipment.',
    {
      query: z.string().optional(),
      equipment: z.string().optional(),
      limit: z.number().int().positive().max(100).optional(),
    },
    async (args) => asMcp(await exerciseSearch(repo, args)),
  );

  server.tool(
    'history_exercise_by_gym',
    'Per-exercise history in GymScope: machines stay at that gym; free weights are shared. Unassigned machine sets never appear.',
    {
      exerciseId: z.string(),
      gymId: z.string(),
      includeWarmups: z.boolean().optional(),
    },
    async (args) => asMcp(await historyExerciseByGym(repo, args)),
  );

  server.tool(
    'history_prs',
    'Personal records. Machine PRs bucket per gym; free-weight PRs are global. Unassigned machine PRs never enter a gym.',
    {
      gymId: z.string().optional(),
      exerciseId: z.string().optional(),
    },
    async (args) => asMcp(await historyPrs(repo, args)),
  );

  server.tool(
    'program_list',
    'List assigned program_cycles and draft proposals.',
    {},
    async () => asMcp(await programList(repo)),
  );

  server.tool(
    'program_propose',
    'Create a draft program version with week-by-week preview, gyms, deload weeks 4/8/12, and equipment flags. Does not assign.',
    {
      name: z.string(),
      startEpochDay: z.number().int(),
      weeks: z.number().int().positive().max(16).optional(),
      defaultGymId: z.string().nullable().optional(),
      gymByWeekday: z.record(weekdayEnum, z.string()).optional(),
    },
    async (args) =>
      asMcp(
        await programPropose(repo, {
          name: args.name,
          startEpochDay: args.startEpochDay,
          weeks: args.weeks,
          defaultGymId: args.defaultGymId,
          gymByWeekday: args.gymByWeekday,
        }),
      ),
  );

  server.tool(
    'program_edit',
    'Apply edits to a draft proposal, producing version n+1. Assigned program_cycles cannot be edited.',
    {
      proposalId: z.string(),
      name: z.string().optional(),
      swapGymWeekday: weekdayEnum.optional(),
      swapGymId: z.string().optional(),
      replaceFromExerciseId: z.string().optional(),
      replaceToExerciseId: z.string().optional(),
    },
    async (args) =>
      asMcp(
        await programEdit(repo, {
          proposalId: args.proposalId,
          edit: {
            name: args.name,
            swapGym:
              args.swapGymWeekday && args.swapGymId
                ? { weekday: args.swapGymWeekday, gymId: args.swapGymId }
                : undefined,
            replaceExercise:
              args.replaceFromExerciseId && args.replaceToExerciseId
                ? {
                    fromExerciseId: args.replaceFromExerciseId,
                    toExerciseId: args.replaceToExerciseId,
                  }
                : undefined,
          },
        }),
      ),
  );

  server.tool(
    'program_preview',
    'Render a proposal week by week: days, gyms, exercises, deload weeks, equipment flags.',
    {
      proposalId: z.string(),
      version: z.number().int().positive().optional(),
    },
    async (args) => asMcp(await programPreview(repo, args)),
  );

  server.tool(
    'program_diff',
    'Exact diff between two draft versions, or a draft against an assigned cycle summary.',
    {
      proposalId: z.string(),
      fromVersion: z.number().int().positive(),
      toVersion: z.number().int().positive().optional(),
      againstAssignedCycleId: z.string().optional(),
    },
    async (args) => asMcp(await programDiff(repo, args)),
  );

  return server;
}
