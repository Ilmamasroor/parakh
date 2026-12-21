import { useTranslation } from 'react-i18next'
import Money from './Money'

/** Budget vs spent. Turns amber when spending passes the budget. */
export function BudgetBar({ budget, spent, className = '' }: { budget: number | null; spent: number; className?: string }) {
  const { t } = useTranslation()
  const b = budget ?? 0
  const pct = b > 0 ? Math.min(100, (spent / b) * 100) : 0
  const over = b > 0 && spent > b
  return (
    <div className={className}>
      <div className="flex justify-between gap-3 text-sm">
        <span>{t('patient.plans.spent')} <strong><Money amount={spent} /></strong></span>
        <span className="text-slate-600">{t('patient.plans.budget')} {b > 0 ? <Money amount={b} /> : '—'}</span>
      </div>
      <div className="mt-1.5 h-3 rounded-full bg-slate-100" role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(pct)}>
        <div className={`h-3 rounded-full ${over ? 'bg-accent' : 'bg-primary'}`} style={{ width: `${pct}%` }} />
      </div>
      {over && <p className="mt-1 text-sm font-medium text-amber-700">{t('patient.plans.over', { amount: new Intl.NumberFormat('en-IN').format(spent - b) })}</p>}
    </div>
  )
}
