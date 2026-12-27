// Synthetic course contents for the screenshots of "Kuliah" (made-up names, the demo account's courses).

export function demoMaterials(now = Math.floor(Date.now() / 1000)) {
  const day = 86_400;
  const snapshot = (courseId, rows) => ({
    userId: 1,
    courseId,
    fetchedAt: now - 3600,
    parserVersion: 1,
    items: Object.fromEntries(
      rows.map(([module, name, daysAgo], i) => {
        const cmId = courseId * 100 + i;
        return [String(cmId), { cmId, module, name, sectionId: 1, visible: true, uservisible: true, url: null, firstSeenAt: now - daysAgo * day, missCount: 0 }];
      }),
    ),
  });
  return {
    'u:1:snapshots': {
      401: snapshot(401, [
        ['attendance', 'Presensi', 60],
        ['resource', 'Kontrak kuliah.pdf', 60],
        ['resource', 'Tabel kekasaran pipa.xlsx', 60],
        ['url', 'Video kehilangan energi', 60],
        ['quiz', 'Kuis pekan 9', 30],
        ['resource', 'Slide bilangan Reynolds.pptx', 3],
        ['resource', 'Modul 6 aliran pipa.pdf', 2],
      ]),
      402: snapshot(402, [['folder', 'Peta dasar', 60]]),
    },
  };
}
