import { Link, NavLink, Outlet, useLocation } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { setLanguage } from '../i18n'
import Icon, { type IconName } from '../components/Icon'

// Bottom tabs: the five things a patient comes back for. Bill check and profile live on Home and in the header.
const tabs: [string, string, IconName][] = [
  ['/', 'nav.home', 'home'],
  ['/assistant', 'nav.assistant', 'chat'],
  ['/discover', 'nav.discover', 'map'],
  ['/estimate', 'nav.estimate', 'rupee'],
  ['/plans', 'nav.plans', 'plan'],
]

export default function Layout() {
  const { t, i18n } = useTranslation()
  const { pathname } = useLocation()
  const isAdmin = pathname.startsWith('/admin')
  const hi = i18n.language === 'hi'

  return (
    <div className="min-h-screen bg-slate-50">
      <header className="sticky top-0 z-40 bg-primary text-white shadow-sm">
        <div className="mx-auto flex max-w-3xl items-center justify-between gap-2 px-4 py-2">
          <Link to="/" className="flex items-center gap-2 text-lg font-bold tracking-tight">
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-white/15">
              <Icon name="shield" className="h-5 w-5" />
            </span>
            {t('app.name')}
          </Link>
          <div className="flex items-center gap-1.5">
            <div role="group" aria-label={t('patient.switchLanguage')} className="flex rounded-full bg-white/15 p-0.5">
              {(['en', 'hi'] as const).map((l) => {
                const on = (l === 'hi') === hi
                return (
                  <button key={l} lang={l} aria-pressed={on} onClick={() => setLanguage(l)}
                    className={`rounded-full px-3.5 text-sm font-semibold ${on ? 'bg-white text-primary' : 'text-white/85 hover:text-white'}`}>
                    {l === 'en' ? 'EN' : 'हि'}
                  </button>
                )
              })}
            </div>
            {!isAdmin && (
              <NavLink to="/profile" aria-label={t('nav.profile')} className="flex w-11 items-center justify-center rounded-lg hover:bg-white/10">
                <Icon name="user" />
              </NavLink>
            )}
            <a href="tel:108" className="flex items-center gap-1.5 rounded-full bg-danger px-3.5 text-sm font-bold shadow-sm ring-2 ring-white/30">
              <Icon name="phone" className="h-4 w-4" />108
            </a>
          </div>
        </div>
      </header>

      <main className={`mx-auto max-w-3xl px-4 pt-5 ${isAdmin ? 'pb-10' : 'pb-32'}`}>
        <Outlet />
        <p className="mt-10 text-center text-xs text-slate-500">{t('patient.footer')}</p>
      </main>

      {!isAdmin && (
        <nav aria-label={t('patient.mainNav')} className="fixed inset-x-0 bottom-0 z-40 border-t border-slate-200 bg-white/95 backdrop-blur pb-[env(safe-area-inset-bottom)]">
          <div className="mx-auto grid max-w-3xl grid-cols-5">
            {tabs.map(([to, key, icon]) => (
              <NavLink key={to} to={to} end={to === '/'}
                className={({ isActive }) => `flex min-h-16 flex-col items-center justify-center gap-0.5 text-xs font-medium ${isActive ? 'text-primary' : 'text-slate-500 hover:text-slate-800'}`}>
                {({ isActive }) => (
                  <>
                    <span className={`flex h-8 w-14 items-center justify-center rounded-full ${isActive ? 'bg-primary/10' : ''}`}>
                      <Icon name={icon} className="h-[22px] w-[22px]" />
                    </span>
                    <span className="truncate px-1">{t(key)}</span>
                  </>
                )}
              </NavLink>
            ))}
          </div>
        </nav>
      )}
    </div>
  )
}
