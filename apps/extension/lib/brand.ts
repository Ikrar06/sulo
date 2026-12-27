// Brand constants used outside CSS (e.g. chrome.notifications in M3).
// Paths are relative to the extension root (files under public/).

/** Badge background colors (chrome.action needs literal values). */
export const BADGE_COLORS = {
  urgent: '#B91C1C',
  neutral: '#5F5F6B',
  expired: '#B91C1C',
} as const;
