import React from 'react';
import ReactDOM from 'react-dom/client';
import { browser } from 'wxt/browser';
import { createBrowserStore } from '@/src/platform/store';
import { messagesFor, resolveLocale, type Locale } from '@sulo/core/i18n';
import { readPrefs } from '@sulo/core/prefs';
import { youWords } from '@sulo/core/i18n/ext2-you';
import { siteNames } from '@sulo/core/i18n/ext2-names';
import { PRIVACY_INTRO, PRIVACY_SECTIONS as SECTIONS, PRIVACY_TITLE, PRIVACY_UPDATED, type Block } from '@sulo/core/privacy/content';
import { PUBLIC_PRIVACY_URL } from '@sulo/core/privacy/render';
import '@/assets/tailwind.css';
import { ShieldIcon } from '@sulo/ui/dashboard-icons';
import { ExternalIcon, EyeOffIcon, LockIcon } from '@/components/kit/icons';
import { Logo } from '@/components/kit/Logo';
import { DocLayout } from '@sulo/ui/ui/doc-layout';
import { installInputModality } from '@/lib/ui/input-modality';
import { applyLook } from '@/lib/ui/theme';
import './privacy.css';

// In-extension privacy policy, rendered from the same source as PRIVACY.md,
// in the user's language (stored choice, else the browser's).

// Focus rings for keyboard users only (see assets/tailwind.css).
installInputModality(document, document.documentElement);

const PRIVACY_SECTIONS = siteNames(SECTIONS);

function BlockView({ block, lang }: { block: Block; lang: Locale }) {
  if (block.kind === 'p') return <p>{block.text[lang]}</p>;
  const items = block.items.map((item) => <li key={item.id}>{item[lang]}</li>);
  return block.kind === 'ol' ? <ol className="list-decimal space-y-1 pl-6">{items}</ol> : <ul className="list-disc space-y-1 pl-6">{items}</ul>;
}

/** The text at 68ch and a table of contents beside it. */
function Privacy({ lang }: { lang: Locale }) {
  const toc = PRIVACY_SECTIONS.map((s, i) => ({ id: `bagian-${i + 1}`, label: s.heading[lang] }));
  const { points } = youWords(lang).privacy;
  return (
    <main className="privacy">
      <Logo height={34} />
      <h1 className="privacy-title">{PRIVACY_TITLE[lang]}</h1>
      <p className="privacy-date">
        <span>{messagesFor(lang).privacyPage.updated(PRIVACY_UPDATED[lang])}</span>
        <a href={PUBLIC_PRIVACY_URL[lang]} target="_blank" rel="noopener noreferrer">
          {messagesFor(lang).privacyPage.publicVersion}
          <ExternalIcon width={16} height={16} aria-hidden="true" />
        </a>
      </p>
      {/* The policy in three lines, the same as in "Kamu"; the full text follows. */}
      <ul className="privacy-points">
        {[LockIcon, ShieldIcon, EyeOffIcon].map((Icon, i) => (
          <li key={i}>
            <Icon width={20} height={20} aria-hidden="true" />
            <span>{points[i]}</span>
          </li>
        ))}
      </ul>
      <DocLayout toc={toc} tocLabel={messagesFor(lang).privacyPage.onThisPage}>
        <div className="space-y-3">
          {PRIVACY_INTRO.map((b, i) => (
            <BlockView key={i} block={b} lang={lang} />
          ))}
        </div>
        {PRIVACY_SECTIONS.map((s, i) => (
          <section key={s.heading.id} id={`bagian-${i + 1}`} className="space-y-2.5 pt-5">
            <h2 className="outline-none">{s.heading[lang]}</h2>
            {s.blocks.map((b, j) => (
              <BlockView key={j} block={b} lang={lang} />
            ))}
          </section>
        ))}
      </DocLayout>
    </main>
  );
}

const root = document.getElementById('root');
if (!root) throw new Error('Privacy root element not found');
void readPrefs(createBrowserStore(browser.storage.local)).then((prefs) => {
  applyLook(document.documentElement, prefs);
  const lang = resolveLocale(prefs.locale, browser.i18n.getUILanguage());
  document.documentElement.lang = lang;
  document.title = PRIVACY_TITLE[lang];
  ReactDOM.createRoot(root).render(
    <React.StrictMode>
      <Privacy lang={lang} />
    </React.StrictMode>,
  );
});
