import { describe, expect, it } from 'vitest';
import {
  createRefreshingFetch,
  SupabaseUserSession,
  type AuthSessionTokens,
  type PasswordAuthClient,
} from '../src/supabaseAuth.js';

function tokens(overrides: Partial<AuthSessionTokens> = {}): AuthSessionTokens {
  return {
    accessToken: 'access-1',
    refreshToken: 'refresh-1',
    expiresAtMs: 1_000_000,
    ...overrides,
  };
}

function fakeAuth(handlers: {
  signIn?: () => Promise<AuthSessionTokens>;
  refresh?: (refreshToken: string) => Promise<AuthSessionTokens>;
}): PasswordAuthClient & { signInCalls: number; refreshCalls: string[] } {
  const state = {
    signInCalls: 0,
    refreshCalls: [] as string[],
    async signInWithPassword() {
      state.signInCalls += 1;
      if (handlers.signIn) return handlers.signIn();
      return tokens({ accessToken: `access-signin-${state.signInCalls}` });
    },
    async refreshSession(refreshToken: string) {
      state.refreshCalls.push(refreshToken);
      if (handlers.refresh) return handlers.refresh(refreshToken);
      return tokens({
        accessToken: `access-refresh-${state.refreshCalls.length}`,
        refreshToken: `refresh-${state.refreshCalls.length + 1}`,
        expiresAtMs: 2_000_000,
      });
    },
  };
  return state;
}

describe('Supabase email session', () => {
  it('signs in with email and password on start', async () => {
    const auth = fakeAuth({});
    const session = new SupabaseUserSession({
      url: 'https://example.supabase.co',
      anonKey: 'anon',
      email: 'allen@example.com',
      password: 'secret-password',
      authClient: auth,
      now: () => 0,
    });
    await session.start();
    expect(auth.signInCalls).toBe(1);
    expect(await session.getAccessToken()).toBe('access-signin-1');
  });

  it('refreshes before the access token expires', async () => {
    let now = 0;
    const auth = fakeAuth({
      signIn: async () => tokens({ expiresAtMs: 100_000 }),
    });
    const session = new SupabaseUserSession({
      url: 'https://example.supabase.co',
      anonKey: 'anon',
      email: 'allen@example.com',
      password: 'secret-password',
      authClient: auth,
      now: () => now,
      refreshSkewMs: 60_000,
    });
    await session.start();
    now = 50_000;
    expect(await session.getAccessToken()).toBe('access-refresh-1');
    expect(auth.refreshCalls).toEqual(['refresh-1']);
    expect(auth.signInCalls).toBe(1);
  });

  it('falls back to password sign-in when refresh fails', async () => {
    const auth = fakeAuth({
      signIn: async () => tokens({ accessToken: 'access-after-fallback', expiresAtMs: 100_000 }),
      refresh: async () => {
        throw new Error('refresh failed');
      },
    });
    const session = new SupabaseUserSession({
      url: 'https://example.supabase.co',
      anonKey: 'anon',
      email: 'allen@example.com',
      password: 'secret-password',
      authClient: auth,
      now: () => 90_000,
      refreshSkewMs: 60_000,
    });
    await session.start();
    expect(await session.getAccessToken()).toBe('access-after-fallback');
    expect(auth.refreshCalls).toEqual(['refresh-1']);
    expect(auth.signInCalls).toBe(2);
  });

  it('retries once after a 401 by renewing the session', async () => {
    const auth = fakeAuth({
      signIn: async () => tokens({ accessToken: 'access-1', expiresAtMs: 1_000_000 }),
      refresh: async () => tokens({ accessToken: 'access-2', expiresAtMs: 2_000_000 }),
    });
    const session = new SupabaseUserSession({
      url: 'https://example.supabase.co',
      anonKey: 'anon',
      email: 'allen@example.com',
      password: 'secret-password',
      authClient: auth,
      now: () => 0,
    });
    await session.start();

    const seen: string[] = [];
    const fetchImpl: typeof fetch = async (_input, init) => {
      const header = new Headers(init?.headers).get('Authorization') ?? '';
      seen.push(header);
      if (header === 'Bearer access-1') {
        return new Response('expired', { status: 401 });
      }
      return new Response('ok', { status: 200 });
    };

    const refreshingFetch = createRefreshingFetch(session, fetchImpl);
    const response = await refreshingFetch('https://example.supabase.co/rest/v1/gyms');
    expect(response.status).toBe(200);
    expect(seen).toEqual(['Bearer access-1', 'Bearer access-2']);
    expect(auth.refreshCalls).toEqual(['refresh-1']);
  });
});
