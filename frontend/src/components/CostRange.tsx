// Every estimate uses this. It always shows range + confidence + sources + "Indicative estimate".
import { useTranslation } from 'react-i18next'
import type { Confidence, Cost } from '../api/types'
import Money from './Money'

const LEVEL: Record<Confidence, number> = { LOW: 1, MEDIUM: 2, HIGH: 3 }

export default function CostRange({ cost }: { cost: Cost }) {
  const { t } = useTranslation()
  const level = LEVEL[cost.confidence]
  return (
    <div className="rounded-2xl bg-primary p-5 text-white shadow-sm">
      <p className="text-sm font-medium text-white/80">{t('cost.indicative')}</p>
      <p className="mt-1 text-[34px] font-bold leading-tight tracking-tight">
        <Money amount={cost.low} short /> – <Money amount={cost.high} short />
      </p>
      <p className="mt-1 text-sm text-white/85">
        {t('cost.mostLikely')}: <strong className="text-white"><Money amount={cost.mid} /></strong>
      </p>

      <div className="mt-4 flex flex-wrap items-center gap-x-3 gap-y-2 text-sm">
        <span className="flex items-center gap-2">
          {t('cost.confidence')}:
          <span className="flex gap-1" aria-hidden="true">
            {[1, 2, 3].map((i) => <span key={i} className={`h-2 w-5 rounded-full ${i <= level ? 'bg-accent' : 'bg-white/25'}`} />)}
          </span>
          <strong>{t(`cost.${cost.confidence}`)}</strong>
        </span>
        {cost.method === 'STATISTICAL' && <span className="rounded-full bg-white/15 px-2 py-0.5 text-xs">{t('cost.statistical')}</span>}
        {cost.method === 'ML' && <span className="rounded-full bg-white/15 px-2 py-0.5 text-xs">{t('cost.ml')}</span>}
      </div>

      <p className="mt-3 border-t border-white/20 pt-3 text-xs text-white/85">
        {t('cost.sources')}:{' '}
        {cost.sources.map((s, i) => (
          <span key={s.name}>
            {i > 0 && ', '}
            {s.url ? <a href={s.url} target="_blank" rel="noreferrer" className="underline">{s.name}</a> : s.name}
            {s.year ? ` (${s.year})` : ''}
          </span>
        ))}
      </p>
    </div>
  )
}
