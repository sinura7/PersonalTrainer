import { assertSupabaseConfig, loadConfig, type ServerConfig } from '../config.js';
import { ownerSeed } from '../seed/ownerSeed.js';
import { MemoryTemperRepository } from './memoryRepository.js';
import type { TemperRepository } from './port.js';
import { SupabaseTemperRepository } from './supabaseRepository.js';

export function createRepository(config: ServerConfig = loadConfig()): TemperRepository {
  if (config.adapter === 'supabase') {
    const supabase = assertSupabaseConfig(config);
    return new SupabaseTemperRepository({
      url: supabase.url,
      key: supabase.key,
      accessToken: supabase.accessToken,
      userId: supabase.userId,
      usingServiceRole: supabase.usingServiceRole,
    });
  }
  return new MemoryTemperRepository(ownerSeed());
}
