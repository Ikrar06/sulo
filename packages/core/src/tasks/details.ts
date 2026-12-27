// What the lecturer wrote about an assignment (2.0.0 extension), from the student's own view of it,
// /mod/assign/view.php?id={cmid}: the description, the files that come with it, and whether SIKOLA offers its own
// form. Nothing else on the page is read. Moodle 4.4 puts the description in #intro (activity_header.mustache);
// recognised by ids, file areas and query keys, never by words. Text level, no DOM, pure.

import { buildTree, elements, type HtmlElement } from '../html/tree';
import { SIKOLA_ORIGIN } from '../moodle/limits';

/** A piece of a paragraph; with `href`, a link the lecturer put there. */
export interface TextRun {
  text: string;
  href?: string;
}

export interface TaskFile {
  name: string;
  url: string;
}

export interface TaskPage {
  /** The description, a paragraph (or a list's line) each. */
  text: TextRun[][];
  files: TaskFile[];
  /** There are pictures in it, which only SIKOLA shows. */
  pictures: boolean;
  /** `form`: SIKOLA offers its form. `timed`: opening it starts a clock, so only the student does that, there. */
  opens: 'form' | 'timed' | null;
}

const MAX_TEXT = 8000;
const MAX_FILES = 20;
const FILE_AREA = /\/pluginfile\.php\/\d+\/mod_assign\/(?:introattachment|activityattachment)\//;
const BLOCKS = new Set(['p', 'div', 'li', 'ul', 'ol', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'table', 'tr', 'section', 'blockquote', 'pre', 'dl', 'dt', 'dd', 'hr']);

/** An address that may be opened from Sulo: the web only, and never one that carries a session. */
function safeUrl(href: string | null | undefined): string | null {
  if (!href) return null;
  try {
    const url = new URL(href, SIKOLA_ORIGIN);
    return (url.protocol === 'https:' || url.origin === SIKOLA_ORIGIN) && url.username === '' && !url.searchParams.has('sesskey') && !url.searchParams.has('token') ? url.href : null;
  } catch {
    return null;
  }
}

const hasClass = (el: HtmlElement, name: string) => (el.attrs.class ?? '').split(/\s+/).includes(name);
/** The list of files under the description, and words only a screen reader is told. */
const passedOver = (el: HtmlElement) => /^assign_files_tree/.test(el.attrs.id ?? '') || ['fileuploadsubmission', 'fileuploadsubmissiontime', 'sr-only', 'visually-hidden', 'accesshide'].some((c) => hasClass(el, c));

function fileOf(link: HtmlElement): TaskFile | null {
  const url = safeUrl(link.attrs.href);
  if (url === null || new URL(url).origin !== SIKOLA_ORIGIN || !FILE_AREA.test(new URL(url).pathname)) return null;
  const last = new URL(url).pathname.split('/').pop() ?? '';
  try {
    return { name: decodeURIComponent(last), url };
  } catch {
    return { name: last, url };
  }
}

function paragraphsOf(root: HtmlElement): TextRun[][] {
  const out: TextRun[][] = [];
  let line: TextRun[] = [];
  const end = () => {
    const runs = line.map((r) => ({ ...r, text: r.text.replace(/\s+/g, ' ') })).filter((r) => r.text !== '');
    if (runs.length > 0) {
      runs[0] = { ...runs[0]!, text: runs[0]!.text.trimStart() };
      runs[runs.length - 1] = { ...runs.at(-1)!, text: runs.at(-1)!.text.trimEnd() };
    }
    if (runs.some((r) => r.text !== '')) out.push(runs.filter((r) => r.text !== ''));
    line = [];
  };
  const add = (text: string, href: string | null) => {
    const last = line.at(-1);
    if (last && last.href === (href ?? undefined)) line[line.length - 1] = { ...last, text: last.text + text };
    else line.push(href === null ? { text } : { text, href });
  };
  const walk = (el: HtmlElement, href: string | null) => {
    for (const child of el.children) {
      if (typeof child === 'string') add(child, href);
      else if (child.tag === 'br') end();
      else if (!passedOver(child) && !(child.tag === 'a' && fileOf(child))) {
        const block = BLOCKS.has(child.tag);
        if (block) end();
        if (child.tag === 'td' || child.tag === 'th') add(' ', null);
        walk(child, child.tag === 'a' ? safeUrl(child.attrs.href) : href);
        if (block) end();
      }
    }
  };
  walk(root, null);
  end();
  return out;
}

/** Whole paragraphs up to the most Sulo keeps. */
function capped(text: TextRun[][]): TextRun[][] {
  let room = MAX_TEXT;
  return text.filter((p) => (room -= p.reduce((n, r) => n + r.text.length, 0)) >= 0);
}

function opensOf(all: readonly HtmlElement[]): TaskPage['opens'] {
  const links = all.filter((el) => el.tag === 'a').flatMap((el) => {
    try {
      const url = new URL(el.attrs.href ?? '', SIKOLA_ORIGIN);
      return url.pathname === '/mod/assign/view.php' && url.searchParams.get('action') === 'editsubmission' ? [url] : [];
    } catch {
      return [];
    }
  });
  const fields = all.filter((el) => el.tag === 'input');
  if (links.some((u) => u.searchParams.has('begin')) || fields.some((el) => el.attrs.name === 'begin')) return 'timed';
  return links.length > 0 || fields.some((el) => el.attrs.name === 'action' && el.attrs.value === 'editsubmission') ? 'form' : null;
}

export function parseTaskPage(html: string): TaskPage {
  const all = elements(buildTree(html));
  const intro = all.find((el) => el.attrs.id === 'intro');
  const inside = intro ? elements(intro) : [];
  const files = inside.filter((el) => el.tag === 'a').flatMap((el) => fileOf(el) ?? []);
  return {
    text: intro ? capped(paragraphsOf(intro)) : [],
    files: files.filter((f, i) => files.findIndex((g) => g.url === f.url) === i).slice(0, MAX_FILES),
    pictures: inside.some((el) => el.tag === 'img' && /\/pluginfile\.php\/|^data:/.test(el.attrs.src ?? '')),
    opens: opensOf(all),
  };
}
