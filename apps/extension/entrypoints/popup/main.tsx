import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App.tsx';
import '@/assets/popup.css';
import { installInputModality } from '@/lib/ui/input-modality';
import { applyTheme, rememberedTheme } from '@/lib/ui/theme';

const startedAt = performance.now();
const root = document.getElementById('root');
if (!root) throw new Error('Popup root element not found');

// Focus rings for keyboard users only (see assets/tailwind.css).
installInputModality(document, document.documentElement);

// The colors chosen last time, before anything is painted.
const theme = rememberedTheme();
applyTheme(document.documentElement, theme);

ReactDOM.createRoot(root).render(
  <React.StrictMode>
    <App startedAt={startedAt} theme={theme} />
  </React.StrictMode>,
);
