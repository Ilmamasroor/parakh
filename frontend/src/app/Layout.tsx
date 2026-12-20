import { NavLink, Outlet } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { setLanguage } from '../i18n'

const links = [
  ['/', 'nav.home'], ['/assistant', 'nav.assistant'], ['/discover', 'nav.discover'],
  ['/estimate', 'nav.estimate'], ['/bill-check', 'nav.billCheck'], ['/plans', 'nav.plans'], ['/profile', 'nav.profile'],
] as const

export default function Layout() {
  const { t, i18n } = useTranslation()
  return (
    <div className="mx-auto min-h-screen max-w-3xl">
      <header className="flex items-center justify-between bg-primary px-4 py-2 text-white">
        <span className="text-lg font-bold">{t('app.name')}</span>
        <div className="flex items-center gap-2">
          <button onClick={() => setLanguage(i18n.language === 'hi' ? 'en' : 'hi')} className="rounded px-2 text-sm underline">
            {i18n.language === 'hi' ? 'English' : 'हिंदी'}
          </button>
          <a href="tel:108" className="flex items-center rounded-lg bg-danger px-3 text-sm font-bold">108</a>
        </div>
      </header>
      <nav className="flex gap-1 overflow-x-auto border-b bg-white px-2">
        {links.map(([to, key]) => (
          <NavLink key={to} to={to} end={to === '/'} className={({ isActive }) => `flex items-center whitespace-nowrap px-3 text-sm ${isActive ? 'border-b-2 border-primary font-semibold text-primary' : 'text-slate-600'}`}>
            {t(key)}
          </NavLink>
        ))}
      </nav>
      <main className="p-4">
        <Outlet />
      </main>
    </div>
  )
}
