import { Client } from '@modelcontextprotocol/sdk/client/index.js';
import { InMemoryTransport } from '@modelcontextprotocol/sdk/inMemory.js';
import { describe, expect, it } from 'vitest';
import { MemoryTemperRepository } from '../src/repository/memoryRepository.js';
import { ownerSeed } from '../src/seed/ownerSeed.js';
import { createTemperMcpServer } from '../src/server.js';

describe('MCP protocol surface', () => {
  it('registers the Phase 2 tools and serves gym_list over MCP', async () => {
    const repo = new MemoryTemperRepository(ownerSeed());
    const server = createTemperMcpServer(repo);
    const client = new Client({ name: 'temper-test-client', version: '0.0.1' });
    const [clientTransport, serverTransport] = InMemoryTransport.createLinkedPair();
    await Promise.all([server.connect(serverTransport), client.connect(clientTransport)]);

    const listed = await client.listTools();
    const names = listed.tools.map((tool) => tool.name).sort();
    expect(names).toEqual([
      'exercise_search',
      'gym_list',
      'history_exercise_by_gym',
      'history_prs',
      'program_diff',
      'program_edit',
      'program_list',
      'program_preview',
      'program_propose',
    ]);

    const result = await client.callTool({ name: 'gym_list', arguments: {} });
    const text = Array.isArray(result.content)
      ? result.content.map((item) => ('text' in item ? item.text : '')).join('\n')
      : '';
    expect(text).toContain('gym-af-contrelle');
    expect(text).toContain('Anytime Fitness Cotrelle');
    expect(text).not.toContain('SUPABASE_SERVICE_ROLE_KEY');

    await client.close();
    await server.close();
  });
});
