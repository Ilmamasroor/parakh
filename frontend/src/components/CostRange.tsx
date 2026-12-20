// Every estimate uses this. It always shows range + confidence + sources + "Indicative estimate".
import { useTranslation } from 'react-i18next'
import type { Cost } from '../api/types'
import Money from './Money'

export default function CostRange({ cost }: { cost: Cost }) {
  const { t } = useTranslation()
  return (
    <div className="rounded-xl border-2 border-primary/40 bg-primary/5 p-4">
      <p className="text-2xl font-semibold">
        <Money amount={cost.low} short /> – <Money amount={cost.high} short />
      </p>
      <p className="mt-1 text-sm">
        {t('cost.confidence')}: <strong>{t(`cost.${cost.confidence}`)}</strong>
        {cost.method === 'STATISTICAL' && <span className="ml-2 rounded bg-slate-200 px-1.5 text-xs">{t('cost.statistical')}</span>}
      </p>
      <p className="mt-1 text-xs text-slate-600">
        {t('cost.sources')}: {cost.sources.map((s) => s.name).join(', ')}
      </p>
      <p className="mt-1 text-xs font-medium text-slate-600">{t('cost.indicative')}</p>
    </div>
  )
}
