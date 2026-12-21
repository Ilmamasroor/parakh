import { useEffect, useState } from 'react'
import { api } from '../../api/client'
import { useTranslation } from 'react-i18next'

type Specialty = {
  code: string
  nameEn: string
  nameHi: string
}

type FacilityForm = {
  name: string
  type: string
  category: string
  city: string
  address: string
  lat: number
  lng: number
  phone: string
  specialties: string[]
  pmjayEmpanelled: boolean
  hasEmergency: boolean
}

const initialForm: FacilityForm = {
  name: '',
  type: 'HOSPITAL',
  category: 'GOVT',
  city: '',
  address: '',
  lat: 0,
  lng: 0,
  phone: '',
  specialties: [],
  pmjayEmpanelled: false,
  hasEmergency: false,
}

export default function AdminFacility() {
  const { t, i18n } = useTranslation()
  const [form, setForm] = useState<FacilityForm>(initialForm)
  const [specialties, setSpecialties] = useState<Specialty[]>([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')

  useEffect(() => {
    const loadData = async () => {
      try {
        setError('')
        const [facility, specialtyData] = await Promise.all([
          api<any>('/admin/facility'),
          api<Specialty[]>('/specialties'),
        ])

        setForm({
          name: facility.name ?? '',
          type: facility.type ?? 'HOSPITAL',
          category: facility.category ?? 'GOVT',
          city: facility.city ?? '',
          address: facility.address ?? '',
          lat: Number(facility.lat ?? 0),
          lng: Number(facility.lng ?? 0),
          phone: facility.phone ?? '',
          specialties: facility.specialties ?? [],
          pmjayEmpanelled: facility.pmjayEmpanelled ?? false,
          hasEmergency: facility.hasEmergency ?? false,
        })

        setSpecialties(specialtyData)
      } catch {
        setError(t('adminFacility.loadError'))
      } finally {
        setLoading(false)
      }
    }

    loadData()
  }, [])

  const updateField = <K extends keyof FacilityForm>(
    field: K,
    value: FacilityForm[K],
  ) => {
    setForm(current => ({ ...current, [field]: value }))
  }

  const toggleSpecialty = (code: string) => {
    setForm(current => ({
      ...current,
      specialties: current.specialties.includes(code)
        ? current.specialties.filter(item => item !== code)
        : [...current.specialties, code],
    }))
  }

  const handleSave = async (event: React.FormEvent) => {
    event.preventDefault()
    setError('')
    setSuccess('')

    if (!form.name.trim() || !form.city.trim()) {
      setError(t('adminFacility.required'))
      return
    }

    try {
      setSaving(true)

      await api('/admin/facility', {
        method: 'PUT',
        body: {
          ...form,
          name: form.name.trim(),
          city: form.city.trim(),
          address: form.address.trim(),
          phone: form.phone.trim() || null,
        },
      })

      setSuccess(t('adminFacility.success'))
    } catch (err) {
      setError(err instanceof Error ? err.message : t('adminFacility.saveError'))
    } finally {
      setSaving(false)
    }
  }

  if (loading) {
    return <p className="p-6 text-slate-500">{t('adminFacility.loading')}</p>
  }

  return (
    <div className="space-y-6">
      <div>
        <p className="text-sm font-medium text-primary">PARAKH ADMIN</p>
        <h1 className="mt-1 text-2xl font-bold">{t('adminFacility.title')}</h1>
        <p className="mt-1 text-sm text-slate-500">
          {t('adminFacility.description')}
        </p>
      </div>

      {error && (
        <div role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-700">
          {error}
        </div>
      )}

      {success && (
        <div role="status" className="rounded-xl bg-green-50 p-4 text-sm text-green-700">
          {success}
        </div>
      )}

      <form onSubmit={handleSave} className="space-y-6">
        <section className="space-y-4 rounded-xl border bg-white p-5">
          <div>
            <h2 className="text-lg font-semibold">{t('adminFacility.information')}</h2>
            <p className="mt-1 text-sm text-slate-500">
              {t('adminFacility.basicDetails')}
            </p>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <label className="space-y-1 text-sm font-medium">
              {t('adminFacility.name')} *
              <input
                value={form.name}
                onChange={e => updateField('name', e.target.value)}
                className="w-full rounded-lg border p-3 font-normal"
                required
              />
            </label>

            <label className="space-y-1 text-sm font-medium">
              {t('adminFacility.city')} *
              <input
                value={form.city}
                onChange={e => updateField('city', e.target.value)}
                className="w-full rounded-lg border p-3 font-normal"
                required
              />
            </label>

            <label className="space-y-1 text-sm font-medium">
              {t('adminFacility.type')}
              <select
                value={form.type}
                onChange={e => updateField('type', e.target.value)}
                className="w-full rounded-lg border bg-white p-3 font-normal"
              >
                <option value="HOSPITAL">{t('adminFacility.hospital')}</option>
                <option value="CLINIC">{t('adminFacility.clinic')}</option>
                <option value="DIAGNOSTIC">{t('adminFacility.diagnostic')}</option>
              </select>
            </label>

            <label className="space-y-1 text-sm font-medium">
              {t('adminFacility.category')}
              <select
                value={form.category}
                onChange={e => updateField('category', e.target.value)}
                className="w-full rounded-lg border bg-white p-3 font-normal"
              >
                <option value="GOVT">{t('adminFacility.government')}</option>
                <option value="TRUST">{t('adminFacility.trust')}</option>
                <option value="PRIVATE_STANDARD">{t('adminFacility.privateStandard')}</option>
                <option value="PRIVATE_PREMIUM">{t('adminFacility.privatePremium')}</option>
              </select>
            </label>

            <label className="space-y-1 text-sm font-medium sm:col-span-2">
              {t('adminFacility.address')}
              <textarea
                value={form.address}
                onChange={e => updateField('address', e.target.value)}
                rows={2}
                className="w-full rounded-lg border p-3 font-normal"
              />
            </label>

            <label className="space-y-1 text-sm font-medium">
              {t('adminFacility.phone')}
              <input
                type="tel"
                value={form.phone}
                onChange={e => updateField('phone', e.target.value)}
                className="w-full rounded-lg border p-3 font-normal"
              />
            </label>
          </div>
        </section>

        <section className="space-y-4 rounded-xl border bg-white p-5">
          <div>
            <h2 className="text-lg font-semibold">{t('adminFacility.specialties')}</h2>
            <p className="mt-1 text-sm text-slate-500">
              {t('adminFacility.selectSpecialties')}
            </p>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {specialties.map(specialty => (
              <label
                key={specialty.code}
                className="flex cursor-pointer items-center gap-3 rounded-lg border p-3 text-sm hover:bg-slate-50"
              >
                <input
                  type="checkbox"
                  checked={form.specialties.includes(specialty.code)}
                  onChange={() => toggleSpecialty(specialty.code)}
                  className="h-4 w-4 accent-teal-700"
                />
                <span>
                  <span className="block font-medium">{i18n.language.startsWith('hi') ? specialty.nameHi : specialty.nameEn}</span>
                  <span className="text-xs text-slate-500">{specialty.code}</span>
                </span>
              </label>
            ))}
          </div>
        </section>

        <section className="space-y-4 rounded-xl border bg-white p-5">
          <div>
            <h2 className="text-lg font-semibold">{t('adminFacility.availability')}</h2>
            <p className="mt-1 text-sm text-slate-500">
              {t('adminFacility.availabilityDescription')}
            </p>
          </div>

          <label className="flex items-center justify-between gap-4 rounded-lg border p-4">
            <span>
              <span className="block text-sm font-semibold">{t('adminFacility.pmjay')}</span>
              <span className="text-xs text-slate-500">
                {t('adminFacility.pmjayDescription')}
              </span>
            </span>
            <input
              type="checkbox"
              checked={form.pmjayEmpanelled}
              onChange={e => updateField('pmjayEmpanelled', e.target.checked)}
              className="h-5 w-5 accent-teal-700"
            />
          </label>

          <label className="flex items-center justify-between gap-4 rounded-lg border p-4">
            <span>
              <span className="block text-sm font-semibold">{t('adminFacility.emergency')}</span>
              <span className="text-xs text-slate-500">
                {t('adminFacility.emergencyDescription')}
              </span>
            </span>
            <input
              type="checkbox"
              checked={form.hasEmergency}
              onChange={e => updateField('hasEmergency', e.target.checked)}
              className="h-5 w-5 accent-teal-700"
            />
          </label>
        </section>

        <div className="flex justify-end">
          <button
            type="submit"
            disabled={saving}
            className="rounded-lg bg-primary px-6 py-3 text-sm font-semibold text-white hover:opacity-90 disabled:opacity-60"
          >
            {saving ? t('adminFacility.saving') : t('adminFacility.save')}
          </button>
        </div>
      </form>
    </div>
  )
}
