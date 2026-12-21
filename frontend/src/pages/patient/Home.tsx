// Owner: Muneeba. Search box, 4 tiles, next reminder, "For you" (real /facilities near home city), 108 bar.
import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api } from '../../api/client'
import type { Facility, Page, Plan, Reminder } from '../../api/types'
import Icon, { type IconName } from '../../components/Icon'
import { asList, cityByName, formatDate, isLoggedIn, useLang } from '../../lib/patient'

const TILES: [string, string, string, IconName][] = [
  ['/assistant', 'patient.home.tileAsk', 'patient.home.tileAskText', 'chat'],
  ['/discover', 'patient.home.tileFind', 'patient.home.tileFindText', 'map'],
  ['/estimate', 'patient.home.tileCost', 'patient.home.tileCostText', 'rupee'],
  ['/bill-check', 'patient.home.tileBill', 'patient.home.tileBillText', 'bill'],
]

export default function Home() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const [q, setQ] = useState('')
  const logged = isLoggedIn()
  const onSearch = (e: FormEvent) => { e.preventDefault(); navigate(q.trim() ? `/assistant?q=${encodeURIComponent(q.trim())}` : '/assistant') }

  return (
    <div className="space-y-6">
      <section className="-mx-4 -mt-5 bg-primary px-4 pb-8 pt-6 text-white">
        <h1 className="text-[28px] font-bold leading-tight tracking-tight">{t('patient.home.hello')}</h1>
        <p className="mt-1 text-[15px] text-white/85">{t('app.tagline')}</p>
        <form onSubmit={onSearch} className="mt-5 flex items-center gap-2 rounded-2xl bg-white p-1.5 shadow-lg">
          <label htmlFor="home-search" className="sr-only">{t('home.search')}</label>
          <input id="home-search" value={q} onChange={(e) => setQ(e.target.value)} placeholder={t('home.search')}
            className="min-h-12 flex-1 rounded-xl px-3 text-base text-slate-900 outline-none placeholder:text-slate-400" />
          <button type="submit" aria-label={t('patient.ask.send')} className="flex h-12 w-12 flex-none items-center justify-center rounded-xl bg-primary text-white">
            <Icon name="arrow" />
          </button>
        </form>
        <p className="mt-2 text-xs text-white/75">{t('patient.home.searchHint')}</p>
      </section>

      <div className="grid grid-cols-2 gap-3">
        {TILES.map(([to, title, text, icon]) => (
          <Link key={to} to={to} className="group flex min-h-32 flex-col justify-between rounded-3xl bg-white p-4 shadow-sm ring-1 ring-slate-200 hover:ring-primary">
            <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-primary/10 text-primary group-hover:bg-primary group-hover:text-white">
              <Icon name={icon} className="h-6 w-6" />
            </span>
            <span>
              <span className="block text-[17px] font-semibold leading-snug">{t(title)}</span>
              <span className="block text-sm text-slate-500">{t(text)}</span>
            </span>
          </Link>
        ))}
      </div>

      {logged && <NextReminder />}
      {logged && <ForYou />}

      <a href="tel:108" className="flex min-h-14 items-center justify-between rounded-2xl bg-red-50 px-5 text-red-800 ring-1 ring-red-200">
        <span className="font-semibold">{t('patient.home.emergency')}</span>
        <span className="flex items-center gap-2 rounded-full bg-danger px-4 py-2 font-bold text-white"><Icon name="phone" className="h-4 w-4" />108</span>
      </a>
    </div>
  )
}

function NextReminder() {
  const { t } = useTranslation()
  const lang = useLang()
  const r = useQuery({ queryKey: ['reminders'], queryFn: () => api<Reminder[]>('/reminders/upcoming') })
  const next = r.data?.[0]
  if (!next) return null // no plan yet: hide the card
  return (
    <Link to={next.planId ? `/plans/${next.planId}` : '/plans'} className="flex items-center gap-4 rounded-3xl bg-amber-50 p-4 ring-1 ring-amber-200">
      <span className="flex h-11 w-11 flex-none items-center justify-center rounded-2xl bg-accent text-slate-900"><Icon name="bell" /></span>
      <span className="min-w-0 flex-1">
        <span className="block text-xs font-medium text-amber-800">{t('patient.home.next')}</span>
        <span className="block font-semibold">{next.title}</span>
        <span className="block text-sm text-slate-600">{formatDate(next.remindAt, lang, true)}</span>
      </span>
      <Icon name="arrow" className="h-5 w-5 text-slate-400" />
    </Link>
  )
}

function ForYou() {
  const { t } = useTranslation()
  const homeName = localStorage.getItem('parakh.homeCity') ?? 'Vidisha'
  const home = cityByName(homeName) ?? cityByName('Vidisha')!
  const pmjay = localStorage.getItem('parakh.pmjay') === 'true'
  const near = useQuery({
    queryKey: ['home-near', home.name, pmjay],
    queryFn: () => api<Page<Facility>>(`/facilities?lat=${home.lat}&lng=${home.lng}&radiusKm=60&size=3${pmjay ? '&pmjay=true' : ''}`),
  })
  const plans = useQuery({ queryKey: ['plans'], queryFn: () => api<Plan[] | { items: Plan[] }>('/plans').then(asList) })
  const plan = plans.data?.[0]
  const facilities = near.data?.items ?? []
  if (!plan && !facilities.length) return null

  return (
    <section>
      <h2 className="mb-3 text-lg font-semibold">{t('home.forYou')}</h2>
      {plan && (
        <Link to={`/plans/${plan.id}`} className="mb-3 flex items-center gap-3 rounded-3xl bg-white p-4 shadow-sm ring-1 ring-slate-200 hover:ring-primary">
          <Icon name="plan" className="h-6 w-6 flex-none text-primary" />
          <span className="min-w-0 flex-1">
            <span className="block text-xs text-slate-500">{t('patient.home.continue')}</span>
            <span className="block font-semibold">{plan.title}</span>
          </span>
          <Icon name="arrow" className="h-5 w-5 text-slate-400" />
        </Link>
      )}
      {!!facilities.length && (
        <>
          <p className="mb-2 text-sm text-slate-600">{pmjay ? t('patient.home.nearPmjay', { city: home.name }) : t('patient.home.near', { city: home.name })}</p>
          <ul className="-mx-4 flex snap-x gap-3 overflow-x-auto px-4 pb-1">
            {facilities.map((f) => (
              <li key={f.id} className="w-64 flex-none snap-start">
                <Link to={`/facility/${f.id}`} className="flex h-full flex-col rounded-3xl bg-white p-4 shadow-sm ring-1 ring-slate-200 hover:ring-primary">
                  <span className="font-semibold leading-snug">{f.name}</span>
                  <span className="mt-1 text-sm text-slate-500">{f.city}{f.distanceKm != null && ` · ${t('patient.kmAway', { km: f.distanceKm.toFixed(1) })}`}</span>
                  <span className="mt-3 flex flex-wrap gap-1.5 text-xs font-medium">
                    <span className="rounded-full bg-slate-100 px-2 py-0.5">{t(`patient.category.${f.category}`)}</span>
                    {f.pmjayEmpanelled && <span className="rounded-full bg-emerald-50 px-2 py-0.5 text-emerald-800">PM-JAY{f.pmjaySynthetic ? '*' : ''}</span>}
                    {f.hasEmergency && <span className="rounded-full bg-red-50 px-2 py-0.5 text-red-700">{t('patient.home.er')}</span>}
                  </span>
                </Link>
              </li>
            ))}
          </ul>
          {facilities.some((f) => f.pmjaySynthetic) && <p className="mt-2 text-xs text-slate-500">{t('patient.home.pmjayNote')}</p>}
        </>
      )}
    </section>
  )
}
