// Sulo's own line icons, 2.0.0 (Figma page "Ikon"): 24 px, 2 px strokes, drawn in the text color.
// The solid ones are the same drawing filled, only for the selected entry of the sidebar.
// Kept apart from packages/ui/src/icons.tsx, which the phone app of 1.2.0 still draws from.

import type { ReactNode, SVGProps } from 'react';

export type IconProps = SVGProps<SVGSVGElement>;

function Line({ children, ...props }: IconProps & { children: ReactNode }) {
  return (
    <svg viewBox="0 0 24 24" width="20" height="20" fill="none" aria-hidden="true" focusable="false" {...props}>
      {children}
    </svg>
  );
}

export const TodayIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M10.6 3.9L4.1 9.2C3.4 9.8 3 10.6 3 11.5V17.4C3 19.4 4.6 21 6.6 21H17.4C19.4 21 21 19.4 21 17.4V11.5C21 10.6 20.6 9.8 19.9 9.2L13.4 3.9C12.6 3.2 11.4 3.2 10.6 3.9Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M12.3 11.4C14 12.7 15 14 15 15.6A3 3 0 0 1 9 15.6C9 14.6 9.4 13.8 10.2 13.2C10.3 13.9 10.6 14.3 11 14.5C11 13.3 11.3 12.2 12.3 11.4Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
  </Line>
);

export const TasksIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M8.5 3H18.9A0.6 0.6 0 0 1 19.5 3.6V17A4 4 0 0 1 15.5 21H8.5A4 4 0 0 1 4.5 17V7A4 4 0 0 1 8.5 3Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M8.6 9.6L10.2 11.1L13 8M8.7 16H15.3" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const CalendarIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M7 5H20.4A0.6 0.6 0 0 1 21 5.6V17A4 4 0 0 1 17 21H7A4 4 0 0 1 3 17V9A4 4 0 0 1 7 5Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M3.4 10.4H20.6M8 3V6.4M16 3V6.4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M6.75 15.4A1.25 1.25 0 1 1 9.25 15.4A1.25 1.25 0 1 1 6.75 15.4Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
    <path d="M10.75 15.4A1.25 1.25 0 1 1 13.25 15.4A1.25 1.25 0 1 1 10.75 15.4Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
  </Line>
);

export const CoursesIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M12 6.6C9.8 4.9 7 4.2 4.2 4.3C3.5 4.3 3 4.8 3 5.5V17.3C3 18 3.5 18.5 4.2 18.5C7 18.5 9.8 19.1 12 20.7C14.2 19.1 17 18.5 19.8 18.5C20.5 18.5 21 18 21 17.3V4.3C17.8 4.1 14.4 4.8 12 6.6Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M12 6.8V20.4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const BellIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M12 3C8.4 3 6 5.7 6 9.1V12.4L4.3 15.6C3.9 16.4 4.4 17.3 5.3 17.3H18.7C19.6 17.3 20.1 16.4 19.7 15.6L18 12.4V9.1C18 5.7 15.6 3 12 3Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M9.6 20.4C10.2 21.1 11 21.5 12 21.5S13.8 21.1 14.4 20.4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const RefreshIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M19.6 14.5A8 8 0 1 1 17.7 6.4L20.2 8.8M20.2 3.8V8.8H15.2" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const EyeIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M2.8 12C4.6 8 8 5.6 12 5.6S19.4 8 21.2 12C19.4 16 16 18.4 12 18.4S4.6 16 2.8 12Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M9.1 12A2.9 2.9 0 1 1 14.9 12A2.9 2.9 0 1 1 9.1 12Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const EyeOffIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M3 9.4C5 12.8 8.2 14.8 12 14.8S19 12.8 21 9.4M12 14.8V18.4M6.6 13.2L4.7 16M17.4 13.2L19.3 16" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const PlusIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M12 4.6V19.4M4.6 12H19.4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const PersonIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M7.6 8A4.4 4.4 0 1 1 16.4 8A4.4 4.4 0 1 1 7.6 8Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M4.4 20.6C4.8 17 7.8 14.9 12 14.9S19.2 17 19.6 20.6" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const SearchIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M3.8 10.8A7 7 0 1 1 17.8 10.8A7 7 0 1 1 3.8 10.8Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M16 16L20.6 20.6" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const ChevronDownIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M5.8 9.2L12 15.4L18.2 9.2" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const ChevronRightIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M9.4 5.8L15.6 12L9.4 18.2" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const ChevronLeftIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M14.6 5.8L8.4 12L14.6 18.2" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const MoreIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M3.8 12A1.6 1.6 0 1 1 7 12A1.6 1.6 0 1 1 3.8 12Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
    <path d="M10.4 12A1.6 1.6 0 1 1 13.6 12A1.6 1.6 0 1 1 10.4 12Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
    <path d="M17 12A1.6 1.6 0 1 1 20.2 12A1.6 1.6 0 1 1 17 12Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
  </Line>
);

export const CheckIcon = (p: IconProps) => (
  <Line {...p}>
    <path pathLength={1} d="M4.8 12.8L9.6 17.4L19.2 7" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const DoneIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M3 12A9 9 0 1 1 21 12A9 9 0 1 1 3 12Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M8 12.4L10.8 15L16 9.4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const ClockIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M3 12A9 9 0 1 1 21 12A9 9 0 1 1 3 12Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M12 7.2V12.2L15.2 14.2" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const LockIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M8.2 10H19A0.6 0.6 0 0 1 19.6 10.6V17.2A3.8 3.8 0 0 1 15.8 21H8.2A3.8 3.8 0 0 1 4.4 17.2V13.8A3.8 3.8 0 0 1 8.2 10Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M7.8 9.8V7.4A4.2 4.2 0 0 1 16.2 7.4V9.8" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M10.6 15.5A1.4 1.4 0 1 1 13.4 15.5A1.4 1.4 0 1 1 10.6 15.5Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
  </Line>
);

export const InfoIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M3 12A9 9 0 1 1 21 12A9 9 0 1 1 3 12Z" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M12 11.6V16.4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M10.75 8A1.25 1.25 0 1 1 13.25 8A1.25 1.25 0 1 1 10.75 8Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
  </Line>
);

export const CloseIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M5.6 5.6L18.4 18.4M18.4 5.6L5.6 18.4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const EditIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M15.4 4.7A2.5 2.5 0 0 1 19.3 8.6L8.6 19.3L3.8 20.2L4.7 15.4ZM13 7.2L16.8 11" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const UploadIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M12 15.4V4.2M7.4 8.6L12 4L16.6 8.6M4 14.6V16.8A3.6 3.6 0 0 0 7.6 20.4H16.4A3.6 3.6 0 0 0 20 16.8V14.6" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

/* Drawn at 18 in Figma, where the buttons that carry them are. */
export const CalendarPlusIcon = (p: IconProps) => (
  <Line viewBox="0 0 18 18" width="18" height="18" {...p}>
    <path d="M5.25 3.75H15.3A.45 .45 0 0 1 15.75 4.2V12.75A3 3 0 0 1 12.75 15.75H5.25A3 3 0 0 1 2.25 12.75V6.75A3 3 0 0 1 5.25 3.75ZM2.55 7.8H15.45M6 2.25V4.8M12 2.25V4.8M9 9.75V13.65M7.05 11.7H10.95" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const DownloadIcon = (p: IconProps) => (
  <Line viewBox="0 0 18 18" width="18" height="18" {...p}>
    <path d="M9 3.15V11.55M5.55 8.25L9 11.7L12.45 8.25M3 10.95V12.6A2.7 2.7 0 0 0 5.7 15.3H12.3A2.7 2.7 0 0 0 15 12.6V10.95" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const ExternalIcon = (p: IconProps) => (
  <Line viewBox="0 0 18 18" width="18" height="18" {...p}>
    <path d="M7.8 3.6H5.85A2.85 2.85 0 0 0 3 6.45V12.15A2.85 2.85 0 0 0 5.85 15H11.55A2.85 2.85 0 0 0 14.4 12.15V10.2M10.8 2.85H15.15V7.2M14.85 3.15L8.7 9.3" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const AttachIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M20.4 11.2L12 19.6A5 5 0 0 1 4.9 12.5L13.3 4.1A3.4 3.4 0 0 1 18.1 8.9L9.9 17.1A1.7 1.7 0 0 1 7.5 14.7L15 7.2" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);

export const TodaySolidIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M10 2.9L3.5 8.3C2.5 9.1 2 10.1 2 11.3V17A5 5 0 0 0 7 22H17A5 5 0 0 0 22 17V11.3C22 10.1 21.5 9.1 20.5 8.3L14 2.9C12.8 1.9 11.2 1.9 10 2.9ZM12.3 11.4C14 12.7 15 14 15 15.6A3 3 0 0 1 9 15.6C9 14.6 9.4 13.8 10.2 13.2C10.3 13.9 10.6 14.3 11 14.5C11 13.3 11.3 12.2 12.3 11.4Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
  </Line>
);

export const TasksSolidIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M8.5 2H19.9A0.6 0.6 0 0 1 20.5 2.6V17A5 5 0 0 1 15.5 22H8.5A5 5 0 0 1 3.5 17V7A5 5 0 0 1 8.5 2ZM7.92 10.43L10.25 12.61L13.83 8.78A1 1 0 0 0 12.37 7.42L10.15 9.79L9.28 8.97A1 1 0 0 0 7.92 10.43ZM8.7 17L15.3 17A1 1 0 0 0 15.3 15L8.7 15A1 1 0 0 0 8.7 17Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
  </Line>
);

export const CalendarSolidIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M8 2A1 1 0 0 1 9 3V4H15V3A1 1 0 0 1 17 3V4H21.2A.8 .8 0 0 1 22 4.8V8.6H2V9A5 5 0 0 1 7 4V3A1 1 0 0 1 8 2Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
    <path d="M2 10.6H22V17A5 5 0 0 1 17 22H7A5 5 0 0 1 2 17ZM6.6 15.8A1.4 1.4 0 1 1 9.4 15.8A1.4 1.4 0 1 1 6.6 15.8ZM11 15.8A1.4 1.4 0 1 1 13.8 15.8A1.4 1.4 0 1 1 11 15.8Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
  </Line>
);

export const CoursesSolidIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M10.4 6.5C8.4 5.1 6.1 4.4 3.5 4.4C2.7 4.4 2 5 2 5.9V17.9C2 18.7 2.6 19.4 3.5 19.4C5.9 19.4 8 19.8 9.9 20.8C10.4 21.1 11 20.8 11 20.2V7.6C11 7.1 10.8 6.8 10.4 6.5Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
    <path d="M13.6 6.5C15.9 4.9 18.6 4.2 21.4 4.2A.6 .6 0 0 1 22 4.8V17.9C22 18.7 21.4 19.4 20.5 19.4C18.1 19.4 16 19.8 14.1 20.8C13.6 21.1 13 20.8 13 20.2V7.6C13 7.1 13.2 6.8 13.6 6.5Z" fill="currentColor" fillRule="evenodd" clipRule="evenodd" />
  </Line>
);

/** Figma 83:5787; the only one without a file of its own. */
export const GradesIcon = (p: IconProps) => (
  <Line {...p}>
    <rect x="3.6" y="13" width="4" height="7.4" rx="1.6" stroke="currentColor" strokeWidth="1.8" />
    <rect x="10" y="8.2" width="4" height="12.2" rx="1.6" stroke="currentColor" strokeWidth="1.8" />
    <rect x="16.4" y="3.4" width="4" height="17" rx="1.6" stroke="currentColor" strokeWidth="1.8" />
  </Line>
);

export const GradesSolidIcon = (p: IconProps) => (
  <Line {...p}>
    <rect x="2.9" y="12.5" width="5.4" height="8.4" rx="2" fill="currentColor" />
    <rect x="9.3" y="7.7" width="5.4" height="13.2" rx="2" fill="currentColor" />
    <rect x="15.7" y="2.9" width="5.4" height="18" rx="2" fill="currentColor" />
  </Line>
);

/** The bell filled in: the same outline, closed (there is no file for it). */
export const BellSolidIcon = (p: IconProps) => (
  <Line {...p}>
    <path d="M12 3C8.4 3 6 5.7 6 9.1V12.4L4.3 15.6C3.9 16.4 4.4 17.3 5.3 17.3H18.7C19.6 17.3 20.1 16.4 19.7 15.6L18 12.4V9.1C18 5.7 15.6 3 12 3Z" fill="currentColor" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    <path d="M9.6 20.4C10.2 21.1 11 21.5 12 21.5S13.8 21.1 14.4 20.4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </Line>
);
