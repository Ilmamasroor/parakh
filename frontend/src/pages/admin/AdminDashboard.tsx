import { useEffect, useState } from 'react'
import { api } from '../../api/client'
import { useTranslation } from 'react-i18next'

type Service = {
  procedureCode: string
  roomCategory: string
  priceLow: number
  priceHigh: number
  available: boolean
  updatedAt: string
}

type Audit = {
  chainValid: boolean
  items: {
    id: number
    action: string
    entity: string
    by: string
    at: string
  }[]
}

export default function AdminDashboard() {
  const { t } = useTranslation()
  const [services, setServices] = useState<Service[]>([])
  const [audit, setAudit] = useState<Audit | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    Promise.all([
      api<Service[]>('/admin/services'),
      api<Audit>('/admin/audit?verify=true'),
    ])
      .then(([serviceData, auditData]) => {
        setServices(serviceData)
        setAudit(auditData)
      })
      .catch(() => setError(t('adminDashboard.error')))
      .finally(() => setLoading(false))
  }, [])

  const available = services.filter((s) => s.available).length
  const lastUpdate = services
    .map((s) => s.updatedAt)
    .sort()
    .at(-1)

  const formatDate = (date?: string) =>
    date ? new Date(date).toLocaleString('en-IN') : t('adminDashboard.noUpdates')

  if (loading) return <p className="p-6 text-slate-500">{t('adminDashboard.loading')}</p>
  if (error) return <p role="alert" className="rounded-xl bg-red-50 p-4 text-red-700">{error}</p>

  return (
    <div className="space-y-6">
      <div>
        <p className="text-sm font-medium text-primary">PARAKH ADMIN</p>
        <h1 className="mt-1 text-2xl font-bold">{t('adminDashboard.title')}</h1>
        <p className="mt-1 text-sm text-slate-500">{t('adminDashboard.description')}</p>
      </div>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <div className="rounded-xl border bg-white p-5">
          <p className="text-sm text-slate-500">{t('adminDashboard.total')}</p>
          <p className="mt-2 text-3xl font-bold">{services.length}</p>
        </div>
        <div className="rounded-xl border bg-white p-5">
          <p className="text-sm text-slate-500">{t('adminDashboard.available')}</p>
          <p className="mt-2 text-3xl font-bold text-primary">{available}</p>
        </div>
        <div className="rounded-xl border bg-white p-5">
          <p className="text-sm text-slate-500">{t('adminDashboard.unavailable')}</p>
          <p className="mt-2 text-3xl font-bold text-amber-600">{services.length - available}</p>
        </div>
      </div>

      <section className="rounded-xl border bg-white p-5">
        <h2 className="font-semibold">{t('adminDashboard.lastUpdate')}</h2>
        <p className="mt-2 text-sm text-slate-600">{formatDate(lastUpdate)}</p>
      </section>

      <section className="rounded-xl border bg-white p-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="font-semibold">{t('adminDashboard.audit')}</h2>
          <span className={`rounded-full px-3 py-1 text-xs font-semibold ${audit?.chainValid ? 'bg-green-100 text-green-700' : 'bg-red-100 text-red-700'}`}>
            {audit?.chainValid ? t('adminDashboard.chainValid') : t('adminDashboard.chainInvalid')}
          </span>
        </div>

        {audit?.items.length ? (
          <div className="mt-4 space-y-3">
            {audit.items.map((item) => (
              <div key={item.id} className="border-t pt-3 text-sm">
                <p className="font-medium">{item.action} · {item.entity}</p>
                <p className="mt-1 text-slate-500">{item.by} · {formatDate(item.at)}</p>
              </div>
            ))}
          </div>
        ) : (
          <p className="mt-3 text-sm text-slate-500">{t('adminDashboard.noActivity')}</p>
        )}
      </section>
    </div>
  )
}

