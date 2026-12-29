import mongoose from 'mongoose';
import { buildApp } from './app.js';
import { loadEnv } from './config/env.js';

const env = loadEnv();
const app = buildApp({
  jwtSecret: env.JWT_SECRET,
  logger: true,
  trustProxyHops: env.TRUST_PROXY_HOPS,
});

try {
  await mongoose.connect(env.MONGODB_URI, { serverSelectionTimeoutMS: 5000 });
  await app.listen({ host: env.HOST, port: env.PORT });
} catch (error) {
  app.log.error(error, 'Could not start. Is the database running? Try: pnpm run db');
  process.exit(1);
}

for (const signal of ['SIGINT', 'SIGTERM'] as const) {
  process.once(signal, async () => {
    await app.close();
    await mongoose.disconnect();
    process.exit(0);
  });
}
