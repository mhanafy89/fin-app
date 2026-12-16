import { getLocales } from 'expo-localization';
import { createInstance } from 'i18next';
import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react';
import { initReactI18next } from 'react-i18next';

import ar from '@/locales/ar';
import en from '@/locales/en';

import type { Language } from './money';

const deviceLanguage: Language = getLocales()[0]?.languageCode === 'ar' ? 'ar' : 'en';

const i18n = createInstance();

void i18n.use(initReactI18next).init({
  resources: { en: { translation: en }, ar: { translation: ar } },
  lng: deviceLanguage,
  fallbackLng: 'en',
  interpolation: { escapeValue: false },
});

type LanguageContextValue = {
  language: Language;
  isRTL: boolean;
  toggleLanguage: () => void;
};

const LanguageContext = createContext<LanguageContextValue | null>(null);

/**
 * Holds the UI language. Layout direction is applied per screen with the `direction` style, so a
 * switch takes effect immediately without an app reload. Switching never touches stored
 * financial values or user-entered names (PRD FR-010).
 */
export function LanguageProvider({ children }: { children: ReactNode }) {
  const [language, setLanguage] = useState<Language>(deviceLanguage);
  const toggleLanguage = useCallback(() => {
    const next: Language = language === 'ar' ? 'en' : 'ar';
    void i18n.changeLanguage(next);
    setLanguage(next);
  }, [language]);
  const value = useMemo(
    () => ({ language, isRTL: language === 'ar', toggleLanguage }),
    [language, toggleLanguage],
  );
  return <LanguageContext.Provider value={value}>{children}</LanguageContext.Provider>;
}

export function useLanguage(): LanguageContextValue {
  const value = useContext(LanguageContext);
  if (!value) {
    throw new Error('useLanguage must be used inside LanguageProvider');
  }
  return value;
}

export default i18n;
