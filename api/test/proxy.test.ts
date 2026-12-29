import { expect, it } from 'vitest';
import { buildApp } from '../src/app.js';
const ip = async (hops: number) => {
  const app = buildApp({ jwtSecret: 'x'.repeat(40), trustProxyHops: hops });
  app.get('/ip', async (r) => r.ip);
  return (await app.inject({ url: '/ip', headers: { 'x-forwarded-for': '6.6.6.6, 1.2.3.4' } }))
    .body;
};
it('trusts only the set number of proxies', async () => {
  expect(await ip(0)).toBe('127.0.0.1');
  expect(await ip(1)).toBe('1.2.3.4');
  expect(await ip(2)).toBe('6.6.6.6');
});
