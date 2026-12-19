import { existsSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';

const raw = (process.env.API_BASE_URL ?? '').trim();
const normalized = raw.replace(/\/+$/, '');

if (normalized && !/^https?:\/\//i.test(normalized)) {
  console.error(
    `Invalid API_BASE_URL "${raw}". Expected an http:// or https:// origin (for example https://sakan-api.onrender.com).`,
  );
  process.exit(1);
}

const distDir = resolve(process.cwd(), 'dist', 'frontend', 'browser');
if (existsSync(distDir)) {
  const target = resolve(distDir, 'api-config.js');
  writeFileSync(target, `globalThis.__SAKAN_API_BASE_URL__ = ${JSON.stringify(normalized)};\n`, 'utf8');
  console.log(`Wrote ${target} with API_BASE_URL=${normalized || '(same-origin)'}`);
}
