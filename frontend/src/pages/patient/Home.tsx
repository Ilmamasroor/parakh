// Owner: Muneeba. Starter: tiles + "For you" from GET /home/recommendations.
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api } from '../../api/client'
import type { Facility } from '../../api/types'

interface Recs { nearby: Facility[]; pmjayFriendly: Facility[]; continuePlan: { planId: number; nextStep: string } | null }

export default function Home() {
  const { t } = useTranslation()
  const recs = useQuery({ queryKey: ['home-recs'], queryFn: () => api<Recs>('/home/recommendations') })
  const tiles = [['/discover', 'nav.discover'], ['/estimate', 'nav.estimate'], ['/bill-check', 'nav.billCheck'], ['/plans', 'nav.plans']] as const
  return (
    <div className="space-y-4">
      <Link to="/assistant" className="block rounded-xl border bg-white px-4 py-3 text-slate-500">{t('home.search')}</Link>
      <div className="grid grid-cols-2 gap-3">
        {tiles.map(([to, key]) => (
          <Link key={to} to={to} className="flex h-20 items-center justify-center rounded-xl border bg-white font-medium">{t(key)}</Link>
        ))}
      </div>
      <section>
        <h2 className="font-semibold">{t('home.forYou')}</h2>
        {recs.isLoading && <p className="text-sm text-slate-500">{t('common.loading')}</p>}
        {recs.isError && <p className="text-sm text-danger">{t('common.error')}</p>}
        {recs.data?.continuePlan && (
          <Link to={`/plans/${recs.data.continuePlan.planId}`} className="mt-2 block rounded-xl border bg-white p-3">{recs.data.continuePlan.nextStep}</Link>
        )}
        <ul className="mt-2 space-y-2">
          {recs.data?.nearby.map((f) => (
            <li key={f.id}><Link to={`/facility/${f.id}`} className="block rounded-xl border bg-white p-3">{f.name} · {f.distanceKm} km</Link></li>
          ))}
        </ul>
      </section>
    </div>
  )
}
