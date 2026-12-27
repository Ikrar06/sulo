import { useI18n } from '@sulo/ui/i18n';
import { taskWords } from '@sulo/core/i18n/ext2-tasks';

export function useTaskWords() {
  const { m, locale } = useI18n();
  return { m, locale, w: taskWords(locale) };
}
