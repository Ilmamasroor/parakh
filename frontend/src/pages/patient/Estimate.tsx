// Owner: Muneeba. Estimate → true cost → PM-JAY → track record → "Make my plan".
import { useMemo, useState, type FormEvent } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api, ApiError } from '../../api/client'
import type { Estimate as EstimateT, HospitalCategory, Procedure, RoomCategory, TrackRecord, TravelMode, TrueCost } from '../../api/types'
import CostRange from '../../components/CostRange'
import Money from '../../components/Money'
import Button from '../../components/Button'
import Icon from '../../components/Icon'
import { ErrorState, PageTitle, SampleTag, Segmented, Select } from '../../components/ui'
import { CITIES, isLoggedIn, localDate, useLang } from '../../lib/patient'
import { makePlan } from '../../lib/makePlan'

const CATEGORIES: HospitalCategory[] = ['GOVT', 'TRUST', 'PRIVATE_STANDARD', 'PRIVATE_PREMIUM']
const ROOMS: RoomCategory[] = ['GENERAL', 'SEMI_PRIVATE', 'PRIVATE']
const MODES: TravelMode[] = ['BUS', 'TRAIN', 'CAR', 'BIKE']

export default function Estimate() {
  const { t } = useTranslation()
  const lang = useLang()
  const [params] = useSearchParams()
  const specialty = params.get('specialty')
  // From the Facility page's "Estimate cost here": use that hospital's own price rows.
  const facilityId = Number(params.get('facilityId')) || null
  const facility = useQuery({
    queryKey: ['facility', facilityId], enabled: facilityId != null,
    queryFn: () => api<{ name: string }>(`/facilities/${facilityId}`),
  })

  const procs = useQuery({ queryKey: ['procedures'], queryFn: () => api<Procedure[]>('/procedures') })
  const list = useMemo(() => {
    const all = procs.data ?? []
    const mine = specialty ? all.filter((p) => p.specialty === specialty) : []
    return mine.length ? [...mine, ...all.filter((p) => p.specialty !== specialty)] : all
  }, [procs.data, specialty])

  const [code, setCode] = useState(params.get('procedure') ?? 'KNEE_REPLACEMENT')
  const [city, setCity] = useState('Bhopal')
  const [category, setCategory] = useState<HospitalCategory>('PRIVATE_STANDARD')
  const [room, setRoom] = useState<RoomCategory>('SEMI_PRIVATE')
  const [stayDays, setStayDays] = useState<string>('')
  const proc = list.find((p) => p.code === code)
  const isProcedure = proc ? proc.type === 'PROCEDURE' : true

  const estimate = useMutation({
    mutationFn: () => api<EstimateT>('/estimates', {
      method: 'POST',
      body: {
        procedureCode: code, city, facilityId, hospitalCategory: category,
        roomCategory: isProcedure ? room : 'NA',
        stayDays: stayDays === '' ? undefined : Number(stayDays),
      },
    }),
  })

  const onSubmit = (e: FormEvent) => { e.preventDefault(); estimate.mutate() }
  const name = (p: Procedure) => (lang === 'hi' ? p.nameHi : p.nameEn)

  return (
    <div className="space-y-6">
      <PageTitle title={t('patient.est.title')} subtitle={t('patient.est.subtitle')} />
      {facilityId != null && facility.data && (
        <p className="-mt-2 flex items-center gap-2 rounded-2xl bg-primary/5 px-4 py-3 text-[15px] text-primary">
          <Icon name="pin" className="h-4 w-4 flex-none" />{t('patient.est.atFacility', { name: facility.data.name })}
        </p>
      )}

      <form onSubmit={onSubmit} className="space-y-4 rounded-3xl bg-white p-5 shadow-sm ring-1 ring-slate-200">
        {procs.isError ? <ErrorState onRetry={() => procs.refetch()} /> : (
          <Select id="est-procedure" label={t('patient.est.procedure')} value={code} disabled={procs.isLoading}
            onChange={(e) => { setCode(e.target.value); setStayDays('') }}>
            {procs.isLoading && <option>{t('common.loading')}</option>}
            {(['PROCEDURE', 'TEST', 'CONSULT'] as const).map((type) => (
              <optgroup key={type} label={t(`patient.est.type.${type}`)}>
                {list.filter((p) => p.type === type).map((p) => <option key={p.code} value={p.code}>{name(p)}</option>)}
              </optgroup>
            ))}
          </Select>
        )}
        <Select id="est-city" label={t('patient.est.city')} value={city} onChange={(e) => setCity(e.target.value)}>
          {CITIES.map((c) => <option key={c.name} value={c.name}>{lang === 'hi' ? c.hi : c.name}</option>)}
        </Select>
        <Segmented label={t('patient.est.hospitalType')} value={category} onChange={setCategory}
          options={CATEGORIES.map((c) => ({ value: c, label: t(`patient.category.${c}`) }))} />
        {isProcedure && (
          <>
            <Segmented label={t('patient.est.room')} value={room} onChange={setRoom}
              options={ROOMS.map((r) => ({ value: r, label: t(`patient.room.${r}`) }))} />
            <div className="w-40 space-y-1.5">
              <label htmlFor="est-stay" className="block text-sm font-medium text-slate-700">{t('patient.est.stayDays')}</label>
              <input id="est-stay" type="number" min={0} max={60} inputMode="numeric" value={stayDays}
                placeholder={proc ? String(proc.typicalStayDays) : ''} onChange={(e) => setStayDays(e.target.value)}
                className="min-h-11 w-full rounded-xl border border-slate-300 px-3 text-base outline-none focus:border-primary focus:ring-2 focus:ring-primary/20" />
            </div>
          </>
        )}
        <Button type="submit" loading={estimate.isPending} className="w-full text-base">{t('patient.est.submit')}</Button>
      </form>

      {estimate.isError && <ErrorState message={estimate.error instanceof ApiError ? estimate.error.message : undefined} onRetry={() => estimate.mutate()} />}
      {estimate.data && <Result key={estimate.data.id} est={estimate.data} type={proc?.type} />}
    </div>
  )
}

function Result({ est, type }: { est: EstimateT; type: Procedure['type'] | undefined }) {
  const { t } = useTranslation()
  const max = Math.max(...est.items.map((i) => i.high), 1)
  return (
    <section className="space-y-6" aria-live="polite">
      <div>
        <h2 className="mb-3 text-xl font-bold">{est.procedure.name}</h2>
        <CostRange cost={est.cost} />
        <TrackRecordLine code={est.procedure.code} />
        {est.fallback && <p className="mt-2 text-sm text-slate-500">{t('patient.est.fallback')}</p>}
      </div>

      <div className="rounded-3xl bg-white p-5 shadow-sm ring-1 ring-slate-200">
        <h3 className="font-semibold">{t('patient.est.breakdown')}</h3>
        <ul className="mt-3 space-y-3">
          {est.items.map((i) => (
            <li key={i.name}>
              <div className="flex justify-between gap-3 text-[15px]">
                <span className="min-w-0">{i.name}</span>
                <span className="flex-none font-medium"><Money amount={i.low} short /> – <Money amount={i.high} short /></span>
              </div>
              <div className="mt-1.5 h-2 rounded-full bg-slate-100">
                <div className="relative h-2 rounded-full bg-primary/30" style={{ width: `${(i.high / max) * 100}%` }}>
                  <div className="h-2 rounded-full bg-primary" style={{ width: `${(i.low / i.high) * 100}%` }} />
                </div>
              </div>
            </li>
          ))}
        </ul>
        {!!est.notes?.length && (
          <ul className="mt-4 space-y-1 border-t border-slate-100 pt-3 text-sm text-slate-600">
            {est.notes.map((n) => <li key={n}>{n}</li>)}
          </ul>
        )}
        <p className="mt-3 text-xs text-slate-500">{t('cost.indicative')}</p>
      </div>

      <TrueCostPanel est={est} type={type} />
    </section>
  )
}

function TrackRecordLine({ code }: { code: string }) {
  const { t } = useTranslation()
  const [open, setOpen] = useState(false)
  const q = useQuery({ queryKey: ['track', code], queryFn: () => api<TrackRecord>(`/estimates/track-record?procedureCode=${code}`) })
  const r = q.data
  if (!r || r.reviews < 5 || r.withinRangeRate == null) return null
  return (
    <div className="mt-3 rounded-2xl bg-white px-4 py-3 text-sm shadow-sm ring-1 ring-slate-200">
      <button onClick={() => setOpen((o) => !o)} aria-expanded={open} className="flex w-full items-center gap-2 text-left">
        <Icon name="check" className="h-5 w-5 flex-none text-primary" />
        <span className="flex-1">
          {t('patient.track.line', { n: r.reviews, pct: Math.round(r.withinRangeRate * 100) })}
          {r.avgRating != null && <> · {r.avgRating.toFixed(1)}★</>}
        </span>
        {r.includesSynthetic && <SampleTag />}
      </button>
      {open && (
        <ul className="mt-3 space-y-2 border-t border-slate-100 pt-3">
          {r.byConfidence.map((c) => (
            <li key={c.confidence} className="flex items-center gap-3">
              <span className="w-20 flex-none">{t(`cost.${c.confidence}`)}</span>
              <span className="h-2 flex-1 rounded-full bg-slate-100">
                <span className="block h-2 rounded-full bg-primary" style={{ width: `${(c.withinRangeRate ?? 0) * 100}%` }} />
              </span>
              <span className="w-24 flex-none text-right text-slate-600">
                {c.withinRangeRate == null ? '—' : `${Math.round(c.withinRangeRate * 100)}%`} · {c.reviews}
              </span>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

function Stepper({ id, label, value, min, max, onChange }: { id: string; label: string; value: number; min: number; max: number; onChange: (v: number) => void }) {
  const { t } = useTranslation()
  return (
    <div className="space-y-1.5">
      <label htmlFor={id} className="block text-sm font-medium text-slate-700">{label}</label>
      <div className="flex items-center gap-1">
        <button type="button" aria-label={t('patient.less')} onClick={() => onChange(Math.max(min, value - 1))} className="h-11 w-11 rounded-xl border border-slate-300 text-lg font-semibold">−</button>
        <input id={id} type="number" inputMode="numeric" min={min} max={max} value={value}
          onChange={(e) => onChange(Math.min(max, Math.max(min, Number(e.target.value) || 0)))}
          className="h-11 w-14 rounded-xl border border-slate-300 text-center text-base outline-none focus:border-primary" />
        <button type="button" aria-label={t('patient.more')} onClick={() => onChange(Math.min(max, value + 1))} className="h-11 w-11 rounded-xl border border-slate-300 text-lg font-semibold">+</button>
      </div>
    </div>
  )
}

function TrueCostPanel({ est, type }: { est: EstimateT; type: Procedure['type'] | undefined }) {
  const { t } = useTranslation()
  const lang = useLang()
  const navigate = useNavigate()
  const [homeCity, setHomeCity] = useState(localStorage.getItem('parakh.homeCity') ?? 'Vidisha')
  const [mode, setMode] = useState<TravelMode>('BUS')
  const [trips, setTrips] = useState(type === 'PROCEDURE' ? 3 : 1)
  const [attendants, setAttendants] = useState(1)
  const [days, setDays] = useState(est.stayDays ?? 0)
  const [wage, setWage] = useState('450')
  const [pmjay, setPmjay] = useState(localStorage.getItem('parakh.pmjay') !== 'false')
  const [start, setStart] = useState(localDate())
  const [planError, setPlanError] = useState<string | null>(null)

  const tc = useMutation({
    mutationFn: () => api<TrueCost>(`/estimates/${est.id}/true-cost`, {
      method: 'POST',
      body: { homeCity, travelMode: mode, trips, attendants, stayDays: days, dailyWage: Number(wage) || 0, hasPmjayCard: pmjay },
    }),
  })

  const plan = useMutation({
    mutationFn: () => makePlan({ t, estimateId: est.id, procedureName: est.procedure.name, type, stayDays: est.stayDays ?? days, budget: tc.data?.trueTotal ?? est.cost.mid, startDate: start }),
    onSuccess: (p) => navigate(`/plans/${p.id}`),
    onError: (e) => setPlanError(e instanceof ApiError && e.status === 401 ? t('patient.loginForPlan') : t('common.error')),
  })

  const r = tc.data
  return (
    <>
      <form onSubmit={(e) => { e.preventDefault(); tc.mutate() }} className="space-y-4 rounded-3xl border-2 border-accent/60 bg-amber-50/60 p-5">
        <div>
          <h3 className="text-lg font-bold">{t('patient.tc.title')}</h3>
          <p className="text-[15px] text-slate-700">{t('patient.tc.subtitle')}</p>
        </div>
        <Select id="tc-home" label={t('patient.tc.homeCity')} value={homeCity} onChange={(e) => setHomeCity(e.target.value)}>
          {CITIES.map((c) => <option key={c.name} value={c.name}>{lang === 'hi' ? c.hi : c.name}</option>)}
        </Select>
        <Segmented label={t('patient.tc.mode')} value={mode} onChange={setMode} options={MODES.map((m) => ({ value: m, label: t(`patient.mode.${m}`) }))} />
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3">
          <Stepper id="tc-trips" label={t('patient.tc.trips')} value={trips} min={1} max={30} onChange={setTrips} />
          <Stepper id="tc-att" label={t('patient.tc.attendants')} value={attendants} min={0} max={5} onChange={setAttendants} />
          <Stepper id="tc-days" label={t('patient.tc.days')} value={days} min={0} max={60} onChange={setDays} />
        </div>
        <div className="w-48 space-y-1.5">
          <label htmlFor="tc-wage" className="block text-sm font-medium text-slate-700">{t('patient.tc.wage')}</label>
          <input id="tc-wage" type="number" inputMode="numeric" min={0} value={wage} onChange={(e) => setWage(e.target.value)}
            className="min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3 text-base outline-none focus:border-primary focus:ring-2 focus:ring-primary/20" />
        </div>
        <label htmlFor="tc-pmjay" className="flex min-h-11 items-center gap-3 text-[15px]">
          <input id="tc-pmjay" type="checkbox" checked={pmjay} onChange={(e) => setPmjay(e.target.checked)} className="h-5 w-5 accent-primary" />
          {t('patient.tc.pmjayCard')}
        </label>
        <Button type="submit" variant="secondary" loading={tc.isPending} className="w-full text-base">{t('patient.tc.submit')}</Button>
        {tc.isError && <ErrorState onRetry={() => tc.mutate()} />}
      </form>

      {r && (
        <div className="overflow-hidden rounded-3xl bg-white shadow-sm ring-1 ring-slate-200" aria-live="polite">
          <div className="p-5">
            <h3 className="font-semibold">{t('patient.tc.resultTitle')}</h3>
            <ul className="mt-3 divide-y divide-slate-100">
              <li className="flex justify-between gap-3 py-2.5 text-[15px]">
                <span>{t('patient.tc.treatment')}</span><Money amount={r.treatmentMid} />
              </li>
              {r.lines.map((l) => (
                <li key={l.name} className="py-2.5">
                  <div className="flex justify-between gap-3 text-[15px]"><span>{l.name}</span><span className="font-medium">+ <Money amount={l.amount} /></span></div>
                  <p className="mt-0.5 text-xs text-slate-500">{l.formula}</p>
                </li>
              ))}
            </ul>
          </div>
          <div className="flex items-end justify-between gap-3 bg-slate-900 px-5 py-4 text-white">
            <div>
              <p className="text-sm text-white/70">{t('patient.tc.trueTotal')}</p>
              <p className="text-xs text-white/60">{t('cost.indicative')}</p>
            </div>
            <p className="text-3xl font-bold tracking-tight"><Money amount={r.trueTotal} /></p>
          </div>
          {r.pmjay && (
            <div className={`px-5 py-4 text-[15px] ${r.pmjay.eligible ? 'bg-emerald-50 text-emerald-900' : 'bg-slate-50 text-slate-700'}`}>
              {r.pmjay.eligible && r.pmjay.outOfPocketLow != null && r.pmjay.outOfPocketHigh != null ? (
                <p>
                  <strong>{t('patient.tc.withPmjay')}: <Money amount={r.pmjay.outOfPocketLow} /> – <Money amount={r.pmjay.outOfPocketHigh} /></strong>
                  {r.pmjay.coveredUpTo != null && <> · {t('patient.tc.covered')} <Money amount={r.pmjay.coveredUpTo} /></>}
                </p>
              ) : <p className="font-semibold">{t('patient.tc.notCovered')}</p>}
              <p className="mt-1 text-sm opacity-80">{r.pmjay.note}</p>
            </div>
          )}
        </div>
      )}

      <div className="rounded-3xl bg-white p-5 shadow-sm ring-1 ring-slate-200">
        <h3 className="font-semibold">{t('patient.est.planTitle')}</h3>
        <p className="mt-1 text-[15px] text-slate-600">{t('patient.est.planText')}</p>
        <div className="mt-4 flex flex-wrap items-end gap-3">
          <div className="space-y-1.5">
            <label htmlFor="plan-start" className="block text-sm font-medium text-slate-700">{t('patient.est.startDate')}</label>
            <input id="plan-start" type="date" value={start} min={localDate()} onChange={(e) => setStart(e.target.value)}
              className="min-h-11 rounded-xl border border-slate-300 px-3 text-base outline-none focus:border-primary" />
          </div>
          <Button onClick={() => (isLoggedIn() ? plan.mutate() : navigate('/login'))} loading={plan.isPending} className="flex-1 text-base">
            <Icon name="plan" />{t('patient.est.makePlan')}
          </Button>
        </div>
        {!isLoggedIn() && <p className="mt-2 text-sm text-slate-500">{t('patient.loginForPlan')}</p>}
        {planError && <ErrorState message={planError} />}
      </div>
    </>
  )
}
