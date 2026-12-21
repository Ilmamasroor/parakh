import { Link } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import type { Facility } from '../../api/types'
import Money from '../../components/Money'
import { formatDistance, hasValidLocation } from './helpers'

interface FacilityCardProps {
  facility: Facility
  specialtyLabels: Record<string, string>
  selected: boolean
  onShowOnMap: (facilityId: number) => void
}

export default function FacilityCard({
  facility,
  specialtyLabels,
  selected,
  onShowOnMap,
}: FacilityCardProps) {
  const { t } = useTranslation()
  const distance = formatDistance(facility.distanceKm)
  const canMap = hasValidLocation(facility)
  const visibleSpecs = facility.specialties.slice(0, 3)
  const extraSpecs = facility.specialties.length - visibleSpecs.length

  return (
    <article
      className={`rounded-xl border bg-white p-3 transition ${
        selected ? 'border-primary ring-2 ring-primary/20' : 'hover:border-slate-300'
      }`}
    >
      <Link to={`/facility/${facility.id}`} className="block space-y-1.5">
        <div className="flex items-start justify-between gap-2">
          <h3 className="text-base font-semibold leading-snug text-slate-900">{facility.name}</h3>
          {typeof facility.rating === 'number' && Number.isFinite(facility.rating) && (
            <span className="shrink-0 rounded-md bg-amber-50 px-1.5 py-0.5 text-xs font-semibold text-amber-800">
              ★ {facility.rating.toFixed(1)}
            </span>
          )}
        </div>

        <p className="text-xs text-slate-600">
          {t(`discover.types.${facility.type}`, { defaultValue: facility.type })}
          {' · '}
          {t(`discover.categories.${facility.category}`, { defaultValue: facility.category })}
          {facility.city ? ` · ${facility.city}` : ''}
          {distance ? ` · ${t('discover.kmAway', { km: distance })}` : ''}
        </p>

        <div className="flex flex-wrap items-center gap-1.5 pt-0.5">
          {facility.pmjayEmpanelled && (
            <span className="rounded-md bg-primary/10 px-2 py-0.5 text-xs font-medium text-primary">
              {t('discover.pmjay')}
              {facility.pmjaySynthetic ? ` · ${t('common.sampleData')}` : ''}
            </span>
          )}
          {facility.hasEmergency && (
            <span className="rounded-md bg-danger/10 px-2 py-0.5 text-xs font-medium text-danger">
              {t('discover.emergency')}
            </span>
          )}
          {visibleSpecs.map((code) => (
            <span key={code} className="rounded-md bg-slate-100 px-2 py-0.5 text-xs text-slate-700">
              {specialtyLabels[code.toUpperCase()] ?? code}
            </span>
          ))}
          {extraSpecs > 0 && (
            <span className="rounded-md bg-slate-100 px-2 py-0.5 text-xs text-slate-500">
              +{extraSpecs}
            </span>
          )}
        </div>

        {facility.priceLow !== undefined && facility.priceHigh !== undefined && (
          <p className="pt-0.5 text-sm font-semibold text-primary">
            <Money amount={facility.priceLow} short /> – <Money amount={facility.priceHigh} short />
          </p>
        )}
      </Link>

      <div className="mt-2 flex items-center justify-between gap-2 border-t pt-2">
        <Link
          to={`/facility/${facility.id}`}
          className="inline-flex items-center text-xs font-semibold text-primary underline"
        >
          {t('discover.viewDetails')}
        </Link>
        {canMap ? (
          <button
            type="button"
            onClick={() => onShowOnMap(facility.id)}
            className="inline-flex items-center rounded-lg border border-slate-200 px-3 text-xs font-medium text-slate-700 hover:bg-slate-50"
          >
            {t('discover.viewOnMap')}
          </button>
        ) : (
          <span className="text-xs text-slate-400">{t('discover.noMapLocation')}</span>
        )}
      </div>
    </article>
  )
}
