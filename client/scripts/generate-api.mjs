import { mkdir, readFile, writeFile } from 'node:fs/promises';
import openapiTS from 'openapi-typescript';

const schema = new URL('../../server/src/main/openapi/firefighters-api.yaml', import.meta.url);
const output = new URL('../src/generated/firefighters-api.d.ts', import.meta.url);
const declaration = await openapiTS(schema);

if (process.argv.includes('--check')) {
  const existing = await readFile(output, 'utf8').catch(error => {
    if (error.code === 'ENOENT') return null;
    throw error;
  });
  if (existing !== declaration) {
    console.error('API types are missing or outdated. Run npm run generate:api.');
    process.exitCode = 1;
  } else {
    console.log('API types are up to date.');
  }
} else {
  await mkdir(new URL('.', output), { recursive: true });
  await writeFile(output, declaration);
  console.log('Generated src/generated/firefighters-api.d.ts.');
}
