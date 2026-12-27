// The Sipakamase consent dialog (1.1.0), before Chrome's own permission
// prompt. Its text is SIPAKAMASE_CONSENT, the same object the privacy page
// shows; only the way to disconnect is the one of 2.0.0. Focus starts on "Nanti saja" (Radix AlertDialog).

import { useI18n } from '@sulo/ui/i18n';
import { AlertDialogCancel, AlertDialogDescription } from '@sulo/ui/ui/alert-dialog';
import { Window, WindowButtons } from '@/components/kit/Window';
import { youWords } from '@sulo/core/i18n/ext2-you';
import { sipakamaseWords } from '@sulo/core/i18n/sipakamase';
import { siteNames } from '@sulo/core/i18n/ext2-names';
import { SIPAKAMASE_CONSENT } from '@sulo/core/privacy/content';

const C = siteNames(SIPAKAMASE_CONSENT);

export function SipakamaseConsent({ open, busy, onCancel, onConnect }: { open: boolean; busy: boolean; onCancel: () => void; onConnect: () => void }) {
  const { locale: l } = useI18n();
  const w = siteNames(sipakamaseWords(l));
  if (!open) return null;
  return (
    <Window title={C.title[l]} onClose={() => !busy && onCancel()} className="sm:max-w-[560px]">
      <AlertDialogDescription asChild>
        <div className="mt-2 space-y-4 text-[15px] leading-[22px] text-muted-foreground">
          <p className="text-foreground">{C.how[l]}</p>
          <section>
            <h3 className="text-[15.5px] font-semibold text-foreground">{C.keptTitle[l]}</h3>
            <ul className="mt-1 list-disc space-y-1 pl-5">
              {C.kept.map((t) => (
                <li key={t.id}>{t[l]}</li>
              ))}
              <li>{w.browserClosed}</li>
            </ul>
          </section>
          <section>
            <h3 className="text-[15.5px] font-semibold text-foreground">{C.droppedTitle[l]}</h3>
            <ul className="mt-1 list-disc space-y-1 pl-5">
              {C.dropped.map((t) => (
                <li key={t.id}>{t[l]}</li>
              ))}
            </ul>
          </section>
          <section>
            <h3 className="text-[15.5px] font-semibold text-foreground">{C.offTitle[l]}</h3>
            <p className="mt-1">{youWords(l).window.disconnectAnyTime('SIPAKAMASE')}</p>
          </section>
          <p className="text-[14px] leading-5">{C.unofficial[l]}</p>
          <p className="text-[14px] leading-5">{w.chromeNext}</p>
          <p className="text-[14px] leading-5">{w.afterConnect}</p>
        </div>
      </AlertDialogDescription>
      <WindowButtons>
        <AlertDialogCancel asChild>
          <button type="button" className="kit-button" data-size="medium" disabled={busy}>
            {w.later}
          </button>
        </AlertDialogCancel>
        {/* Not an AlertDialogAction: the window stays open while Chrome asks. */}
        <button type="button" className="kit-button" data-kind="main" data-size="medium" onClick={onConnect} disabled={busy}>
          {w.connect}
        </button>
      </WindowButtons>
    </Window>
  );
}
