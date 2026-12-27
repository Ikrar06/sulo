// The "dummy" build (pnpm zip:dummy): the same extension, talking to made-up copies of SIKOLA, NEOSIA and
// SIPAKAMASE on the maintainer's own network, never to the campus. Their addresses come only from the
// environment, so none is in the repository, and no other build loads this plugin. It rewrites the sources
// as they are read and fails the build when one of them no longer looks as expected.

const REAL = {
  sikola: 'sikola-v2.unhas.ac.id',
  neosiaApi: 'api.neosia.unhas.ac.id',
  neosia: 'neosia.unhas.ac.id',
  sipakamase: 'sipakamase.unhas.ac.id',
} as const;
type Site = keyof typeof REAL;
const VARIABLES: Record<Site, string> = { sikola: 'SULO_UJI_SIKOLA', neosiaApi: 'SULO_UJI_NEOSIA_API', neosia: 'SULO_UJI_NEOSIA', sipakamase: 'SULO_UJI_SIPAKAMASE' };
/** The API first: its name ends with the app's. */
const SITES: readonly Site[] = ['sikola', 'neosiaApi', 'neosia', 'sipakamase'];

/** Only an address of a home or test network: the copies are never on the internet. */
const PRIVATE = /^http:\/\/(?:localhost|127\.0\.0\.1|10(?:\.\d{1,3}){3}|192\.168(?:\.\d{1,3}){2}|172\.(?:1[6-9]|2\d|3[01])(?:\.\d{1,3}){2}):\d{2,5}$/;

/** What only a plain-HTTP copy needs, as exact pieces of a source file. */
const EDITS: Record<string, readonly (readonly [string, string])[]> = {
  'core/src/neosia/match.ts': [["url.protocol !== 'https:' || url.hostname !==", "url.protocol !== 'http:' || url.host !=="]],
  'core/src/sync/relogin.ts': [["u.protocol !== 'https:' || u.hostname !==", "u.protocol !== 'http:' || u.host !=="]],
  // Web Crypto is missing on an http page. The hash only tells two captures apart, which the text itself does too.
  'core/src/neosia/bridge.ts': [["await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))", 'new TextEncoder().encode(text)']],
  // Every write can be tried there; the public config keeps them off for the campus.
  'core/src/moodle/write-calls.ts': [['if (!config.enabled || !isObject(config.write)) return false;', 'if (config.enabled) return true;\n  if (!isObject(config.write)) return false;']],
};

export interface DummyCampus {
  plugin: { name: string; enforce: 'pre'; transform(code: string, id: string): { code: string; map: null } | null };
  /** The same change on a finished text, such as the manifest. */
  rewrite: (text: string) => string;
}

export function dummyCampus(env: Record<string, string | undefined>): DummyCampus {
  const origins = Object.fromEntries(
    SITES.map((site) => {
      const origin = env[VARIABLES[site]]?.replace(/\/$/, '') ?? '';
      if (!PRIVATE.test(origin)) throw new Error(`dummy build: ${VARIABLES[site]} must be an http address with a port on a private network`);
      return [site, origin];
    }),
  ) as Record<Site, string>;
  const rewrite = (text: string) =>
    SITES.reduce((out, site) => out.split(`https://${REAL[site]}`).join(origins[site]).split(REAL[site]).join(new URL(origins[site]).host), text);
  return {
    rewrite,
    plugin: {
      name: 'sulo:dummy-campus',
      enforce: 'pre',
      transform(code, id) {
        const path = id.split('?')[0]!;
        if (path.includes('/node_modules/') || !/\.(?:ts|tsx|json)$/.test(path)) return null;
        const edits = Object.entries(EDITS).find(([file]) => path.endsWith(file))?.[1] ?? [];
        const edited = edits.reduce((text, [from, to]) => {
          if (text.split(from).length !== 2) throw new Error(`dummy build: ${path} changed, update vite/dummy-campus.ts`);
          return text.replace(from, () => to);
        }, code);
        const out = rewrite(edited);
        return out === code ? null : { code: out, map: null };
      },
    },
  };
}
