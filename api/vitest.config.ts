import { existsSync } from 'node:fs';
import { defineConfig } from 'vitest/config';

// Use the installed mongod for tests instead of downloading one.
const localMongod = '/opt/homebrew/bin/mongod';

export default defineConfig({
  test: {
    env: existsSync(localMongod) ? { MONGOMS_SYSTEM_BINARY: localMongod } : {},
    testTimeout: 30_000,
    hookTimeout: 60_000,
  },
});
