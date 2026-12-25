// Golden vectors for the Kotlin core (native/core), module 4: Moodle's answers
// and the HTML reader. Every field of every answer is taken out or replaced by
// a value of another kind, so what is required, what may be null and what is
// refused all come from TypeScript. All data is invented (fixtures/synthetic).
// Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/parsers.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { tokenizeHtml } from '@sulo/core/html/tokens';
import { buildTree, childElements, elements, firstLine, hasClass, ownText, textOf, type HtmlElement } from '@sulo/core/html/tree';
import type { AllowedFunction } from '@sulo/core/moodle/calls';
import { parseCall } from '@sulo/core/moodle/schemas';

const FILE = new URL('../../../native/core/vektor/parsers.json', import.meta.url);
const each = <I, O>(inputs: readonly I[], answer: (input: I) => O) => inputs.map((input) => ({ in: input, out: answer(input) ?? null }));

type Json = null | boolean | number | string | Json[] | { [key: string]: Json };
type Path = (string | number)[];

const fixture = (name: string): Json => JSON.parse(readFileSync(new URL(`../fixtures/synthetic/${name}.json`, import.meta.url), 'utf8')) as Json;

/** The first two of every list are enough to try every field. */
const short = (v: Json): Json => (Array.isArray(v) ? v.slice(0, 2).map(short) : v !== null && typeof v === 'object' ? Object.fromEntries(Object.entries(v).map(([k, x]) => [k, short(x)])) : v);

/** The course state is JSON inside a text; it is changed on the inside. */
const ANSWERS: Record<string, { fn: AllowedFunction; data: Json; inside?: true }> = {
  session: { fn: 'core_session_time_remaining', data: fixture('session-time-remaining.normal') },
  calendar: { fn: 'core_calendar_get_action_events_by_timesort', data: short(fixture('calendar-action-events.normal')) },
  state: { fn: 'core_courseformat_get_state', data: short(JSON.parse(fixture('courseformat-state.normal') as string) as Json), inside: true },
  notifications: { fn: 'message_popup_get_popup_notifications', data: short(fixture('popup-notifications.normal')) },
  courses: { fn: 'core_course_get_enrolled_courses_by_timeline_classification', data: short(fixture('enrolled-courses.normal')) },
};

function paths(v: Json, at: Path = []): Path[] {
  const own: Path[] = at.length > 0 ? [at] : [];
  if (Array.isArray(v)) return [...own, ...v.flatMap((x, i) => paths(x, [...at, i]))];
  if (v !== null && typeof v === 'object') return [...own, ...Object.entries(v).flatMap(([k, x]) => paths(x, [...at, k]))];
  return own;
}

function changed(v: Json, path: Path, value: Json | undefined): Json {
  if (path.length === 0) return value ?? null;
  const [key, ...rest] = path;
  if (Array.isArray(v)) return v.flatMap((x, i) => (i !== key ? [x] : rest.length === 0 && value === undefined ? [] : [changed(x, rest, value)]));
  return Object.fromEntries(Object.entries(v as Record<string, Json>).flatMap(([k, x]) => (k !== key ? [[k, x]] : rest.length === 0 && value === undefined ? [] : [[k, changed(x, rest, value)]])));
}

const OTHERS: Json[] = [null, '', '12', '1234567890123', 'x', 0, 12, -1, 1.5, true, [], {}];

/** Only what Sulo uses of an answer, under Moodle's names. */
function used(name: string, data: unknown): unknown {
  const pick = (o: object, ...keys: string[]) => Object.fromEntries(keys.flatMap((k) => ((o as Record<string, unknown>)[k] === undefined ? [] : [[k, (o as Record<string, unknown>)[k]]])));
  const d = data as Record<string, object[]>;
  if (name === 'session') return pick(d, 'userid', 'timeremaining');
  if (name === 'calendar') return d.events!.map((e) => ({ ...pick(e, 'id', 'name', 'activityname', 'modulename', 'instance', 'timesort', 'overdue', 'url'), course: (e as { course: { id: number } }).course.id }));
  if (name === 'notifications') return d.notifications!.map((n) => pick(n, 'id', 'subject', 'component', 'eventtype', 'timecreated', 'read', 'contexturl', 'customdata'));
  if (name === 'courses') return d.courses!.map((c) => pick(c, 'id', 'fullname', 'shortname', 'startdate', 'enddate'));
  return {
    course: (d.course as unknown as { id: number }).id,
    section: d.section!.map((s) => ({ ...pick(s, 'id', 'number', 'cmlist', 'visible', 'current'), title: (s as { title?: string }).title ?? (s as { rawtitle?: string }).rawtitle })),
    cm: d.cm!.map((c) => pick(c, 'id', 'name', 'module', 'visible', 'uservisible', 'sectionid', 'url')),
  };
}

function read(name: string, data: Json) {
  const { fn, inside } = ANSWERS[name]!;
  const parsed = parseCall(fn, { ok: true, data: inside && typeof data !== 'string' ? JSON.stringify(data) : data });
  if (parsed.ok) return { data: used(name, parsed.data) };
  // One wrong number can break two rules of Zod at once; the path and the first rule are what counts.
  return { issues: parsed.status === 'PARSER_BROKEN' ? parsed.issues.filter((x, i, all) => all.findIndex((y) => y.split(': ')[0] === x.split(': ')[0]) === i) : [] };
}

function answers() {
  const cases = [];
  for (const [name, { data }] of Object.entries(ANSWERS)) {
    for (const path of paths(data)) {
      cases.push({ in: { name, path, absent: true }, out: read(name, changed(data, path, undefined)) });
      for (const value of OTHERS) cases.push({ in: { name, path, value }, out: read(name, changed(data, path, value)) });
    }
    for (const value of [...OTHERS, '{not json', '[]', 'null', '{"course":{"id":1},"section":[],"cm":[]}']) cases.push({ in: { name, path: [], value }, out: read(name, value) });
  }
  return cases;
}

// ---------- HTML ----------

const PAGES = [
  '', 'plain', 'a < b > c', '<', '</', '</ x>', '<1>', '<p', '<p a', '<p a="x', 'before <p a="x> after', '<b>x</b>', '<B Class=Big>x</B >', '<br/>x<br />y<br>z', '<a href=/x/>t</a>', '<a href="x"title=\'y\'>t</a>', '<a "b=c \'d >t', '<a = b>t</a>', '<a b = "c" d= e f =g h>t</a>', '<a b="1" B="2">t</a>', '<a b=>t</a>', '<a <b>t</a>', '<a\u00a0b="1">t</a>',
  '<!-->x', '<!--->x-->y', '<br/ a>b', '<p/ a>b</p>c', '<script/ a>b</script>c', '<script a/>b',
  '<!-- a > b -->x', '<!-- open', '<!doctype html><?xml x?>y', '<!open', 'a</b c="d">e</b', '</div>x', '<div><span>a</div>b</span>c',
  '<script>if (a < b) "</div>"</script>x', '<SCRIPT>a</script >x', '<script>a</scripts>b</script>c', '<script>open', '<script/>x', '<style>a{}</style><title>T &amp; <b></title><textarea><p>x</textarea>y',
  '<table><tr><td>1<td>2<tr><th>3<td>4</table>z', '<table><thead><tr><th>a<tbody><tr><td><table><tr><td>in</table>out<td>b</table>', '<ul><li>a<li>b<ul><li>c<li>d</ul><li>e</ul>', '<p>a<p>b<div><p>c</div>d', '<select><option>a<option selected>b</select>',
  '<td>a &amp;&nbsp;b &#39;c&#x27; &#x1F642; &eacute; &LT; &#0; &#1114112; &#55357; &amp;lt; &;&x; &toolongname;</td>', '<a title="&quot;x&quot; &amp; y">t</a>', '<p class="a  b\tc">x \n\t y\u00a0\u2003z \ufeff</p>', '<td> <br>first <b>bold</b><small>note</small><br>second</td>', '<td><small>only</small><br><br>x</td>',
];


const tokens = (html: string) =>
  tokenizeHtml(html).map((t) =>
    t.kind === 'open' ? ['open', t.name, t.attrs.map((a) => [a.name, a.value]), t.selfClose] : t.kind === 'close' ? ['close', t.name] : [t.kind === 'decl' ? 'comment' : t.kind, t.raw]);

/** Everything the readers use, for every element of the page. */
const tree = (html: string) => {
  const root = buildTree(html);
  const one = (e: HtmlElement) => ({ tag: e.tag, attrs: e.attrs, parent: e.parent?.tag ?? null, kids: childElements(e).map((c) => c.tag), text: textOf(e), first: firstLine(e), firstAll: firstLine(e, []), own: ownText(e), a: hasClass(e, 'a'), b: hasClass(e, 'b') });
  return [one(root), ...elements(root).map(one)];
};

const build = () => ({
  bases: Object.fromEntries(Object.entries(ANSWERS).map(([k, v]) => [k, v.data])),
  answers: answers(),
  tokens: each(PAGES, tokens),
  trees: each(PAGES, tree),
});

/** One case per line, so a changed answer is one changed line. */
const write = (v: Record<string, unknown>) =>
  `{\n${Object.entries(v).map(([k, g]) => `${JSON.stringify(k)}: ${Array.isArray(g) ? `[\n${g.map((c) => JSON.stringify(c)).join(',\n')}\n]` : JSON.stringify(g)}`).join(',\n')}\n}\n`;

describe('golden vectors for the Kotlin core: answers and pages', () => {
  it('TypeScript still answers what the file says', () => {
    const text = write(build());
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(JSON.parse(readFileSync(FILE, 'utf8'))).toEqual(JSON.parse(text));
  });
});
