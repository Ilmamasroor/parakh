// Small building blocks for patient screens. Uses the design-system colours from index.css.
import type { ReactNode, SelectHTMLAttributes } from 'react'
import { Link } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import Icon, { type IconName } from './Icon'

export function PageTitle({ title, subtitle, action }: { title: string; subtitle?: string; action?: ReactNode }) {
  return (
    <div className="mb-5 flex items-end justify-between gap-3">
      <div className="min-w-0">
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">{title}</h1>
        {subtitle && <p className="mt-1 text-[15px] text-slate-600">{subtitle}</p>}
      </div>
      {action}
    </div>
  )
}

type SelectProps = SelectHTMLAttributes<HTMLSelectElement> & { label: string; id: string; children: ReactNode }

export function Select({ label, id, children, className = '', ...props }: SelectProps) {
  return (
    <div className="w-full space-y-1.5">
      <label htmlFor={id} className="block text-sm font-medium text-slate-700">{label}</label>
      <select id={id} className={`min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-base outline-none focus:border-primary focus:ring-2 focus:ring-primary/20 ${className}`} {...props}>
        {children}
      </select>
    </div>
  )
}

/** Big tappable choice chips, used instead of a dropdown when there are 2–4 options. */
export function Segmented<T extends string>({ label, value, options, onChange }: {
  label: string; value: T; options: { value: T; label: string }[]; onChange: (v: T) => void
}) {
  return (
    <fieldset className="space-y-1.5">
      <legend className="mb-1.5 text-sm font-medium text-slate-700">{label}</legend>
      <div className="flex flex-wrap gap-2">
        {options.map((o) => (
          <button key={o.value} type="button" aria-pressed={value === o.value} onClick={() => onChange(o.value)}
            className={`rounded-full border px-4 text-sm font-medium transition-colors ${value === o.value ? 'border-primary bg-primary text-white' : 'border-slate-300 bg-white text-slate-700 hover:border-primary'}`}>
            {o.label}
          </button>
        ))}
      </div>
    </fieldset>
  )
}

export function Loading({ lines = 3 }: { lines?: number }) {
  const { t } = useTranslation()
  return (
    <div role="status" aria-label={t('common.loading')} className="space-y-3">
      {Array.from({ length: lines }, (_, i) => (
        <div key={i} className="h-16 animate-pulse rounded-2xl bg-slate-200/70 motion-reduce:animate-none" />
      ))}
    </div>
  )
}

export function ErrorState({ onRetry, message }: { onRetry?: () => void; message?: string }) {
  const { t } = useTranslation()
  return (
    <div role="alert" className="rounded-2xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
      <p>{message ?? t('common.error')}</p>
      {onRetry && <button onClick={onRetry} className="mt-2 font-semibold underline">{t('patient.retry')}</button>}
    </div>
  )
}

export function EmptyState({ icon, title, text, action }: { icon: IconName; title: string; text?: string; action?: ReactNode }) {
  return (
    <div className="rounded-2xl border border-dashed border-slate-300 bg-white px-5 py-8 text-center">
      <span className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-primary/10 text-primary">
        <Icon name={icon} className="h-6 w-6" />
      </span>
      <h2 className="mt-3 text-lg font-semibold">{title}</h2>
      {text && <p className="mx-auto mt-1 max-w-sm text-[15px] text-slate-600">{text}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  )
}

/** Shown on screens that need an account (plans, profile). */
export function LoginNeeded({ text }: { text: string }) {
  const { t } = useTranslation()
  return (
    <EmptyState icon="user" title={t('patient.loginTitle')} text={text}
      action={<Link to="/login" className="inline-flex min-h-11 items-center rounded-xl bg-primary px-5 font-semibold text-white">{t('auth.login')}</Link>} />
  )
}

export function SampleTag() {
  const { t } = useTranslation()
  return <span className="rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-600">{t('common.sampleData')}</span>
}
