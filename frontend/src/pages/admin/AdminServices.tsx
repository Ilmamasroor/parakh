import { useEffect, useState } from 'react'
import { api } from '../../api/client'
import { useTranslation } from 'react-i18next'

type Service = {
  id: number
  procedureCode: string
  roomCategory: string
  priceLow: number
  priceHigh: number
  available: boolean
  updatedAt: string
}

type FormData = {
  procedureCode: string
  roomCategory: string
  priceLow: string
  priceHigh: string
  available: boolean
}

const emptyForm: FormData = {
  procedureCode: '',
  roomCategory: 'NA',
  priceLow: '',
  priceHigh: '',
  available: true,
}

export default function AdminServices() {
  const { t } = useTranslation()
  const [services, setServices] = useState<Service[]>([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [formError, setFormError] = useState('')
  const [form, setForm] = useState<FormData>(emptyForm)
  const [editingId, setEditingId] = useState<number | null>(null)
  const [showForm, setShowForm] = useState(false)

  const loadServices = async () => {
    try {
      setError('')
      const data = await api<Service[]>('/admin/services')
      setServices(data)
    } catch {
      setError(t('adminServices.loadError'))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadServices()
  }, [])

  const openAddForm = () => {
    setEditingId(null)
    setForm(emptyForm)
    setFormError('')
    setShowForm(true)
  }

  const openEditForm = (service: Service) => {
    setEditingId(service.id)
    setForm({
      procedureCode: service.procedureCode,
      roomCategory: service.roomCategory,
      priceLow: String(service.priceLow),
      priceHigh: String(service.priceHigh),
      available: service.available,
    })
    setFormError('')
    setShowForm(true)
  }

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault()
    setFormError('')

    const low = Number(form.priceLow)
    const high = Number(form.priceHigh)

    if (!form.procedureCode.trim() || !form.priceLow || !form.priceHigh) {
      setFormError(t('adminServices.required'))
      return
    }

    if (!Number.isFinite(low) || !Number.isFinite(high) || low < 0 || high < 0) {
      setFormError(t('adminServices.validPrices'))
      return
    }

    if (high < low) {
      setFormError(t('adminServices.priceOrder'))
      return
    }

    const payload = {
      procedureCode: form.procedureCode.trim().toUpperCase(),
      roomCategory: form.roomCategory,
      priceLow: low,
      priceHigh: high,
      available: form.available,
    }

    try {
      setSaving(true)

      if (editingId !== null) {
        await api<Service>(`/admin/services/${editingId}`, {
          method: 'PUT',
          body: payload,
        })
      } else {
        await api<Service>('/admin/services', {
          method: 'POST',
          body: payload,
        })
      }

      setShowForm(false)
      setForm(emptyForm)
      setEditingId(null)
      await loadServices()
    } catch (err) {
      setFormError(err instanceof Error ? err.message : t('adminServices.saveError'))
    } finally {
      setSaving(false)
    }
  }

  const handleDelete = async (id: number) => {
    if (!window.confirm(t('adminServices.deleteConfirm'))) return

    try {
      setError('')
      await api<void>(`/admin/services/${id}`, { method: 'DELETE' })
      await loadServices()
    } catch {
      setError(t('adminServices.deleteError'))
    }
  }

  const toggleAvailability = async (service: Service) => {
    try {
      setError('')
      await api<Service>(`/admin/services/${service.id}`, {
        method: 'PUT',
        body: {
          procedureCode: service.procedureCode,
          roomCategory: service.roomCategory,
          priceLow: service.priceLow,
          priceHigh: service.priceHigh,
          available: !service.available,
        },
      })
      setServices(current => current.map(item => item.id === service.id ? { ...item, available: !service.available } : item))
    } catch (err) {
      setError(t('adminServices.updateError'))
    }
  }

  if (loading) {
    return <p className="p-6 text-slate-500">{t('adminServices.loading')}</p>
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <p className="text-sm font-medium text-primary">PARAKH ADMIN</p>
          <h1 className="mt-1 text-2xl font-bold">{t('adminServices.title')}</h1>
          <p className="mt-1 text-sm text-slate-500">
            {t('adminServices.description')}
          </p>
        </div>

        <button
          onClick={openAddForm}
          className="rounded-lg bg-primary px-5 py-3 text-sm font-semibold text-white hover:opacity-90"
        >
          + {t('adminServices.add')}
        </button>
      </div>

      {error && (
        <div role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-700">
          {error}
        </div>
      )}

      {showForm && (
        <section className="rounded-xl border bg-white p-5">
          <h2 className="mb-4 text-lg font-semibold">
            {editingId !== null ? t('adminServices.edit') : t('adminServices.addNew')}
          </h2>

          <form onSubmit={handleSave} className="space-y-4">
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <label className="space-y-1 text-sm font-medium">
                {t('adminServices.procedure')} *
                <input
                  value={form.procedureCode}
                  onChange={(e) => setForm({ ...form, procedureCode: e.target.value })}
                  placeholder="e.g. MRI_KNEE"
                  className="w-full rounded-lg border p-3 font-normal"
                  required
                />
              </label>

              <label className="space-y-1 text-sm font-medium">
                {t('adminServices.room')} *
                <select
                  value={form.roomCategory}
                  onChange={(e) => setForm({ ...form, roomCategory: e.target.value })}
                  className="w-full rounded-lg border bg-white p-3 font-normal"
                >
                  <option value="NA">{t('adminServices.notApplicable')}</option>
                  <option value="GENERAL">{t('adminServices.general')}</option>
                  <option value="SEMI_PRIVATE">{t('adminServices.semiPrivate')}</option>
                  <option value="PRIVATE">{t('adminServices.private')}</option>
                </select>
              </label>

              <label className="space-y-1 text-sm font-medium">
                Minimum Price (₹) *
                <input
                  type="number"
                  min="0"
                  value={form.priceLow}
                  onChange={(e) => setForm({ ...form, priceLow: e.target.value })}
                  placeholder="6000"
                  className="w-full rounded-lg border p-3 font-normal"
                  required
                />
              </label>

              <label className="space-y-1 text-sm font-medium">
                Maximum Price (₹) *
                <input
                  type="number"
                  min="0"
                  value={form.priceHigh}
                  onChange={(e) => setForm({ ...form, priceHigh: e.target.value })}
                  placeholder="7500"
                  className="w-full rounded-lg border p-3 font-normal"
                  required
                />
              </label>
            </div>

            <label className="flex items-center gap-3 text-sm">
              <input
                type="checkbox"
                checked={form.available}
                onChange={(e) => setForm({ ...form, available: e.target.checked })}
                className="h-4 w-4 accent-teal-700"
              />
              {t('adminServices.availableNow')}
            </label>

            {formError && (
              <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-700">
                {formError}
              </p>
            )}

            <div className="flex flex-wrap gap-3">
              <button
                type="submit"
                disabled={saving}
                className="rounded-lg bg-primary px-5 py-3 text-sm font-semibold text-white disabled:opacity-60"
              >
                {saving ? t('adminServices.saving') : editingId !== null ? t('adminServices.saveChanges') : t('adminServices.add')}
              </button>
              <button
                type="button"
                onClick={() => setShowForm(false)}
                className="rounded-lg border px-5 py-3 text-sm font-semibold"
              >
                {t('adminServices.cancel')}
              </button>
            </div>
          </form>
        </section>
      )}

      <section className="overflow-hidden rounded-xl border bg-white">
        <div className="border-b p-5">
          <h2 className="font-semibold">{t('adminServices.list')}</h2>
          <p className="mt-1 text-sm text-slate-500">
            {t('adminServices.registered', { count: services.length })}
          </p>
        </div>

        {services.length === 0 ? (
          <p className="p-8 text-center text-sm text-slate-500">
            {t('adminServices.empty')}
          </p>
        ) : (
          <div className="overflow-x-auto" tabIndex={0} role="region" aria-label="Services table" >
            <table className="w-full min-w-[760px] text-left text-sm">
              <thead className="bg-slate-50 text-slate-600">
                <tr>
                  <th className="p-4 font-medium">{t('adminServices.procedure')}</th>
                  <th className="p-4 font-medium">{t('adminServices.room')}</th>
                  <th className="p-4 font-medium">{t('adminServices.priceRange')}</th>
                  <th className="p-4 font-medium">{t('adminServices.availability')}</th>
                  <th className="p-4 font-medium">{t('adminServices.actions')}</th>
                </tr>
              </thead>
              <tbody className="divide-y">
                {services.map((service) => (
                  <tr key={service.id}>
                    <td className="p-4 font-semibold">{service.procedureCode}</td>
                    <td className="p-4">{service.roomCategory === "NA" ? t("adminServices.notApplicable") : service.roomCategory}</td>
                    <td className="p-4 whitespace-nowrap">
                      ₹{service.priceLow.toLocaleString('en-IN')} – ₹{service.priceHigh.toLocaleString('en-IN')}
                    </td>
                    <td className="p-4">
                      <button type="button"
                        onClick={() => { toggleAvailability(service) }}
                        className={`rounded-full px-3 py-2 text-xs font-semibold ${
                          service.available
                            ? 'bg-green-100 text-green-700'
                            : 'bg-slate-100 text-slate-600'
                        }`}
                      >
                        {service.available ? t('adminServices.available') : t('adminServices.unavailable')}
                      </button>
                    </td>
                    <td className="p-4">
                      <div className="flex gap-2">
                        <button
                          onClick={() => openEditForm(service)}
                          className="rounded-lg border px-3 py-2 text-xs font-semibold hover:bg-slate-50"
                        >
                          {t('adminServices.editAction')}
                        </button>
                        <button
                          onClick={() => handleDelete(service.id)}
                          className="rounded-lg border border-red-200 px-3 py-2 text-xs font-semibold text-red-600 hover:bg-red-50"
                        >
                          {t('adminServices.delete')}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  )
}







