// Hari ini while the very first check runs: the page's own shape, with nothing invented in it.

import type { CSSProperties } from 'react';
import { Section } from '@/components/kit/Section';
import { HeaderHero } from '../header-tools';
import { useToday } from './words';

const Bone = ({ w, h, style }: { w: number | string; h: number; style?: CSSProperties }) => <span className="today-bone" style={{ width: w, height: h, maxWidth: '100%', ...style }} />;

export function TodayLoading() {
  const { w } = useToday();
  return (
    <div aria-busy="true">
      <HeaderHero>
        <div className="today-lead" aria-hidden="true">
          <div className="today-now">
            <Bone w={185} h={32} style={{ borderRadius: 16 }} />
            <Bone w={423} h={45} style={{ borderRadius: 22, marginTop: 23 }} />
            <Bone w={87} h={13} style={{ marginTop: 22 }} />
            <Bone w={560} h={8} style={{ marginTop: 20 }} />
          </div>
          <div className="today-card shell-glass">
            <div className="flex items-center gap-3">
              <Bone w={46} h={46} style={{ borderRadius: 14 }} />
              <div className="grid flex-1 gap-2">
                <Bone w={184} h={12} />
                <Bone w={213} h={10} />
              </div>
            </div>
            <Bone w="100%" h={46} style={{ borderRadius: 23, marginTop: 14 }} />
          </div>
        </div>
      </HeaderHero>
      <div className="today-columns">
        <Section title={w.tasks.title}>
          <div className="today-days" aria-hidden="true">
            {Array.from({ length: 14 }, (_, i) => (
              <span key={i} className="today-day flex-1" />
            ))}
          </div>
          <div className="mt-3.5" aria-hidden="true">
            {[144, 133, 148, 97, 159, 190, 163].map((width) => (
              <div key={width} className="today-row">
                <Bone w={24} h={24} style={{ borderRadius: 12 }} />
                <div className="today-row-main">
                  <div className="grid flex-1 gap-2">
                    <Bone w={width} h={12} />
                    <Bone w={110} h={10} />
                  </div>
                  <Bone w={90} h={11} />
                </div>
              </div>
            ))}
          </div>
        </Section>
        <Section title={w.study.title}>
          <div className="today-tiles" aria-hidden="true">
            {[0, 1, 2, 3].map((i) => (
              <div key={i} className="today-tile gap-3">
                <Bone w={60} h={12} />
                <Bone w={70} h={22} />
                <Bone w={128} h={10} />
              </div>
            ))}
          </div>
        </Section>
      </div>
    </div>
  );
}
