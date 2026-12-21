// Owner: Muneeba. List of treatment plans with budget vs spent.
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api } from '../../api/client'
import type { Plan } from '../../api/types'
import Icon from '../../components/Icon'
import { EmptyState, ErrorState, Loading, LoginNeeded, PageTitle } from '../../components/ui'
import { BudgetBar } from '../../components/BudgetBar'
import { asList, isLoggedIn } from '../../lib/patient'

export default function Plans() {
  const { t } = useTranslation()
  const logged = isLoggedIn()
  const q = useQuery({
    queryKey: ['plans'], enabled: logged,
    queryFn: () => api<Plan[] | { items: Plan[] }>('/plans').then(asList),
  })

  return (
    <div>
      <PageTitle title={t('patient.plans.title')} subtitle={t('patient.plans.subtitle')} />
      {!logged ? <LoginNeeded text={t('patient.plans.loginText')} />
        : q.isLoading ? <Loading />
        : q.isError ? <ErrorState onRetry={() => q.refetch()} />
        : !q.data?.length ? (
          <EmptyState icon="plan" title={t('patient.plans.emptyTitle')} text={t('patient.plans.emptyText')}
            action={<Link to="/estimate" className="inline-flex min-h-11 items-center rounded-xl bg-primary px-5 font-semibold text-white">{t('patient.plans.start')}</Link>} />
        ) : (
          <ul className="space-y-3">
            {q.data.map((p) => (
              <li key={p.id}>
                <Link to={`/plans/${p.id}`} className="block rounded-3xl bg-white p-5 shadow-sm ring-1 ring-slate-200 hover:ring-primary">
                  <div className="flex items-center justify-between gap-3">
                    <h2 className="min-w-0 text-lg font-semibold">{p.title}</h2>
                    <Icon name="arrow" className="h-5 w-5 flex-none text-slate-400" />
                  </div>
                  <BudgetBar budget={p.budget} spent={Number(p.spent) || 0} className="mt-3" />
                </Link>
              </li>
            ))}
          </ul>
        )}
    </div>
  )
}
