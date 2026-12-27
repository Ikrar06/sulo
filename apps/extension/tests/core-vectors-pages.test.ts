// Golden vectors for the Kotlin core (native/core), module 5: attendance pages and grade pages. Every page is also
// read with pieces of it taken out or changed, so both cores give up at the same point. All names and numbers are
// invented. Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/pages.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { pageUserId } from '@sulo/core/presensi/page-user';
import { dateKeyOf, parseDetail, parsePercent, parsePoints, parseRecap, parseTimeRange, splitDateTime, startMinuteOf, statusOf } from '@sulo/core/presensi/parse';
import { zonedToUnix } from '@sulo/core/reminders/zoned';
import { parseCourseReport } from '@sulo/core/tasks/course-grades';
import { gradeFromCell, parseAssignGrade } from '@sulo/core/tasks/grade';

const FILE = new URL('../../../native/core/vektor/pages.json', import.meta.url);
const each = <I, O>(inputs: readonly I[], answer: (input: I) => O) => inputs.map((input) => ({ in: input, out: answer(input) ?? null }));

function randomFrom(seed: number) {
  let s = seed;
  const next = () => {
    s = (s + 0x6d2b79f5) | 0;
    let t = Math.imul(s ^ (s >>> 15), 1 | s);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  return { next, pick: <T,>(list: readonly T[]): T => list[Math.floor(next() * list.length)]! };
}

const NAV = '<nav><div class="popover-region" data-userid="5"></div><div data-userid="5"></div><a href="https://sikola-v2.unhas.ac.id/user/profile.php?id=5">Profil</a></nav><script>M.cfg = {"wwwroot":"https:\\/\\/x","userId":5,"theme":"a"};</script>\n';

const recapRow = (n: number, taken: string, points: string, percent: string) =>
  `<tr class="">\n<td class="colcourse cell c0"><a href="https://sikola-v2.unhas.ac.id/course/view.php?id=${400 + n}">Mata Kuliah ${n}</a></td>\n<td class="colatt cell c1"><a href="https://sikola-v2.unhas.ac.id/mod/attendance/view.php?${n % 2 ? `id=${900 + n}&amp;studentid=1&amp;view=5` : `mode=1&amp;id=${900 + n}`}">Presensi</a></td>\n<td class="colsessionscompleted cell c2">${taken}</td>\n<td class="colpointssessionscompleted cell c3">${points}</td>\n<td class="colpercentagesessionscompleted cell c4 lastcol">${percent}</td>\n</tr>\n`;
const RECAP = `${NAV}<section id="region-main"><table class="generaltable"><thead><tr><th class="header c0 colcourse">Course</th><th class="header c2 colsessionscompleted">Taken</th></tr></thead><tbody>${recapRow(1, '14', '27 / 28', '96.4%')}${recapRow(2, ' 0 ', '0 / 0', '-')}${recapRow(3, '3', '5,5 / 6', '91,7 %')}<tr><td class="colcourse">Average</td><td class="averageattendance cell">92%</td></tr></tbody></table></section>`;

const sessionRow = (date: string, about: string, status: string, points: string, remarks: string) =>
  `<tr class=""><td class="datecol cell c0">${date}</td><td class="desccol cell c1">${about}</td><td class="statuscol cell c2">${status}</td><td class="pointscol cell c3">${points}</td><td class="remarkscol cell c4 lastcol">${remarks}</td></tr>\n`;
const SESSIONS = `${NAV}<section id="region-main"><table class="attlist"><tr><td>Taken 3</td></tr></table><table class="generaltable attwidth"><thead><tr><th class="header c0 datecol">Date</th><th class="header c1 desccol">Description</th><th class="header c2 statuscol">Status</th><th class="header c3 pointscol">Points</th><th class="header c4 remarkscol">Remarks</th></tr></thead><tbody>${sessionRow('Wed 3.09.25<br>7:30AM - 10AM', '<div class="no-overflow">Kuliah &amp; tugas</div>', 'Present', '2 / 2', '')}${sessionRow('Thu 20 Aug 2026 7:50AM - 10:20AM', 'Regular class session', 'Terlambat', '1 / 2', 'Datang&nbsp;pukul 8 &#x2603; &#65;')}${sessionRow('<nobr>Rab, 8 Okt 2025</nobr><br />07.30 - 10.00', '', '?', '? / 2', 'Baris satu<br>baris   dua')}</tbody></table></section>`;
const EMPTY_SESSIONS = `<table><thead><tr><th class="datecol">Date</th><th class="statuscol">Status</th></tr></thead><tbody class="empty"><tr class=""><td colspan="5"></td></tr></tbody></table>`;

const reportRow = (link: string, name: string, grade: string) =>
  `<tr><th class="level2 item column-itemname" scope="row"><div><img alt="x"><a class="gradeitemheader" href="${link}">${name}</a></div></th><td class="level2 column-weight">20,00 %</td><td class="level2 itemcenter column-grade">${grade}</td><td class="level2 column-feedback">Bagus. Dosen X</td></tr>\n`;
const REPORT = `${NAV}<div id="region-main"><table class="generaltable user-grade"><thead><tr><th class="header column-itemname">Grade item</th><th class="header column-grade">Grade</th></tr></thead><tbody><tr><th class="level1 column-itemname" colspan="7"><div>FISIKA</div></th></tr>${reportRow('https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=301', 'Sub <b>CPMK</b> 1', '<span class="sr-only">Nilai: </span>90,00 (A)')}${reportRow('/mod/assign/view.php?id=302&amp;action=x', 'Tugas 2', '-')}${reportRow('https://sikola-v2.unhas.ac.id/mod/quiz/view.php?id=305', 'Kuis', '8,00')}${reportRow('/mod/assign/view.php?id=303', 'Tugas &lt;3&gt;', '85.00 / 100.00 (B+)')}</tbody></table></div>`;

const feedbackRow = (label: string, cell: string, tdClass = 'cell c1 lastcol') => `<tr class=""><th class="cell c0" scope="row">${label}</th><td class="${tdClass}" style="">${cell}</td></tr>`;
const assignPage = (graded: boolean, rows: [string, string][]) =>
  `${NAV}<div id="region-main"><div class="submissionstatustable"><table class="generaltable"><tbody>${feedbackRow('Submission status', 'Submitted', 'submissionstatussubmitted cell')}${feedbackRow('Grading status', 'x', `submission${graded ? '' : 'not'}graded cell c1 lastcol`)}</tbody></table></div>${rows.length ? `<div class="feedback"><div class="box py-3 feedbacktable"><table class="generaltable"><tbody>${rows.map(([a, b]) => feedbackRow(a, b)).join('')}</tbody></table></div></div>` : ''}</div>`;

const PAGES: Record<string, string> = {
  recap: RECAP, sessions: SESSIONS, emptySessions: EMPTY_SESSIONS, report: REPORT,
  graded: assignPage(true, [['Grade', '85.00 / 100.00'], ['Graded on', 'Thursday'], ['Feedback comments', '<p>Bagus</p>']]),
  gradedLetter: assignPage(false, [['Nilai:', '90,00 (A)'], ['Dinilai oleh', 'Dosen X']]),
  commentOnly: assignPage(false, [['Feedback comments', 'Revisi']]),
  otherLanguage: assignPage(true, [['Note', '85.00']]),
  picture: assignPage(true, [['Grade', '<img src="x.png"> 85']]),
  hidden: assignPage(true, [['Grade', '-']]),
  noFeedback: assignPage(true, []),
  notGraded: assignPage(false, []),
  other: '<html><body><div id="region-main">Halaman lain</div></body></html>',
  blank: '',
  otherAccount: '<div data-userid="5"></div><div data-userid="6"></div>',
  onlyInMain: '<div id="region-main"><div data-userid="5"></div></div>',
  config: '<script>var a = 1; M.cfg = {"wwwroot":"x", "userId" : 77 };</script><div id="region-main"></div>',
  configNested: '<script>M.cfg = {"a":{"b":1},"userId":77};</script>',
  profile: '<a href="/user/profile.php?id=8">Saya</a><a href="/user/profile.php?id=8&amp;x=1">Saya</a>',
  zero: '<div data-userid="0"></div><a href="/user/profile.php?id=9"></a>',
};

const TZ = 'Asia/Makassar';
const read = (html: string) => {
  const recap = parseRecap(html);
  const sessions = parseDetail(html, TZ);
  const report = parseCourseReport(html);
  return {
    user: pageUserId(html), grade: parseAssignGrade(html), recap: recap.kind === 'ok' ? recap.value : null, sessions: sessions.kind === 'ok' ? sessions.value : null,
    report: report.kind === 'ok' ? Object.fromEntries(report.grades) : null,
  };
};

/** One piece of a page taken out or put in the place of another: a tag, a text, an attribute or a word. No tag goes inside another tag, which no server writes. */
function edits() {
  const r = randomFrom(3);
  const PUTS = ['', '', '', ' ', 'x', '"', '</table>', '</tr>', '<tr>', '</td>', '0', ' / ', '&nbsp;', '<br/>'];
  return ['recap', 'sessions', 'report', 'graded', 'gradedLetter', 'commentOnly'].flatMap((page) => {
    const pieces = [...PAGES[page]!.matchAll(/<[^>]*>|[^<]+|\b[\w-]+="[^"]*"/g), ...PAGES[page]!.matchAll(/\b\w+\b/g)].map((m) => ({ at: m.index, length: m[0].length }));
    const isInsideTag = (at: number) => PAGES[page]!.lastIndexOf('<', at - 1) > PAGES[page]!.lastIndexOf('>', at - 1);
    return Array.from({ length: 260 }, () => {
      const piece = r.pick(pieces);
      return { page, ...piece, put: r.pick(isInsideTag(piece.at) ? PUTS.filter((p) => !p.includes('<')) : PUTS) };
    });
  });
}

const CELLS = ['', '-', '–', '—', ' - ', '85', '85.', '85,5', '85.00 / 100.00', '85/100', '85 /100 (A)', '85  (A)', '85(A-)', '85 (AB+)', '85 (ABC)', '85 (a)', '1.000,00', '1,000.00 / 5', '5 / 1.000,00', 'Sangat baik', 'A', '<b>90</b>.00', '90<span class="accesshide">Overridden</span>', '90 <div class="x visually-hidden y">a<div>b</div>c</div>', 'x'.repeat(60), 'x'.repeat(61), '&lt;b&gt;', '&amp;nbsp;', '&#39;a&apos;&#039;', '9<span class="not-sr-only">a</span>', '9<span class="sr-onlyx">a</span>', '٣', '00012.50', '85 / 100 / 3', '85 (A) x'];
const POINTS = ['12 / 14', '12/14', ' 1,5 / 2.5 ', '? / 2', '12', '12 / ', '-1 / 2', '1.2.3 / 4', '0 / 0', '12\u00a0/\u00a014', '12\n/ 14'];
const PERCENTS = ['96.4%', ' 91,7 % ', '100', '%', '-', '100.0%', '5%%', '-5%', '12\u00a0%'];
const STATUS = ['Present', ' hadir ', 'HADIR', 'Late', 'terlambat', 'Telat', 'Excused', 'Izin', 'ijin', 'Sakit', 'Dispensasi', 'Absent', 'Absen', 'Alpa', 'ALPHA', 'Tidak hadir', 'tidak  hadir', 'Mangkir', '', '?', 'Hadirlah', 'Anwesend', 'P', '\u00a0Hadir\u00a0'];
const DATES = ['Wed 3.09.25', '08.10.2025', '8 Oct 2025', 'Rab, 8 Okt 2025', '8 Oktober 25', '8 Okt. 2025', '1/2/2026', '01-02-26', '32.13.2025', '0.0.25', '29.02.2025', '31 Apr 2026', '8 Foo 2025', '8 mei 2026', '8 MEI 2026', '2026-10-08', '', 'Rabu', '8Okt2025', '12 Agustus 2026 x', '1.2.20261', '123.4.2025', '8  Sept  2025'];
const CLOCKS = ['7:30AM - 10AM', '07.30 - 10.00', '12AM', '12PM', '12:30 am', '13:00', '24:00', '7:60', '7', '', 'pukul 8', '1PM', '0:05', '11:59pm', '123', '7 : 30'];
const RANGES = ['10:20AM - 12PM', '7:50 AM – 10:20 AM', '07.30 - 10.00', '13:00-15:00', '10:20 - 12PM', '7 - 9PM', '11 - 1PM', '10 to 12', '10 s.d. 12', '10 sd 12', '10 sampai 12', '10 SAMPAI 12', '10 — 12', '10 - 10', '12 - 10', '10', '10 - 11 - 12', '0AM - 5AM', '13PM - 14PM', '12AM - 1AM', '7:5 - 9', '7:30 a.m. - 9 p.m.', '10:75 - 12', '23:00 - 24:00', '', ' 7 - 9 ', '11:30 - 12:30PM', '12 - 1PM', '1 - 12PM', '7:30AM - 13', '9:00 - 10:00AM'];
const WHENS = ['Wed 8.10.25\n7:30AM - 10AM', 'Thu 20 Aug 2026 7:50AM - 10:20AM', 'Rab, 8 Okt 2025', '', 'Thu 20 Aug 2026 7.50 – 10.20', '\n7:30', 'a\nb\nc', 'Thu 20 Aug 2026 7:50AM', 'Kam 20 Agu 2026 7 - 9', 'x 7:50 am - 10:20 am ', '20 Aug 2026 13:00-15:00', 'Thu 20 Aug 2026\u00a07:50AM - 10AM', '1 2 3 - 4'];

const build = () => ({
  pages: PAGES,
  whole: each(Object.keys(PAGES), (name) => read(PAGES[name]!)),
  edited: each(edits(), (e) => read(PAGES[e.page]!.slice(0, e.at) + e.put + PAGES[e.page]!.slice(e.at + e.length))),
  cells: each(CELLS, gradeFromCell),
  points: each(POINTS, parsePoints),
  percents: each(PERCENTS, parsePercent),
  status: each(STATUS, statusOf),
  // The moment, because a day past the end of its month is written in another way.
  dates: each(DATES, (text) => { const day = dateKeyOf(text); return day === null ? null : zonedToUnix(day, 0, TZ); }),
  clocks: each(CLOCKS, startMinuteOf),
  ranges: each(RANGES, parseTimeRange),
  whens: each(WHENS, splitDateTime),
});

const write = (v: Record<string, unknown>) =>
  `{\n${Object.entries(v).map(([k, g]) => `${JSON.stringify(k)}: ${Array.isArray(g) ? `[\n${g.map((c) => JSON.stringify(c)).join(',\n')}\n]` : JSON.stringify(g)}`).join(',\n')}\n}\n`;

describe('vectors of the Kotlin core: attendance and grade pages', () => {
  it('hold the answers of TypeScript', () => {
    const text = write(build());
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(readFileSync(FILE, 'utf8').replace(/\r\n/g, '\n')).toBe(text);
  });
});
