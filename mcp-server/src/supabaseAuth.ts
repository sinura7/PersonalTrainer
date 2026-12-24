import { createClient, type SupabaseClient } from '@supabase/supabase-js';

export interface AuthSessionTokens {
  accessToken: string;
  refreshToken: string;
  expiresAtMs: number;
}

export interface PasswordAuthClient {
  signInWithPassword(email: string, password: string): Promise<AuthSessionTokens>;
  refreshSession(refreshToken: string): Promise<AuthSessionTokens>;
}

export interface SupabaseUserSessionOptions {
  url: string;
  anonKey: string;
  email: string;
  password: string;
  now?: () => number;
  refreshSkewMs?: number;
  authClient?: PasswordAuthClient;
}

const DEFAULT_REFRESH_SKEW_MS = 60_000;

/**
 * Signed-in user session for the local stdio MCP server.
 * Access tokens expire after about an hour; this renews them from the
 * refresh token and falls back to password sign-in. Tokens and passwords
 * stay in this process and are never logged.
 */
export class SupabaseUserSession {
  private readonly email: string;
  private readonly password: string;
  private readonly now: () => number;
  private readonly refreshSkewMs: number;
  private readonly authClient: PasswordAuthClient;
  private tokens: AuthSessionTokens | null = null;
  private inflight: Promise<string> | null = null;

  constructor(options: SupabaseUserSessionOptions) {
    this.email = options.email;
    this.password = options.password;
    this.now = options.now ?? (() => Date.now());
    this.refreshSkewMs = options.refreshSkewMs ?? DEFAULT_REFRESH_SKEW_MS;
    this.authClient = options.authClient ?? createPasswordAuthClient(options.url, options.anonKey);
  }

  async start(): Promise<void> {
    await this.signInWithPassword();
  }

  async getAccessToken(): Promise<string> {
    if (this.inflight) return this.inflight;
    this.inflight = this.resolveAccessToken().finally(() => {
      this.inflight = null;
    });
    return this.inflight;
  }

  async recoverFromUnauthorized(): Promise<string> {
    if (this.inflight) return this.inflight;
    this.inflight = this.renewOrSignIn().finally(() => {
      this.inflight = null;
    });
    return this.inflight;
  }

  private async resolveAccessToken(): Promise<string> {
    if (!this.tokens) {
      return this.signInWithPassword();
    }
    if (this.now() >= this.tokens.expiresAtMs - this.refreshSkewMs) {
      return this.renewOrSignIn();
    }
    return this.tokens.accessToken;
  }

  private async renewOrSignIn(): Promise<string> {
    const refreshToken = this.tokens?.refreshToken;
    if (refreshToken) {
      try {
        this.tokens = await this.authClient.refreshSession(refreshToken);
        return this.tokens.accessToken;
      } catch {
        // Refresh can fail after a long idle period; password sign-in is the fallback.
      }
    }
    return this.signInWithPassword();
  }

  private async signInWithPassword(): Promise<string> {
    this.tokens = await this.authClient.signInWithPassword(this.email, this.password);
    return this.tokens.accessToken;
  }
}

export function createPasswordAuthClient(url: string, anonKey: string): PasswordAuthClient {
  const client = createClient(url, anonKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  return {
    signInWithPassword: (email, password) => signIn(client, email, password),
    refreshSession: (refreshToken) => refresh(client, refreshToken),
  };
}

export function createRefreshingFetch(
  session: SupabaseUserSession,
  fetchImpl: typeof fetch = fetch,
): typeof fetch {
  return async (input, init) => {
    const token = await session.getAccessToken();
    const first = await fetchImpl(input, withBearer(init, token));
    if (first.status !== 401) return first;
    const renewed = await session.recoverFromUnauthorized();
    return fetchImpl(input, withBearer(init, renewed));
  };
}

function withBearer(init: RequestInit | undefined, token: string): RequestInit {
  const headers = new Headers(init?.headers);
  headers.set('Authorization', `Bearer ${token}`);
  return { ...init, headers };
}

async function signIn(
  client: SupabaseClient,
  email: string,
  password: string,
): Promise<AuthSessionTokens> {
  const { data, error } = await client.auth.signInWithPassword({ email, password });
  if (error || !data.session) {
    throw new Error('Supabase email sign-in failed.');
  }
  return tokensFromSession(data.session);
}

async function refresh(client: SupabaseClient, refreshToken: string): Promise<AuthSessionTokens> {
  const { data, error } = await client.auth.refreshSession({ refresh_token: refreshToken });
  if (error || !data.session) {
    throw new Error('Supabase session refresh failed.');
  }
  return tokensFromSession(data.session);
}

function tokensFromSession(session: {
  access_token: string;
  refresh_token: string;
  expires_at?: number;
  expires_in?: number;
}): AuthSessionTokens {
  const expiresAtMs =
    session.expires_at != null
      ? session.expires_at * 1000
      : Date.now() + (session.expires_in ?? 3600) * 1000;
  return {
    accessToken: session.access_token,
    refreshToken: session.refresh_token,
    expiresAtMs,
  };
}
