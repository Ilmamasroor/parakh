// Owner: Muneeba. Starter: shows the CostRange + itemised lines from POST /estimates (mock).
// Still to build: input form, true-cost panel, track record line, "Make my plan".
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api } from '../../api/client'
import type { Estimate as EstimateT } from '../../api/types'
import CostRange from '../../components/CostRange'
import Money from '../../components/Money'

export default function Estimate() {
  const { t } = useTranslation()
  const q = useQuery({
    queryKey: ['estimate', 'KNEE_REPLACEMENT'],
    queryFn: () => api<EstimateT>('/estimates', { method: 'POST', body: { procedureCode: 'KNEE_REPLACEMENT', city: 'Bhopal', hospitalCategory: 'PRIVATE_STANDARD', roomCategory: 'SEMI_PRIVATE', stayDays: 5 } }),
  })
  if (q.isLoading) return <p>{t('common.loading')}</p>
  if (q.isError || !q.data) return <p className="text-danger">{t('common.error')}</p>
  return (
    <div className="space-y-4">
      <h1 className="text-xl font-semibold">{q.data.procedure.name}</h1>
      <CostRange cost={q.data.cost} />
      <ul className="divide-y rounded-xl border bg-white">
        {q.data.items.map((i) => (
          <li key={i.name} className="flex justify-between p-3 text-sm">
            <span>{i.name}</span>
            <span><Money amount={i.low} short /> – <Money amount={i.high} short /></span>
          </li>
        ))}
      </ul>
    </div>
  )
}
