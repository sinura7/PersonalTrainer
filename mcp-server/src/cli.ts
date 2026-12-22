/**
 * Local helper: invoke one tool against the seeded memory adapter and print JSON.
 * Usage: npx tsx src/cli.ts gym_list
 */
import { MemoryTemperRepository } from './repository/memoryRepository.js';
import { ownerSeed } from './seed/ownerSeed.js';
import {
  exerciseSearch,
  gymList,
  historyExerciseByGym,
  historyPrs,
  programList,
} from './tools/handlers.js';

async function main(): Promise<void> {
  const repo = new MemoryTemperRepository(ownerSeed());
  const tool = process.argv[2] ?? 'gym_list';
  let result;
  switch (tool) {
    case 'gym_list':
      result = await gymList(repo);
      break;
    case 'exercise_search':
      result = await exerciseSearch(repo, { query: process.argv[3] ?? 'cable' });
      break;
    case 'history_exercise_by_gym':
      result = await historyExerciseByGym(repo, {
        exerciseId: process.argv[3] ?? 'ex-overhead-cable-triceps-extension',
        gymId: process.argv[4] ?? 'gym-af-contrelle',
      });
      break;
    case 'history_prs':
      result = await historyPrs(repo, { gymId: process.argv[3] ?? 'gym-af-contrelle' });
      break;
    case 'program_list':
      result = await programList(repo);
      break;
    default:
      throw new Error(`Unknown tool ${tool}`);
  }
  process.stdout.write(`${JSON.stringify(result, null, 2)}\n`);
}

main().catch((error: unknown) => {
  console.error(error instanceof Error ? error.message : error);
  process.exit(1);
});
