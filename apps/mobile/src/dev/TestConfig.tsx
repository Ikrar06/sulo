// Debug build only: load a test config from Sulo's data repository, or write a made-up release for the
// update screens (dev/test-config.ts).
import { useEffect, useState } from 'react';
import type { Platform } from '@sulo/core/platform';
import { Card } from '@sulo/ui/mobile/cards';
import { PillButton } from '@sulo/ui/mobile/controls';
import { Input } from '@sulo/ui/ui/input';
import { refreshPublicData } from '../public-data';
import { applyWatchPlan } from '../watch-native';
import { applyFakeFeatures, applyFakeRelease, applyTestConfig, clearTestConfig, FAKE_FEATURES_URL, FAKE_RELEASE_URL, readTestConfig, TEST_CONFIG_PREFIX } from './test-config';

const REASONS = {
  prefix: `URL ditolak: harus diawali ${TEST_CONFIG_PREFIX}`,
  fetch: 'Gagal mengambil berkas; config resmi tetap dipakai.',
  json: 'Berkas bukan JSON; config resmi tetap dipakai.',
  schema: 'Isi tidak lolos validasi config (Zod); config resmi tetap dipakai.',
} as const;

export function TestConfig({ platform }: { platform: Platform }) {
  const [url, setUrl] = useState(`${TEST_CONFIG_PREFIX}mobile-keepalive/config.json`);
  const [active, setActive] = useState<string | null>(null);
  const [line, setLine] = useState('');
  const [askTrace, setAskTrace] = useState('');
  // What Ringkasan last decided about the ask for feedback, and why (FeedbackAskSheet writes it in debug builds).
  useEffect(() => {
    void platform.store
      .get<{ step: string; trace: string; at: number }>('mobile:dev:askTrace')
      .then((t) => setAskTrace(t ? `${t.step} (${t.trace}), ${Math.max(0, platform.clock.now() - t.at)} detik lalu` : 'belum pernah diputuskan'))
      .catch(() => setAskTrace('tidak terbaca'));
  }, [platform]);
  useEffect(() => void readTestConfig(platform).then((t) => setActive(t?.url ?? null)), [platform]);

  const apply = async () => {
    const r = await applyTestConfig(platform, url.trim());
    if (!r.ok) return setLine(REASONS[r.reason]);
    setActive(url.trim());
    await applyWatchPlan(platform);
    setLine('Config uji dipakai; paket rencana pemantauan ditulis ulang.');
  };
  const fake = async (kind: 'available' | 'required') => {
    await applyFakeRelease(platform, kind);
    setActive(FAKE_RELEASE_URL(kind));
    setLine('Rilis palsu 9.1.0 ditulis. Tutup Sulo lalu buka lagi untuk melihat layarnya.');
  };
  const features = async () => {
    await applyFakeFeatures(platform);
    setActive(FAKE_FEATURES_URL);
    setLine('Pindai presensi dan ajakan masukan dinyalakan di HP ini. Buka Ringkasan (ajakan masukan muncul di sana) atau Presensi. Kalau tombolnya hilang (config resmi terbaca lagi), tekan sekali lagi.');
  };
  const reset = async () => {
    await clearTestConfig(platform);
    setActive(null);
    await refreshPublicData(platform, true);
    await applyWatchPlan(platform);
    setLine('Kembali ke config resmi.');
  };

  return (
    <Card className="space-y-3">
      <h2 className="text-m15 font-semibold">Config uji</h2>
      {active && <p className="rounded-full bg-m-inset px-3 py-1 text-m12 font-semibold">Config uji aktif: {active}</p>}
      <Input aria-label="URL config uji" value={url} onChange={(e) => setUrl(e.target.value)} />
      <div className="flex flex-wrap gap-2">
        <PillButton small kind="primary" onPress={() => void apply()}>
          Muat config uji
        </PillButton>
        <PillButton small onPress={() => void fake('available')}>
          Rilis palsu: tersedia
        </PillButton>
        <PillButton small onPress={() => void fake('required')}>
          Rilis palsu: wajib
        </PillButton>
        <PillButton small onPress={() => void features()}>
          Fitur 1.2.0: nyalakan
        </PillButton>
        {active && (
          <PillButton small onPress={() => void reset()}>
            Kembali ke config resmi
          </PillButton>
        )}
      </div>
      <p className="text-m12 text-muted-foreground">Ajakan masukan, keputusan terakhir di Ringkasan: {askTrace}</p>
      {line && (
        <p role="status" className="text-m13">
          {line}
        </p>
      )}
    </Card>
  );
}
