export type AdapterKind = 'memory' | 'supabase';

export interface ServerConfig {
  adapter: AdapterKind;
  userId: string | null;
  supabaseUrl: string | null;
  supabaseAnonKey: string | null;
  supabaseAccessToken: string | null;
  supabaseServiceRoleKey: string | null;
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): ServerConfig {
  const adapterRaw = (env.TEMPER_MCP_ADAPTER ?? 'memory').trim().toLowerCase();
  const adapter: AdapterKind = adapterRaw === 'supabase' ? 'supabase' : 'memory';
  return {
    adapter,
    userId: env.TEMPER_USER_ID?.trim() || null,
    supabaseUrl: env.SUPABASE_URL?.trim() || null,
    supabaseAnonKey: env.SUPABASE_ANON_KEY?.trim() || null,
    supabaseAccessToken: env.SUPABASE_ACCESS_TOKEN?.trim() || null,
    supabaseServiceRoleKey: env.SUPABASE_SERVICE_ROLE_KEY?.trim() || null,
  };
}

export function assertSupabaseConfig(config: ServerConfig): {
  url: string;
  userId: string;
  key: string;
  accessToken: string | null;
  usingServiceRole: boolean;
} {
  if (!config.supabaseUrl) {
    throw new Error('SUPABASE_URL is required when TEMPER_MCP_ADAPTER=supabase.');
  }
  if (!config.userId) {
    throw new Error('TEMPER_USER_ID is required when TEMPER_MCP_ADAPTER=supabase.');
  }
  if (config.supabaseServiceRoleKey) {
    return {
      url: config.supabaseUrl,
      userId: config.userId,
      key: config.supabaseServiceRoleKey,
      accessToken: config.supabaseServiceRoleKey,
      usingServiceRole: true,
    };
  }
  if (!config.supabaseAnonKey || !config.supabaseAccessToken) {
    throw new Error(
      'Set SUPABASE_ACCESS_TOKEN and SUPABASE_ANON_KEY, or SUPABASE_SERVICE_ROLE_KEY, for the supabase adapter.',
    );
  }
  return {
    url: config.supabaseUrl,
    userId: config.userId,
    key: config.supabaseAnonKey,
    accessToken: config.supabaseAccessToken,
    usingServiceRole: false,
  };
}

/** Keys that must never appear in tool results or logs. */
export function secretEnvNames(): string[] {
  return ['SUPABASE_SERVICE_ROLE_KEY', 'SUPABASE_ACCESS_TOKEN', 'SUPABASE_ANON_KEY'];
}

export function redactSecrets(text: string, env: NodeJS.ProcessEnv = process.env): string {
  let out = text;
  for (const name of secretEnvNames()) {
    const value = env[name];
    if (value && value.length > 0) {
      out = out.split(value).join(`[redacted ${name}]`);
    }
  }
  return out;
}
