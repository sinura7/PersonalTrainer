import { assertSupabaseConfig, loadConfig, type ServerConfig } from '../config.js';
import { ownerSeed } from '../seed/ownerSeed.js';
import { SupabaseUserSession } from '../supabaseAuth.js';
import { MemoryTemperRepository } from './memoryRepository.js';
import type { TemperRepository } from './port.js';
import { SupabaseTemperRepository } from './supabaseRepository.js';

export async function createRepository(config: ServerConfig = loadConfig()): Promise<TemperRepository> {
  if (config.adapter === 'supabase') {
    const supabase = assertSupabaseConfig(config);
    if (supabase.authMode === 'password') {
      if (!supabase.email || !supabase.password) {
        throw new Error('SUPABASE_EMAIL and SUPABASE_PASSWORD are required for password auth.');
      }
      const session = new SupabaseUserSession({
        url: supabase.url,
        anonKey: supabase.key,
        email: supabase.email,
        password: supabase.password,
      });
      await session.start();
      return new SupabaseTemperRepository({
        url: supabase.url,
        key: supabase.key,
        accessToken: null,
        userId: supabase.userId,
        usingServiceRole: false,
        session,
      });
    }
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
