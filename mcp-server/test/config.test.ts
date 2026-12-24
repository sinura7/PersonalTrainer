import { describe, expect, it } from 'vitest';
import { assertSupabaseConfig, loadConfig, redactSecrets } from '../src/config.js';

const BASE = {
  TEMPER_MCP_ADAPTER: 'supabase',
  TEMPER_USER_ID: 'user-1',
  SUPABASE_URL: 'https://example.supabase.co',
  SUPABASE_ANON_KEY: 'anon-key',
};

describe('supabase adapter config', () => {
  it('accepts email and password with the anon key', () => {
    const config = loadConfig({
      ...BASE,
      SUPABASE_EMAIL: 'allen@example.com',
      SUPABASE_PASSWORD: 'secret-password',
    });
    const resolved = assertSupabaseConfig(config);
    expect(resolved.authMode).toBe('password');
    expect(resolved.usingServiceRole).toBe(false);
    expect(resolved.email).toBe('allen@example.com');
    expect(resolved.password).toBe('secret-password');
    expect(resolved.accessToken).toBeNull();
  });

  it('keeps the access-token path when email is absent', () => {
    const resolved = assertSupabaseConfig(
      loadConfig({
        ...BASE,
        SUPABASE_ACCESS_TOKEN: 'user-token',
      }),
    );
    expect(resolved.authMode).toBe('access_token');
    expect(resolved.accessToken).toBe('user-token');
  });

  it('keeps the service-role path', () => {
    const resolved = assertSupabaseConfig(
      loadConfig({
        TEMPER_MCP_ADAPTER: 'supabase',
        TEMPER_USER_ID: 'user-1',
        SUPABASE_URL: 'https://example.supabase.co',
        SUPABASE_SERVICE_ROLE_KEY: 'service-role',
      }),
    );
    expect(resolved.authMode).toBe('service_role');
    expect(resolved.usingServiceRole).toBe(true);
  });

  it('rejects email without password', () => {
    expect(() =>
      assertSupabaseConfig(
        loadConfig({
          ...BASE,
          SUPABASE_EMAIL: 'allen@example.com',
        }),
      ),
    ).toThrow(/SUPABASE_EMAIL and SUPABASE_PASSWORD/);
  });

  it('rejects password auth without the anon key', () => {
    expect(() =>
      assertSupabaseConfig(
        loadConfig({
          TEMPER_MCP_ADAPTER: 'supabase',
          TEMPER_USER_ID: 'user-1',
          SUPABASE_URL: 'https://example.supabase.co',
          SUPABASE_EMAIL: 'allen@example.com',
          SUPABASE_PASSWORD: 'secret-password',
        }),
      ),
    ).toThrow(/SUPABASE_ANON_KEY/);
  });

  it('redacts the password from log text', () => {
    const redacted = redactSecrets('login failed for secret-password', {
      SUPABASE_PASSWORD: 'secret-password',
    });
    expect(redacted).toBe('login failed for [redacted SUPABASE_PASSWORD]');
    expect(redacted).not.toContain('secret-password');
  });
});
