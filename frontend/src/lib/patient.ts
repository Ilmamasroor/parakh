// Small helpers shared by the patient screens (Muneeba).
import { useTranslation } from 'react-i18next'

// Same cities and coordinates as backend estimate/Places.java, so distances agree.
export const CITIES: { name: string; hi: string; lat: number; lng: number }[] = [
  { name: 'Vidisha', hi: 'विदिशा', lat: 23.5251, lng: 77.8081 },
  { name: 'Bhopal', hi: 'भोपाल', lat: 23.2599, lng: 77.4126 },
  { name: 'Sehore', hi: 'सीहोर', lat: 23.2032, lng: 77.0844 },
  { name: 'Raisen', hi: 'रायसेन', lat: 23.3327, lng: 77.7824 },
  { name: 'Sagar', hi: 'सागर', lat: 23.8388, lng: 78.7378 },
  { name: 'Guna', hi: 'गुना', lat: 24.6476, lng: 77.3113 },
  { name: 'Indore', hi: 'इंदौर', lat: 22.7196, lng: 75.8577 },
  { name: 'Jabalpur', hi: 'जबलपुर', lat: 23.1815, lng: 79.9864 },
]

export function cityByName(name: string | null | undefined) {
  return CITIES.find((c) => c.name.toLowerCase() === (name ?? '').toLowerCase())
}

export function useLang(): 'en' | 'hi' {
  const { i18n } = useTranslation()
  return i18n.language === 'hi' ? 'hi' : 'en'
}

export function isLoggedIn(): boolean {
  return !!localStorage.getItem('parakh.token')
}

export function logout() {
  localStorage.removeItem('parakh.token')
  localStorage.removeItem('parakh.user')
}

/** The backend returns arrays; the older mocks return { items }. Accept both. */
export function asList<T>(data: T[] | { items: T[] } | undefined | null): T[] {
  if (!data) return []
  return Array.isArray(data) ? data : data.items ?? []
}

/** Today as yyyy-mm-dd in local time (never toISOString, which is UTC). */
export function localDate(d: Date = new Date()): string {
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

export function addDays(date: string, days: number): string {
  const [y, m, d] = date.split('-').map(Number)
  return localDate(new Date(y, m - 1, d + days))
}

/** ISO-8601 with the browser's offset, e.g. 2026-12-27T09:00:00+05:30. */
export function localDateTime(date: string, time = '09:00'): string {
  const [y, m, d] = date.split('-').map(Number)
  const [hh, mm] = time.split(':').map(Number)
  const off = -new Date(y, m - 1, d, hh, mm).getTimezoneOffset()
  const sign = off >= 0 ? '+' : '-'
  const p = (n: number) => String(Math.abs(n)).padStart(2, '0')
  return `${date}T${time}:00${sign}${p(Math.trunc(off / 60))}:${p(off % 60)}`
}

export function formatDate(value: string, lang: 'en' | 'hi', withTime = false): string {
  const d = value.length === 10 ? new Date(`${value}T00:00:00`) : new Date(value)
  return d.toLocaleString(lang === 'hi' ? 'hi-IN' : 'en-IN', {
    day: 'numeric', month: 'short',
    ...(withTime ? { hour: 'numeric', minute: '2-digit' } : {}),
  })
}
