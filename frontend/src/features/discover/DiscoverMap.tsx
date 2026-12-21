import { useEffect, useMemo } from 'react'
import { Link } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { CircleMarker, MapContainer, Marker, Popup, TileLayer, useMap } from 'react-leaflet'
import type { Doctor, Facility } from '../../api/types'
import Money from '../../components/Money'
import {
  buildDoctorLocationGroups,
  formatDistance,
  hasValidLocation,
  isValidCoord,
  type LatLngPoint,
} from './helpers'

interface DiscoverMapProps {
  mode: 'facilities' | 'doctors'
  facilities: Facility[]
  doctors: Doctor[]
  facilityCoords: Map<number, { lat: number; lng: number; name?: string }>
  userLocation: LatLngPoint | null
  selectedFacilityId: number | null
  onSelectFacility: (facilityId: number) => void
  specialtyLabels: Record<string, string>
}

// Neutral India/MP fallback center used only when there are zero valid coordinates to fit.
const DEFAULT_CENTER: [number, number] = [23.2599, 77.4126]

function createFacilityIcon(selected: boolean): L.DivIcon {
  const size = selected ? 28 : 22
  const ring = selected ? 'box-shadow:0 0 0 4px rgba(245,158,11,0.45),0 2px 6px rgba(0,0,0,0.3);' : 'box-shadow:0 2px 5px rgba(0,0,0,0.28);'
  return L.divIcon({
    className: '',
    html: `<div style="width:${size}px;height:${size}px;border-radius:9999px;background:#0F766E;border:2.5px solid #ffffff;display:flex;align-items:center;justify-content:center;color:#ffffff;font-size:${selected ? 12 : 10}px;font-weight:700;line-height:1;${ring}">H</div>`,
    iconSize: [size, size],
    iconAnchor: [size / 2, size / 2],
    popupAnchor: [0, -(size / 2)],
  })
}

function createDoctorIcon(count: number, selected: boolean): L.DivIcon {
  const size = selected ? 30 : 24
  const label = count > 1 ? String(count) : 'D'
  const ring = selected ? 'box-shadow:0 0 0 4px rgba(15,118,110,0.38),0 2px 6px rgba(0,0,0,0.3);' : 'box-shadow:0 2px 5px rgba(0,0,0,0.28);'
  return L.divIcon({
    className: '',
    html: `<div style="width:${size}px;height:${size}px;border-radius:9999px;background:#F59E0B;border:2.5px solid #ffffff;display:flex;align-items:center;justify-content:center;color:#1E293B;font-size:${selected ? 12 : 11}px;font-weight:700;line-height:1;${ring}">${label}</div>`,
    iconSize: [size, size],
    iconAnchor: [size / 2, size / 2],
    popupAnchor: [0, -(size / 2)],
  })
}

function MapViewportController({
  points,
  focusPoint,
}: {
  points: [number, number][]
  focusPoint: [number, number] | null
}) {
  const map = useMap()

  useEffect(() => {
    const container = map.getContainer()
    const refresh = () => map.invalidateSize()
    const timer = window.setTimeout(refresh, 120)
    if (typeof ResizeObserver !== 'undefined') {
      const observer = new ResizeObserver(refresh)
      observer.observe(container)
      return () => {
        window.clearTimeout(timer)
        observer.disconnect()
      }
    }
    return () => window.clearTimeout(timer)
  }, [map])

  useEffect(() => {
    if (focusPoint) {
      map.flyTo(focusPoint, Math.max(map.getZoom(), 13), { duration: 0.5 })
      return
    }
    if (points.length === 1) {
      map.setView(points[0], 13)
    } else if (points.length > 1) {
      const bounds = L.latLngBounds(points)
      map.fitBounds(bounds, { padding: [28, 28], maxZoom: 14 })
    }
  }, [map, points, focusPoint])

  return null
}

export default function DiscoverMap({
  mode,
  facilities,
  doctors,
  facilityCoords,
  userLocation,
  selectedFacilityId,
  onSelectFacility,
  specialtyLabels,
}: DiscoverMapProps) {
  const { t } = useTranslation()

  const validFacilities = useMemo(
    () => (mode === 'facilities' ? facilities.filter(hasValidLocation) : []),
    [mode, facilities],
  )
  const unmappedFacilityCount = mode === 'facilities' ? facilities.length - validFacilities.length : 0

  const { groups: doctorGroups, unmappedCount: unmappedDoctorCount } = useMemo(() => {
    if (mode !== 'doctors') return { groups: [], unmappedCount: 0 }
    return buildDoctorLocationGroups(doctors, facilityCoords)
  }, [mode, doctors, facilityCoords])

  const markerPoints = useMemo<[number, number][]>(() => {
    const pts: [number, number][] = []
    if (mode === 'facilities') {
      for (const f of validFacilities) pts.push([f.lat, f.lng])
    } else {
      for (const g of doctorGroups) pts.push([g.lat, g.lng])
    }
    if (userLocation && isValidCoord(userLocation.lat, userLocation.lng)) {
      pts.push([userLocation.lat, userLocation.lng])
    }
    return pts
  }, [mode, validFacilities, doctorGroups, userLocation])

  const focusPoint = useMemo<[number, number] | null>(() => {
    if (selectedFacilityId === null) return null
    if (mode === 'facilities') {
      const f = validFacilities.find((x) => x.id === selectedFacilityId)
      return f ? [f.lat, f.lng] : null
    }
    const g = doctorGroups.find((x) => x.facilityId === selectedFacilityId)
    return g ? [g.lat, g.lng] : null
  }, [mode, selectedFacilityId, validFacilities, doctorGroups])

  const markerCount = mode === 'facilities' ? validFacilities.length : doctorGroups.length
  const unmappedCount = mode === 'facilities' ? unmappedFacilityCount : unmappedDoctorCount

  return (
    <div className="overflow-hidden rounded-xl border bg-white">
      <div className="relative h-64 w-full sm:h-72">
        <MapContainer
          center={markerPoints[0] ?? DEFAULT_CENTER}
          zoom={markerPoints.length > 0 ? 11 : 6}
          scrollWheelZoom={false}
          className="h-full w-full"
        >
          <TileLayer
            attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
            url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
          />
          <MapViewportController points={markerPoints} focusPoint={focusPoint} />

          {userLocation && isValidCoord(userLocation.lat, userLocation.lng) && (
            <CircleMarker
              center={[userLocation.lat, userLocation.lng]}
              radius={7}
              pathOptions={{ color: '#2563EB', fillColor: '#3B82F6', fillOpacity: 0.9, weight: 2 }}
            >
              <Popup>
                <span className="text-sm font-medium">{t('discover.legendYou')}</span>
              </Popup>
            </CircleMarker>
          )}

          {mode === 'facilities' &&
            validFacilities.map((f) => {
              const dist = formatDistance(f.distanceKm)
              return (
                <Marker
                  key={`fac-${f.id}`}
                  position={[f.lat, f.lng]}
                  icon={createFacilityIcon(selectedFacilityId === f.id)}
                  eventHandlers={{ click: () => onSelectFacility(f.id) }}
                >
                  <Popup>
                    <div className="min-w-[180px] space-y-1 text-slate-900">
                      <p className="text-sm font-semibold leading-snug">{f.name}</p>
                      <p className="text-xs text-slate-600">
                        {t(`discover.categories.${f.category}`, { defaultValue: f.category })}
                        {f.city ? ` · ${f.city}` : ''}
                        {dist ? ` · ${t('discover.kmAway', { km: dist })}` : ''}
                      </p>
                      <div className="flex flex-wrap gap-1 pt-0.5">
                        {f.pmjayEmpanelled && (
                          <span className="rounded bg-primary/10 px-1.5 py-0.5 text-[11px] font-medium text-primary">
                            {t('discover.pmjay')}
                          </span>
                        )}
                        {f.hasEmergency && (
                          <span className="rounded bg-danger/10 px-1.5 py-0.5 text-[11px] font-medium text-danger">
                            {t('discover.emergency')}
                          </span>
                        )}
                      </div>
                      {f.priceLow !== undefined && f.priceHigh !== undefined && (
                        <p className="text-xs font-medium text-slate-800">
                          <Money amount={f.priceLow} short /> – <Money amount={f.priceHigh} short />
                        </p>
                      )}
                      <Link
                        to={`/facility/${f.id}`}
                        className="inline-flex items-center pt-1 text-xs font-semibold text-primary underline"
                      >
                        {t('discover.viewDetails')}
                      </Link>
                    </div>
                  </Popup>
                </Marker>
              )
            })}

          {mode === 'doctors' &&
            doctorGroups.map((g) => (
              <Marker
                key={`doc-fac-${g.facilityId}`}
                position={[g.lat, g.lng]}
                icon={createDoctorIcon(g.doctors.length, selectedFacilityId === g.facilityId)}
                eventHandlers={{ click: () => onSelectFacility(g.facilityId) }}
              >
                <Popup>
                  <div className="min-w-[190px] max-w-[240px] space-y-1.5 text-slate-900">
                    <p className="text-xs font-semibold text-slate-600">
                      {t('discover.doctorsAtLocation', { count: g.doctors.length, facility: g.facilityName })}
                    </p>
                    <ul className="max-h-36 space-y-1.5 overflow-y-auto pr-1">
                      {g.doctors.map((d) => (
                        <li key={d.id} className="border-t pt-1 text-xs first:border-t-0 first:pt-0">
                          <p className="font-semibold text-slate-900">{d.name}</p>
                          <p className="text-slate-600">
                            {specialtyLabels[d.specialty.toUpperCase()] ?? d.specialty}
                            {d.qualification ? ` · ${d.qualification}` : ''}
                          </p>
                          {typeof d.consultFee === 'number' && Number.isFinite(d.consultFee) && (
                            <p className="font-medium text-slate-800">
                              {t('discover.fee')}: <Money amount={d.consultFee} />
                            </p>
                          )}
                        </li>
                      ))}
                    </ul>
                    <Link
                      to={`/facility/${g.facilityId}`}
                      className="inline-flex items-center text-xs font-semibold text-primary underline"
                    >
                      {t('discover.viewDetails')}
                    </Link>
                  </div>
                </Popup>
              </Marker>
            ))}
        </MapContainer>

        {markerCount === 0 && (
          <div className="pointer-events-none absolute inset-0 z-[500] flex items-center justify-center bg-white/75 p-4 text-center">
            <p className="rounded-lg bg-white px-3 py-2 text-xs font-medium text-slate-600 shadow-sm">
              {t('discover.noMapMarkers')}
            </p>
          </div>
        )}
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2 border-t bg-slate-50 px-3 py-2 text-xs text-slate-600">
        <div className="flex flex-wrap items-center gap-3">
          {mode === 'facilities' ? (
            <span className="inline-flex items-center gap-1.5">
              <span className="inline-block h-3 w-3 rounded-full border border-white bg-primary shadow-sm" />
              {t('discover.legendFacilities')}
            </span>
          ) : (
            <span className="inline-flex items-center gap-1.5">
              <span className="inline-block h-3 w-3 rounded-full border border-white bg-accent shadow-sm" />
              {t('discover.legendDoctors')}
            </span>
          )}
          {userLocation && (
            <span className="inline-flex items-center gap-1.5">
              <span className="inline-block h-2.5 w-2.5 rounded-full bg-blue-500" />
              {t('discover.legendYou')}
            </span>
          )}
        </div>
        <span className="text-[11px] text-slate-500">
          {unmappedCount > 0 ? t('discover.unmappedNote', { count: unmappedCount }) : t('discover.mapHint')}
        </span>
      </div>
    </div>
  )
}
