// The NEOSIA consent dialog (M7 part D2), shown before Chrome's own
// permission prompt. Its text is NEOSIA_CONSENT, the same text the privacy
// page shows; only the way to disconnect is the one of 2.0.0. Focus starts on "Batal" (Radix AlertDialog).

import { useI18n } from '@sulo/ui/i18n';
import { AlertDialogCancel, AlertDialogDescription } from '@sulo/ui/ui/alert-dialog';
import { Window, WindowButtons } from '@/components/kit/Window';
import { youWords } from '@sulo/core/i18n/ext2-you';
import { neosiaWords } from '@sulo/core/i18n/neosia';
import { NEOSIA_CONSENT as C } from '@sulo/core/neosia/consent';

export function NeosiaConsent({ open, busy, onCancel, onConnect }: { open: boolean; busy: boolean; onCancel: () => void; onConnect: () => void }) {
  const { locale } = useI18n();
  const s = neosiaWords(locale).settings;
  const l = locale;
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
            <p className="mt-1">{youWords(l).window.disconnectAnyTime('NEOSIA')}</p>
          </section>
          <p className="text-[14px] leading-5">{C.unofficial[l]}</p>
          <p className="text-[14px] leading-5">{s.chromeNext}</p>
          {/* The last sentence before the buttons. */}
          <div className="text-[14px] leading-5">
            <p>{s.afterConnect}</p>
            <ol className="mt-1 list-decimal space-y-1 pl-5">
              {s.afterConnectSteps.map((step) => (
                <li key={step}>{step}</li>
              ))}
            </ol>
          </div>
        </div>
      </AlertDialogDescription>
      <WindowButtons>
        <AlertDialogCancel asChild>
          <button type="button" className="kit-button" data-size="medium" disabled={busy}>
            {s.cancel}
          </button>
        </AlertDialogCancel>
        {/* Not an AlertDialogAction: the window stays open while Chrome asks. */}
        <button type="button" className="kit-button" data-kind="main" data-size="medium" onClick={onConnect} disabled={busy}>
          {s.connect}
        </button>
      </WindowButtons>
    </Window>
  );
}
