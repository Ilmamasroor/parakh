import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'
import en from './en.json'
import hi from './hi.json'

const saved = typeof localStorage !== 'undefined' ? localStorage.getItem('parakh.lang') : null

i18n.use(initReactI18next).init({
  resources: { en: { translation: en }, hi: { translation: hi } },
  lng: saved ?? 'hi',
  fallbackLng: 'en',
  interpolation: { escapeValue: false },
})

export function setLanguage(lng: 'en' | 'hi') {
  localStorage.setItem('parakh.lang', lng)
  i18n.changeLanguage(lng)
}

export default i18n
