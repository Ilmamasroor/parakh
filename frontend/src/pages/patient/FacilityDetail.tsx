import { Link, useParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api, ApiError } from '../../api/client'
import type { Doctor, Facility } from '../../api/types'
import Money from '../../components/Money'

interface FacilityDetailData extends Facility {
  address?: string | null
  phone?: string | null
  doctors?: Doctor[]
}

interface FacilityServiceItem {
  procedureCode: string | null
  name: string
  roomCategory: string
  priceLow: number
  priceHigh: number
  available: boolean
  synthetic: boolean
}

function parseFacilityId(raw: string | undefined): number | null {
  if (!raw || !/^\d+$/.test(raw)) return null
  const id = Number(raw)
  return Number.isSafeInteger(id) && id > 0 ? id : null
}

function getErrorMessage(error: unknown, fallback: string): string {
  if (error instanceof ApiError && error.message) return error.message
  return fallback
}

export default function FacilityDetail() {
  const { id } = useParams<{ id: string }>()
  const { t } = useTranslation()
  const facilityId = parseFacilityId(id)

  const facilityQuery = useQuery({
    queryKey: ['facility-detail', facilityId],
    queryFn: () => api<FacilityDetailData>(`/facilities/${facilityId}`),
    enabled: facilityId !== null,
  })

  const servicesQuery = useQuery({
    queryKey: ['facility-services', facilityId],
    queryFn: () => api<FacilityServiceItem[]>(`/facilities/${facilityId}/services`),
    enabled: facilityId !== null,
  })

  const doctorsQuery = useQuery({
    queryKey: ['facility-doctors', facilityId],
    queryFn: () => api<{ items: Doctor[] }>(`/doctors?facilityId=${facilityId}`),
    enabled: facilityId !== null,
  })

  if (facilityId === null) {
    return (
      <div className="space-y-4">
        <div role="alert" className="rounded-xl border border-danger/30 bg-red-50 p-4 text-sm text-danger">
          <p>{t('facility.invalidId')}</p>
        </div>
        <Link
          to="/discover"
          className="inline-flex items-center rounded-lg border border-slate-300 bg-white px-4 text-sm font-medium text-slate-700 hover:bg-slate-50"
        >
          {t('facility.backToDiscover')}
        </Link>
      </div>
    )
  }

  const facility = facilityQuery.data
  const services = servicesQuery.data ?? []
  const doctors = doctorsQuery.data?.items ?? []

  return (
    <div className="space-y-4">
      <Link
        to="/discover"
        className="inline-flex items-center text-sm font-medium text-primary underline"
      >
        ← {t('facility.backToDiscover')}
      </Link>

      {/* Facility Overview */}
      {facilityQuery.isLoading && (
        <section className="space-y-2 rounded-xl border bg-white p-4" aria-live="polite">
          <p className="text-sm text-slate-500">{t('facility.loadingFacility')}</p>
          <div className="h-6 w-2/3 animate-pulse rounded bg-slate-200" />
          <div className="h-4 w-1/2 animate-pulse rounded bg-slate-100" />
        </section>
      )}

      {facilityQuery.isError && (
        <section role="alert" className="rounded-xl border border-danger/30 bg-red-50 p-4 text-sm text-danger">
          <p>
            {facilityQuery.error instanceof ApiError && facilityQuery.error.status === 404
              ? t('facility.notFound')
              : getErrorMessage(facilityQuery.error, t('facility.errorFacility'))}
          </p>
          <button
            type="button"
            onClick={() => facilityQuery.refetch()}
            className="mt-2 inline-flex items-center rounded-lg border border-danger bg-white px-4 text-xs font-semibold text-danger hover:bg-red-50"
          >
            {t('facility.retry')}
          </button>
        </section>
      )}

      {facility && (
        <section className="space-y-3 rounded-xl border bg-white p-4">
          <div className="flex flex-wrap items-start justify-between gap-2">
            <div className="space-y-1">
              <h1 className="text-xl font-semibold text-slate-900">{facility.name}</h1>
              <p className="text-sm text-slate-600">
                {t(`facility.categories.${facility.category}`, { defaultValue: facility.category })}
                {facility.city ? ` · ${facility.city}` : ''}
              </p>
            </div>
            {typeof facility.rating === 'number' && Number.isFinite(facility.rating) && (
              <span className="rounded-md bg-amber-50 px-2 py-1 text-xs font-semibold text-amber-800">
                ★ {facility.rating.toFixed(1)}
              </span>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {facility.pmjayEmpanelled && (
              <span className="rounded-md bg-primary/10 px-2.5 py-1 text-xs font-medium text-primary">
                {t('facility.pmjay')}
                {facility.pmjaySynthetic ? ` · ${t('facility.synthetic')}` : ''}
              </span>
            )}
            {facility.hasEmergency && (
              <span className="rounded-md bg-danger/10 px-2.5 py-1 text-xs font-medium text-danger">
                {t('facility.emergency')}
              </span>
            )}
          </div>

          {(facility.address || facility.phone) && (
            <div className="space-y-1 border-t pt-3 text-xs text-slate-600">
              {facility.address && (
                <p>
                  <span className="font-medium text-slate-700">{t('facility.address')}:</span> {facility.address}
                </p>
              )}
              {facility.phone && (
                <p>
                  <span className="font-medium text-slate-700">{t('facility.phone')}:</span>{' '}
                  <a href={`tel:${facility.phone}`} className="inline underline text-primary">
                    {facility.phone}
                  </a>
                </p>
              )}
            </div>
          )}

          {facility.specialties?.length > 0 && (
            <div className="flex flex-wrap gap-1.5 pt-1">
              {facility.specialties.map((code) => (
                <span key={code} className="rounded-md bg-slate-100 px-2 py-0.5 text-xs text-slate-700">
                  {code}
                </span>
              ))}
            </div>
          )}
        </section>
      )}

      {/* Services Table */}
      <section className="space-y-3 rounded-xl border bg-white p-4">
        <h2 className="text-lg font-semibold text-slate-900">{t('facility.servicesTitle')}</h2>

        {servicesQuery.isLoading && (
          <div className="space-y-2" aria-live="polite">
            <p className="text-sm text-slate-500">{t('facility.loadingServices')}</p>
            <div className="h-24 animate-pulse rounded-lg bg-slate-100" />
          </div>
        )}

        {servicesQuery.isError && (
          <div role="alert" className="rounded-lg border border-danger/30 bg-red-50 p-3 text-sm text-danger">
            <p>{getErrorMessage(servicesQuery.error, t('facility.errorServices'))}</p>
            <button
              type="button"
              onClick={() => servicesQuery.refetch()}
              className="mt-2 inline-flex items-center rounded-lg border border-danger bg-white px-4 text-xs font-semibold text-danger hover:bg-red-50"
            >
              {t('facility.retry')}
            </button>
          </div>
        )}

        {!servicesQuery.isLoading && !servicesQuery.isError && services.length === 0 && (
          <p className="text-sm text-slate-600">{t('facility.noServices')}</p>
        )}

        {!servicesQuery.isLoading && !servicesQuery.isError && services.length > 0 && (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[540px] border-collapse text-left text-sm">
              <thead>
                <tr className="border-b text-xs font-semibold text-slate-600">
                  <th className="py-2 pr-3">{t('facility.serviceColumn')}</th>
                  <th className="py-2 pr-3">{t('facility.roomColumn')}</th>
                  <th className="py-2 pr-3">{t('facility.priceRangeColumn')}</th>
                  <th className="py-2 text-right">{t('facility.actionColumn')}</th>
                </tr>
              </thead>
              <tbody className="divide-y">
                {services.map((service, index) => {
                  const procCode = service.procedureCode?.trim() ?? ''
                  const hasValidProc = procCode.length > 0
                  const estimateHref = hasValidProc
                    ? `/estimate?facilityId=${encodeURIComponent(String(facilityId))}&procedure=${encodeURIComponent(procCode)}`
                    : null

                  return (
                    <tr key={`${procCode || service.name}-${service.roomCategory}-${index}`} className="align-middle">
                      <td className="py-3 pr-3">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <span className="font-medium text-slate-900">{service.name}</span>
                          {service.synthetic && (
                            <span className="rounded bg-amber-50 px-1.5 py-0.5 text-[11px] font-medium text-amber-800 border border-amber-200">
                              {t('facility.synthetic')}
                            </span>
                          )}
                          {!service.available && (
                            <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[11px] font-medium text-slate-600">
                              {t('facility.unavailable')}
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="py-3 pr-3 text-slate-600">
                        {t(`facility.rooms.${service.roomCategory}`, { defaultValue: service.roomCategory })}
                      </td>
                      <td className="py-3 pr-3 font-medium text-slate-900 whitespace-nowrap">
                        <Money amount={service.priceLow} /> – <Money amount={service.priceHigh} />
                      </td>
                      <td className="py-3 text-right">
                        {estimateHref ? (
                          <Link
                            to={estimateHref}
                            className="inline-flex items-center justify-center whitespace-nowrap rounded-lg bg-primary px-3 text-xs font-semibold text-white hover:opacity-95"
                          >
                            {t('facility.estimateCostHere')}
                          </Link>
                        ) : (
                          <span className="text-xs text-slate-400">{t('facility.estimateUnavailable')}</span>
                        )}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {/* Doctors List */}
      <section className="space-y-3 rounded-xl border bg-white p-4">
        <h2 className="text-lg font-semibold text-slate-900">{t('facility.doctorsTitle')}</h2>

        {doctorsQuery.isLoading && (
          <div className="space-y-2" aria-live="polite">
            <p className="text-sm text-slate-500">{t('facility.loadingDoctors')}</p>
            <div className="h-20 animate-pulse rounded-lg bg-slate-100" />
          </div>
        )}

        {doctorsQuery.isError && (
          <div role="alert" className="rounded-lg border border-danger/30 bg-red-50 p-3 text-sm text-danger">
            <p>{getErrorMessage(doctorsQuery.error, t('facility.errorDoctors'))}</p>
            <button
              type="button"
              onClick={() => doctorsQuery.refetch()}
              className="mt-2 inline-flex items-center rounded-lg border border-danger bg-white px-4 text-xs font-semibold text-danger hover:bg-red-50"
            >
              {t('facility.retry')}
            </button>
          </div>
        )}

        {!doctorsQuery.isLoading && !doctorsQuery.isError && doctors.length === 0 && (
          <p className="text-sm text-slate-600">{t('facility.noDoctors')}</p>
        )}

        {!doctorsQuery.isLoading && !doctorsQuery.isError && doctors.length > 0 && (
          <ul className="divide-y">
            {doctors.map((doctor) => (
              <li key={doctor.id} className="space-y-1 py-3 first:pt-0 last:pb-0">
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div>
                    <div className="flex flex-wrap items-center gap-1.5">
                      <h3 className="font-semibold text-slate-900">{doctor.name}</h3>
                      {doctor.synthetic && (
                        <span className="rounded bg-amber-50 px-1.5 py-0.5 text-[11px] font-medium text-amber-800 border border-amber-200">
                          {t('facility.synthetic')}
                        </span>
                      )}
                    </div>
                    <p className="text-xs text-slate-600">
                      {doctor.specialty}
                      {doctor.qualification ? ` · ${doctor.qualification}` : ''}
                    </p>
                  </div>
                  {typeof doctor.consultFee === 'number' && Number.isFinite(doctor.consultFee) && (
                    <span className="rounded-md bg-primary/10 px-2 py-0.5 text-xs font-semibold text-primary">
                      {t('facility.consultFee')}: <Money amount={doctor.consultFee} />
                    </span>
                  )}
                </div>

                {(doctor.opdDays || doctor.opdTime) && (
                  <p className="text-xs text-slate-600">
                    <span className="font-medium text-slate-700">{t('facility.opdSchedule')}:</span>{' '}
                    {[doctor.opdDays, doctor.opdTime].filter(Boolean).join(' · ')}
                  </p>
                )}
                {doctor.languages && (
                  <p className="text-xs text-slate-600">
                    <span className="font-medium text-slate-700">{t('facility.languages')}:</span> {doctor.languages}
                  </p>
                )}
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
