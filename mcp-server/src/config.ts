export type AdapterKind = 'memory' | 'supabase';

export type SupabaseAuthMode = 'service_role' | 'password' | 'access_token';

export interface ServerConfig {
  adapter: AdapterKind;
  userId: string | null;
  supabaseUrl: string | null;
  supabaseAnonKey: string | null;
  supabaseAccessToken: string | null;
  supabaseServiceRoleKey: string | null;
  supabaseEmail: string | null;
  supabasePassword: string | null;
}

export interface ResolvedSupabaseConfig {
  url: string;
  userId: string;
  key: string;
  accessToken: string | null;
  usingServiceRole: boolean;
  authMode: SupabaseAuthMode;
  email: string | null;
  password: string | null;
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
    supabaseEmail: env.SUPABASE_EMAIL?.trim() || null,
    supabasePassword: env.SUPABASE_PASSWORD?.trim() || null,
  };
}

export function assertSupabaseConfig(config: ServerConfig): ResolvedSupabaseConfig {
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
      authMode: 'service_role',
      email: null,
      password: null,
    };
  }

  const hasEmail = Boolean(config.supabaseEmail);
  const hasPassword = Boolean(config.supabasePassword);
  if (hasEmail !== hasPassword) {
    throw new Error('Set both SUPABASE_EMAIL and SUPABASE_PASSWORD, or neither.');
  }

  if (hasEmail && hasPassword) {
    if (!config.supabaseAnonKey) {
      throw new Error('SUPABASE_ANON_KEY is required with SUPABASE_EMAIL and SUPABASE_PASSWORD.');
    }
    return {
      url: config.supabaseUrl,
      userId: config.userId,
      key: config.supabaseAnonKey,
      accessToken: null,
      usingServiceRole: false,
      authMode: 'password',
      email: config.supabaseEmail,
      password: config.supabasePassword,
    };
  }

  if (!config.supabaseAnonKey || !config.supabaseAccessToken) {
    throw new Error(
      'Set SUPABASE_EMAIL and SUPABASE_PASSWORD, or SUPABASE_ACCESS_TOKEN and SUPABASE_ANON_KEY, or SUPABASE_SERVICE_ROLE_KEY, for the supabase adapter.',
    );
  }
  return {
    url: config.supabaseUrl,
    userId: config.userId,
    key: config.supabaseAnonKey,
    accessToken: config.supabaseAccessToken,
    usingServiceRole: false,
    authMode: 'access_token',
    email: null,
    password: null,
  };
}

/** Keys that must never appear in tool results or logs. */
export function secretEnvNames(): string[] {
  return [
    'SUPABASE_SERVICE_ROLE_KEY',
    'SUPABASE_ACCESS_TOKEN',
    'SUPABASE_ANON_KEY',
    'SUPABASE_PASSWORD',
  ];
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
