// Owner: Muneeba. One plan: budget vs spent, steps, expenses, reminders, "How did our estimate do?".
import { useState, type FormEvent, type ReactNode } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api } from '../../api/client'
import type { ExpenseCategory, Plan, Review } from '../../api/types'
import Button from '../../components/Button'
import Icon from '../../components/Icon'
import Money from '../../components/Money'
import { BudgetBar } from '../../components/BudgetBar'
import { ErrorState, Loading, LoginNeeded, Select } from '../../components/ui'
import { formatDate, isLoggedIn, localDate, localDateTime, useLang } from '../../lib/patient'

const CATS: ExpenseCategory[] = ['TREATMENT', 'MEDICINE', 'TEST', 'TRAVEL', 'STAY', 'OTHER']
const input = 'min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3 text-base outline-none focus:border-primary focus:ring-2 focus:ring-primary/20'

function Section({ title, icon, children }: { title: string; icon: 'plan' | 'rupee' | 'bell' | 'star'; children: ReactNode }) {
  return (
    <section className="rounded-3xl bg-white p-5 shadow-sm ring-1 ring-slate-200">
      <h2 className="flex items-center gap-2 text-lg font-semibold"><Icon name={icon} className="h-5 w-5 text-primary" />{title}</h2>
      <div className="mt-3">{children}</div>
    </section>
  )
}

export default function PlanDetail() {
  const { t } = useTranslation()
  const { id } = useParams()
  const qc = useQueryClient()
  const key = ['plan', id]
  const q = useQuery({ queryKey: key, enabled: isLoggedIn(), queryFn: () => api<Plan>(`/plans/${id}`) })
  const refresh = () => { qc.invalidateQueries({ queryKey: key }); qc.invalidateQueries({ queryKey: ['plans'] }); qc.invalidateQueries({ queryKey: ['reminders'] }) }
  const call = useMutation({ mutationFn: (a: { path: string; method: string; body?: unknown }) => api(a.path, { method: a.method, body: a.body }), onSuccess: refresh })

  if (!isLoggedIn()) return <LoginNeeded text={t('patient.plans.loginText')} />
  if (q.isLoading) return <Loading lines={4} />
  if (q.isError || !q.data) return <ErrorState onRetry={() => q.refetch()} />
  const p = q.data
  const items = p.items ?? []
  const done = items.filter((i) => i.done).length
  const base = `/plans/${p.id}`

  return (
    <div className="space-y-5">
      <Link to="/plans" className="inline-flex items-center text-sm font-medium text-primary">← {t('patient.plans.title')}</Link>
      <div className="rounded-3xl bg-primary p-5 text-white">
        <h1 className="text-2xl font-bold tracking-tight">{p.title}</h1>
        <p className="mt-1 text-sm text-white/80">{t('patient.plans.progress', { done, total: items.length })}</p>
        <div className="mt-4 rounded-2xl bg-white p-4 text-slate-900"><BudgetBar budget={p.budget} spent={Number(p.spent) || 0} /></div>
        <p className="mt-2 text-xs text-white/70">{t('patient.plans.budgetNote')}</p>
      </div>
      {call.isError && <ErrorState />}

      <Section title={t('patient.plans.steps')} icon="plan">
        <ol className="space-y-2">
          {items.map((i) => (
            <li key={i.id}>
              <label className={`flex min-h-12 items-center gap-3 rounded-xl px-3 ${i.done ? 'bg-slate-50 text-slate-500' : 'bg-primary/5'}`}>
                <input type="checkbox" checked={i.done} className="h-5 w-5 accent-primary"
                  onChange={() => call.mutate({ path: `${base}/items/${i.id}`, method: 'PATCH', body: { done: !i.done } })} />
                <span className={`flex-1 text-[15px] ${i.done ? 'line-through' : ''}`}>{i.title}</span>
                {i.dueDate && <DateChip value={i.dueDate} />}
              </label>
            </li>
          ))}
          {!items.length && <p className="text-sm text-slate-500">{t('common.empty')}</p>}
        </ol>
        <AddStep onAdd={(title, dueDate) => call.mutate({ path: `${base}/items`, method: 'POST', body: { title, dueDate } })} />
      </Section>

      <Section title={t('patient.plans.expenses')} icon="rupee">
        <ul className="divide-y divide-slate-100">
          {(p.expenses ?? []).map((e) => (
            <li key={e.id} className="flex items-center gap-3 py-2.5">
              <div className="min-w-0 flex-1">
                <p className="text-[15px] font-medium">{e.note || t(`patient.expense.${e.category}`)}</p>
                <p className="text-xs text-slate-500">{t(`patient.expense.${e.category}`)} · <DateText value={e.spentOn} /></p>
              </div>
              <span className="font-semibold"><Money amount={e.amount} /></span>
              <button aria-label={t('patient.delete')} onClick={() => call.mutate({ path: `${base}/expenses/${e.id}`, method: 'DELETE' })} className="flex w-11 items-center justify-center text-slate-400 hover:text-red-600">
                <Icon name="trash" className="h-4 w-4" />
              </button>
            </li>
          ))}
        </ul>
        {!p.expenses?.length && <p className="text-sm text-slate-500">{t('patient.plans.noExpenses')}</p>}
        <AddExpense onAdd={(body) => call.mutate({ path: `${base}/expenses`, method: 'POST', body })} />
      </Section>

      <Section title={t('patient.plans.reminders')} icon="bell">
        <ul className="space-y-2">
          {(p.reminders ?? []).map((r) => (
            <li key={r.id} className={`flex min-h-12 items-center gap-3 rounded-xl px-3 ${r.done ? 'text-slate-400' : 'bg-amber-50'}`}>
              <Icon name="bell" className="h-4 w-4 flex-none" />
              <span className={`flex-1 text-[15px] ${r.done ? 'line-through' : ''}`}>{r.title}</span>
              <DateChip value={r.remindAt} withTime />
              {!r.done && (
                <button aria-label={t('patient.markDone')} onClick={() => call.mutate({ path: `${base}/reminders/${r.id}`, method: 'PATCH', body: { done: true } })} className="flex w-11 items-center justify-center text-primary">
                  <Icon name="check" />
                </button>
              )}
            </li>
          ))}
        </ul>
        {!p.reminders?.length && <p className="text-sm text-slate-500">{t('common.empty')}</p>}
        <AddReminder onAdd={(title, remindAt) => call.mutate({ path: `${base}/reminders`, method: 'POST', body: { title, remindAt } })} />
      </Section>

      {p.estimateId != null && (!!p.expenses?.length || (items.length > 0 && done === items.length)) && <ReviewCard estimateId={p.estimateId} />}
    </div>
  )
}

function DateText({ value, withTime = false }: { value: string; withTime?: boolean }) {
  return <>{formatDate(value, useLang(), withTime)}</>
}
function DateChip({ value, withTime = false }: { value: string; withTime?: boolean }) {
  return <span className="flex-none rounded-full bg-white px-2.5 py-1 text-xs font-medium text-slate-600 ring-1 ring-slate-200"><DateText value={value} withTime={withTime} /></span>
}

function Disclosure({ label, children }: { label: string; children: (close: () => void) => ReactNode }) {
  const [open, setOpen] = useState(false)
  if (!open) return <button onClick={() => setOpen(true)} className="mt-3 inline-flex items-center gap-1.5 text-sm font-semibold text-primary"><Icon name="plus" className="h-4 w-4" />{label}</button>
  return <div className="mt-3 rounded-2xl bg-slate-50 p-4">{children(() => setOpen(false))}</div>
}

function AddStep({ onAdd }: { onAdd: (title: string, dueDate: string) => void }) {
  const { t } = useTranslation()
  const [title, setTitle] = useState('')
  const [date, setDate] = useState(localDate())
  return (
    <Disclosure label={t('patient.plans.addStep')}>
      {(close) => (
        <form className="grid gap-3 sm:grid-cols-[1fr_auto_auto]" onSubmit={(e: FormEvent) => { e.preventDefault(); if (title.trim()) { onAdd(title.trim(), date); setTitle(''); close() } }}>
          <input aria-label={t('patient.plans.stepName')} placeholder={t('patient.plans.stepName')} value={title} onChange={(e) => setTitle(e.target.value)} className={input} maxLength={160} required />
          <input aria-label={t('patient.plans.date')} type="date" value={date} onChange={(e) => setDate(e.target.value)} className={input} />
          <Button type="submit">{t('patient.save')}</Button>
        </form>
      )}
    </Disclosure>
  )
}

function AddExpense({ onAdd }: { onAdd: (b: { category: ExpenseCategory; amount: number; spentOn: string; note: string }) => void }) {
  const { t } = useTranslation()
  const [category, setCategory] = useState<ExpenseCategory>('TEST')
  const [amount, setAmount] = useState('')
  const [date, setDate] = useState(localDate())
  const [note, setNote] = useState('')
  return (
    <Disclosure label={t('patient.plans.addExpense')}>
      {(close) => (
        <form className="grid gap-3 sm:grid-cols-2" onSubmit={(e: FormEvent) => { e.preventDefault(); const a = Number(amount); if (a > 0) { onAdd({ category, amount: a, spentOn: date, note: note.trim() }); setAmount(''); setNote(''); close() } }}>
          <Select id="exp-cat" label={t('patient.plans.category')} value={category} onChange={(e) => setCategory(e.target.value as ExpenseCategory)}>
            {CATS.map((c) => <option key={c} value={c}>{t(`patient.expense.${c}`)}</option>)}
          </Select>
          <div className="space-y-1.5">
            <label htmlFor="exp-amount" className="block text-sm font-medium text-slate-700">{t('patient.plans.amount')}</label>
            <input id="exp-amount" type="number" inputMode="numeric" min={1} value={amount} onChange={(e) => setAmount(e.target.value)} className={input} required />
          </div>
          <div className="space-y-1.5">
            <label htmlFor="exp-date" className="block text-sm font-medium text-slate-700">{t('patient.plans.date')}</label>
            <input id="exp-date" type="date" value={date} onChange={(e) => setDate(e.target.value)} className={input} />
          </div>
          <div className="space-y-1.5">
            <label htmlFor="exp-note" className="block text-sm font-medium text-slate-700">{t('patient.plans.note')}</label>
            <input id="exp-note" value={note} maxLength={200} onChange={(e) => setNote(e.target.value)} className={input} />
          </div>
          <Button type="submit" className="sm:col-span-2">{t('patient.save')}</Button>
        </form>
      )}
    </Disclosure>
  )
}

function AddReminder({ onAdd }: { onAdd: (title: string, remindAt: string) => void }) {
  const { t } = useTranslation()
  const [title, setTitle] = useState('')
  const [date, setDate] = useState(localDate())
  const [time, setTime] = useState('09:00')
  return (
    <Disclosure label={t('patient.plans.addReminder')}>
      {(close) => (
        <form className="grid gap-3 sm:grid-cols-[1fr_auto_auto_auto]" onSubmit={(e: FormEvent) => { e.preventDefault(); if (title.trim()) { onAdd(title.trim(), localDateTime(date, time)); setTitle(''); close() } }}>
          <input aria-label={t('patient.plans.reminderText')} placeholder={t('patient.plans.reminderText')} value={title} onChange={(e) => setTitle(e.target.value)} className={input} maxLength={160} required />
          <input aria-label={t('patient.plans.date')} type="date" value={date} onChange={(e) => setDate(e.target.value)} className={input} />
          <input aria-label={t('patient.plans.time')} type="time" value={time} onChange={(e) => setTime(e.target.value)} className={input} />
          <Button type="submit">{t('patient.save')}</Button>
        </form>
      )}
    </Disclosure>
  )
}

function ReviewCard({ estimateId }: { estimateId: number }) {
  const { t } = useTranslation()
  const [actual, setActual] = useState('')
  const [rating, setRating] = useState(0)
  const [comment, setComment] = useState('')
  const send = useMutation({
    mutationFn: () => api<Review>(`/estimates/${estimateId}/review`, { method: 'POST', body: { actualTotal: actual ? Number(actual) : undefined, rating, comment: comment.trim() || undefined } }),
  })
  const r = send.data
  return (
    <Section title={t('patient.review.title')} icon="star">
      {r ? (
        <p className="rounded-2xl bg-emerald-50 p-4 text-[15px] font-medium text-emerald-900">
          {r.withinRange ? t('patient.review.inside')
            : r.errorPct != null ? t(r.errorPct > 0 ? 'patient.review.above' : 'patient.review.below', { pct: Math.abs(Math.round(r.errorPct)) })
            : t('patient.review.thanks')}
        </p>
      ) : (
        <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); if (rating) send.mutate() }}>
          <p className="text-[15px] text-slate-600">{t('patient.review.text')}</p>
          <div className="space-y-1.5">
            <label htmlFor="rev-actual" className="block text-sm font-medium text-slate-700">{t('patient.review.actual')}</label>
            <input id="rev-actual" type="number" inputMode="numeric" min={1} value={actual} onChange={(e) => setActual(e.target.value)} className={input} />
          </div>
          <fieldset>
            <legend className="mb-1.5 text-sm font-medium text-slate-700">{t('patient.review.rating')}</legend>
            <div className="flex gap-1">
              {[1, 2, 3, 4, 5].map((n) => (
                <button key={n} type="button" aria-label={`${n}`} aria-pressed={rating === n} onClick={() => setRating(n)}
                  className={`flex h-11 w-11 items-center justify-center rounded-xl ${n <= rating ? 'text-accent' : 'text-slate-300'}`}>
                  <svg viewBox="0 0 24 24" className="h-7 w-7" fill="currentColor" aria-hidden="true"><path d="M12 3.5l2.6 5.3 5.9.9-4.3 4.1 1 5.8L12 16.8l-5.2 2.8 1-5.8-4.3-4.1 5.9-.9z" /></svg>
                </button>
              ))}
            </div>
          </fieldset>
          <div className="space-y-1.5">
            <label htmlFor="rev-comment" className="block text-sm font-medium text-slate-700">{t('patient.review.comment')}</label>
            <textarea id="rev-comment" maxLength={300} rows={2} value={comment} onChange={(e) => setComment(e.target.value)} className={`${input} py-2`} />
          </div>
          <Button type="submit" disabled={!rating} loading={send.isPending}>{t('patient.review.submit')}</Button>
          {send.isError && <ErrorState />}
        </form>
      )}
    </Section>
  )
}
