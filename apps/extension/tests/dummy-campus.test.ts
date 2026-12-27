import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';
import { dummyCampus } from '../vite/dummy-campus';

const env = { SULO_UJI_SIKOLA: 'http://192.168.0.9:8080', SULO_UJI_NEOSIA: 'http://192.168.0.9:8081', SULO_UJI_NEOSIA_API: 'http://192.168.0.9:8082', SULO_UJI_SIPAKAMASE: 'http://192.168.0.9:8083' };
const source = (file: string) => fileURLToPath(new URL(`../../../packages/core/src/${file}`, import.meta.url));

describe('the dummy build', () => {
  it('has every campus address rewritten, the API apart from the app', () => {
    const { rewrite } = dummyCampus(env);
    expect(rewrite("['https://sikola-v2.unhas.ac.id/*', 'https://api.neosia.unhas.ac.id', 'https://neosia.unhas.ac.id/login', 'sipakamase.unhas.ac.id']")).toBe("['http://192.168.0.9:8080/*', 'http://192.168.0.9:8082', 'http://192.168.0.9:8081/login', '192.168.0.9:8083']");
  });

  it('still finds each piece of source it changes', () => {
    const { plugin } = dummyCampus(env);
    for (const file of ['neosia/match.ts', 'sync/relogin.ts', 'neosia/bridge.ts', 'moodle/write-calls.ts']) {
      const path = source(file);
      expect(plugin.transform(readFileSync(path, 'utf8'), path)?.code, file).not.toMatch(/https:'|crypto\.subtle|unhas\.ac\.id/);
      expect(() => plugin.transform('changed', path), file).toThrow(/update vite/);
    }
  });

  it('takes no address outside a private network, and none that is missing', () => {
    expect(() => dummyCampus({})).toThrow(/SULO_UJI_SIKOLA/);
    for (const bad of ['https://sikola-v2.unhas.ac.id', 'http://example.org:8080', 'http://8.8.8.8:80', 'http://192.168.0.9']) expect(() => dummyCampus({ ...env, SULO_UJI_SIKOLA: bad }), bad).toThrow();
  });
});
