import { MongoMemoryReplSet } from 'mongodb-memory-server';
import mongoose from 'mongoose';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildApp } from '../src/app.js';

const app = buildApp({ jwtSecret: 'test-secret-that-is-at-least-32-characters' });
let database: MongoMemoryReplSet;

beforeAll(async () => {
  database = await MongoMemoryReplSet.create({ replSet: { count: 1 } });
});

afterAll(async () => {
  await app.close();
  await mongoose.disconnect();
  await database.stop();
});

describe('health', () => {
  it('reports unavailable without a database', async () => {
    const response = await app.inject({ url: '/health' });
    expect(response.statusCode).toBe(503);
  });

  it('reports ok once the database is connected', async () => {
    await mongoose.connect(database.getUri());
    const response = await app.inject({ url: '/health' });
    expect(response.statusCode).toBe(200);
    expect(response.json()).toEqual({ status: 'ok' });
  });

  it('returns the common error shape for unknown routes', async () => {
    const response = await app.inject({ url: '/nope' });
    expect(response.json().error.code).toBe('NOT_FOUND');
  });
});
