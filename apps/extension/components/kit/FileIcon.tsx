// A leaning sheet of paper for a file, one color for each kind (Figma "Ikon/Berkas"). Beside its name, so
// hidden from screen readers; an image, so the gradients of two of them cannot clash.

import document from '@/assets/files/document.svg?url';
import other from '@/assets/files/other.svg?url';
import pdf from '@/assets/files/pdf.svg?url';
import picture from '@/assets/files/picture.svg?url';
import slides from '@/assets/files/slides.svg?url';
import spreadsheet from '@/assets/files/spreadsheet.svg?url';
import { fileKindOf, type FileKind } from '@sulo/core/view/file-kind';

const FILES: Record<FileKind, string> = { document, other, pdf, picture, slides, spreadsheet };

export function FileIcon({ name, size = 44, className = '' }: { name: string; size?: number; className?: string }) {
  return <img src={FILES[fileKindOf(name)]} width={size} height={size} alt="" aria-hidden="true" draggable={false} className={`file-icon shrink-0 ${className}`} />;
}

/** Several on one line: up to three in a fan, the first in front. */
export function FileStack({ names }: { names: readonly string[] }) {
  if (names.length === 1) return <FileIcon name={names[0]!} />;
  const shown = names.slice(0, 3);
  return (
    <span className="relative h-11 shrink-0" style={{ width: shown.length === 2 ? 54 : 60 }}>
      {shown.map((name, i) => (
        <span key={i} className="absolute top-0 left-0" style={{ zIndex: shown.length - i, transform: `translate(${9 * i}px, ${-2 * i}px) rotate(${8 * i}deg)` }}>
          <FileIcon name={name} />
        </span>
      ))}
    </span>
  );
}
