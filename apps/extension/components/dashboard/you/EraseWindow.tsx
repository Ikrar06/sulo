// "Hapus semua data Sulo?": in plain words what goes, and that SIKOLA is not touched.

import { useState } from 'react';
import { QuestionButtons, Window } from '@/components/kit/Window';
import type { Ext2YouWords } from '@sulo/core/i18n/ext2-you';

export function EraseWindow({ w, onClose, onErase }: { w: Ext2YouWords; onClose: () => void; onErase: () => void }) {
  const t = w.erase;
  const [busy, setBusy] = useState(false);
  return (
    <Window title={t.title} text={t.text} onClose={onClose}>
      <ul className="you-erased">
        {t.items.map((item) => (
          <li key={item}>{item}</li>
        ))}
      </ul>
      <p className="you-window-text mt-3">{t.after}</p>
      <QuestionButtons
        cancel={w.cancel}
        confirm={w.privacy.erase}
        busy={busy}
        onCancel={onClose}
        onConfirm={() => {
          setBusy(true);
          onErase();
        }}
      />
    </Window>
  );
}
