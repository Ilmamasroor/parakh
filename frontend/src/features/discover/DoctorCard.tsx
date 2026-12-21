import { Link } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import type { Doctor } from '../../api/types'
import Money from '../../components/Money'
import { formatDistance } from './helpers'

interface DoctorCardProps {
  doctor: Doctor
  specialtyLabels: Record<string, string>
  hasMapCoords: boolean
  selected: boolean
  onShowOnMap: (facilityId: number) => void
}

export default function DoctorCard({
  doctor,
  specialtyLabels,
  hasMapCoords,
  selected,
  onShowOnMap,
}: DoctorCardProps) {
  const { t } = useTranslation()
  const distance = formatDistance(doctor.distanceKm)
  const specLabel = specialtyLabels[doctor.specialty.toUpperCase()] ?? doctor.specialty

  return (
    <article
      className={`rounded-xl border bg-white p-3 transition ${
        selected ? 'border-accent ring-2 ring-accent/30' : 'hover:border-slate-300'
      }`}
    >
      <div className="flex items-start justify-between gap-2">
        <div>
          <h3 className="text-base font-semibold leading-snug text-slate-900">{doctor.name}</h3>
          <p className="text-xs text-slate-600">
            {specLabel}
            {doctor.qualification ? ` · ${doctor.qualification}` : ''}
          </p>
        </div>
        {typeof doctor.consultFee === 'number' && Number.isFinite(doctor.consultFee) && (
          <span className="shrink-0 rounded-md bg-primary/10 px-2 py-0.5 text-xs font-semibold text-primary">
            <Money amount={doctor.consultFee} />
          </span>
        )}
      </div>

      <div className="mt-2 space-y-1 text-xs text-slate-600">
        <p>
          <Link to={`/facility/${doctor.facilityId}`} className="inline font-medium text-slate-800 underline">
            {doctor.facilityName}
          </Link>
          {distance ? ` · ${t('discover.kmAway', { km: distance })}` : ''}
        </p>
        {(doctor.opdDays || doctor.opdTime) && (
          <p>
            <span className="font-medium text-slate-700">{t('discover.opd')}:</span>{' '}
            {[doctor.opdDays, doctor.opdTime].filter(Boolean).join(' · ')}
          </p>
        )}
        {doctor.languages && (
          <p>
            <span className="font-medium text-slate-700">{t('discover.languages')}:</span> {doctor.languages}
          </p>
        )}
      </div>

      <div className="mt-2 flex flex-wrap items-center justify-between gap-2 border-t pt-2">
        <div className="flex items-center gap-2">
          {doctor.synthetic && (
            <span className="rounded-md bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
              {t('common.sampleData')}
            </span>
          )}
        </div>
        {hasMapCoords ? (
          <button
            type="button"
            onClick={() => onShowOnMap(doctor.facilityId)}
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
