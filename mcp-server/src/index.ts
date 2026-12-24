#!/usr/bin/env node
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js';
import { loadConfig, redactSecrets } from './config.js';
import { createRepository } from './repository/createRepository.js';
import { createTemperMcpServer } from './server.js';

async function main(): Promise<void> {
  const config = loadConfig();
  const repo = await createRepository(config);
  const server = createTemperMcpServer(repo);
  const transport = new StdioServerTransport();
  await server.connect(transport);
}

main().catch((error: unknown) => {
  const message = error instanceof Error ? error.message : String(error);
  console.error(redactSecrets(message));
  process.exit(1);
});
