import { createI18n } from 'vue-i18n'
import en from './en.json'

/**
 * English-first UI (decision A7). Additional locales can be added by dropping a
 * message catalog next to en.json and registering it here — no code changes needed.
 */
export const i18n = createI18n({
  legacy: false,
  locale: 'en',
  fallbackLocale: 'en',
  messages: { en }
})
