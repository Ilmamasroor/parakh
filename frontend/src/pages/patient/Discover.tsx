import { useEffect, useMemo, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api, ApiError } from '../../api/client'
import type { Doctor, Facility, Page, Procedure, Specialty } from '../../api/types'
import DiscoverMap from '../../features/discover/DiscoverMap'
import FacilityCard from '../../features/discover/FacilityCard'
import DoctorCard from '../../features/discover/DoctorCard'
import {
  buildSpecialtyLabelMap,
  isValidCoord,
  type LatLngPoint,
} from '../../features/discover/helpers'

type DiscoverTab = 'facilities' | 'doctors'

const CATEGORIES = ['GOVT', 'TRUST', 'PRIVATE_STANDARD', 'PRIVATE_PREMIUM'] as const
const TYPES = ['HOSPITAL', 'CLINIC', 'DIAGNOSTIC'] as const
const RADIUS_OPTIONS = [5, 10, 25, 50, 100] as const
const PAGE_SIZE = 20

function parsePositiveInt(raw: string | null): number | null {
  if (!raw) return null
  const n = Number(raw)
  return Number.isInteger(n) && n > 0 ? n : null
}

function parseNonNegativeNumber(raw: string | null): string {
  if (!raw) return ''
  const n = Number(raw)
  return Number.isFinite(n) && n >= 0 ? String(Math.floor(n)) : ''
}

function parsePage(raw: string | null): number {
  if (!raw) return 0
  const n = Number(raw)
  return Number.isInteger(n) && n >= 0 ? n : 0
}

export default function Discover() {
  const { t, i18n } = useTranslation()
  const [searchParams, setSearchParams] = useSearchParams()
  const mapWrapperRef = useRef<HTMLDivElement | null>(null)

  const tab: DiscoverTab = searchParams.get('tab') === 'doctors' ? 'doctors' : 'facilities'
  const urlQ = searchParams.get('q') ?? ''
  const specialty = (searchParams.get('specialty') ?? '').trim().toUpperCase()
  const category = searchParams.get('category') ?? ''
  const type = searchParams.get('type') ?? ''
  const pmjay = searchParams.get('pmjay') === 'true'
  const emergency = searchParams.get('emergency') === 'true'
  const procedureCode = searchParams.get('procedureCode') ?? ''
  const maxCost = parseNonNegativeNumber(searchParams.get('maxCost'))
  const sort = searchParams.get('sort') ?? ''
  const radiusKm = searchParams.get('radiusKm') ?? ''
  const facilityIdFilter = parsePositiveInt(searchParams.get('facilityId'))
  const page = parsePage(searchParams.get('page'))

  const [queryInput, setQueryInput] = useState(urlQ)
  const [showFilters, setShowFilters] = useState(
    Boolean(specialty || category || type || pmjay || emergency || procedureCode || maxCost || radiusKm),
  )
  const [showMobileMap, setShowMobileMap] = useState(true)
  const [userLocation, setUserLocation] = useState<LatLngPoint | null>(null)
  const [locationMessage, setLocationMessage] = useState<string | null>(null)
  const [locating, setLocating] = useState(false)
  const [selectedFacilityId, setSelectedFacilityId] = useState<number | null>(null)

  useEffect(() => {
    setQueryInput(urlQ)
  }, [urlQ])

  useEffect(() => {
    if (specialty) setShowFilters(true)
  }, [specialty])

  useEffect(() => {
    const handle = window.setTimeout(() => {
      if (queryInput.trim() === urlQ.trim()) return
      updateParams({ q: queryInput.trim() || null, page: null })
    }, 250)
    return () => window.clearTimeout(handle)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [queryInput])

  function updateParams(updates: Record<string, string | null>) {
    setSearchParams(
      (prev) => {
        const next = new URLSearchParams(prev)
        for (const [key, value] of Object.entries(updates)) {
          if (value === null || value === '') next.delete(key)
          else next.set(key, value)
        }
        return next
      },
      { replace: true },
    )
  }

  function clearFilters() {
    setQueryInput('')
    setSelectedFacilityId(null)
    const next = new URLSearchParams()
    if (tab === 'doctors') next.set('tab', 'doctors')
    setSearchParams(next, { replace: true })
  }

  function switchTab(nextTab: DiscoverTab) {
    setSelectedFacilityId(null)
    updateParams({ tab: nextTab === 'doctors' ? 'doctors' : null, page: null })
  }

  function handleUseLocation() {
    setLocationMessage(null)
    if (!navigator.geolocation) {
      setLocationMessage(t('discover.locationUnsupported'))
      return
    }
    setLocating(true)
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setLocating(false)
        const lat = pos.coords.latitude
        const lng = pos.coords.longitude
        if (isValidCoord(lat, lng)) {
          setUserLocation({ lat, lng })
          setLocationMessage(null)
        } else {
          setLocationMessage(t('discover.locationUnsupported'))
        }
      },
      () => {
        setLocating(false)
        setLocationMessage(t('discover.locationDenied'))
      },
      { enableHighAccuracy: false, timeout: 8000, maximumAge: 60_000 },
    )
  }

  function clearLocation() {
    setUserLocation(null)
    setLocationMessage(null)
    updateParams({ radiusKm: null, sort: sort === 'distance' ? null : sort || null, page: null })
  }

  function handleShowOnMap(facilityId: number) {
    setSelectedFacilityId(facilityId)
    setShowMobileMap(true)
    window.setTimeout(() => {
      mapWrapperRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
    }, 50)
  }

  // Catalog lookups
  const specialtiesQuery = useQuery({
    queryKey: ['specialties'],
    queryFn: () => api<Specialty[]>('/specialties'),
    staleTime: 10 * 60_000,
  })

  const proceduresQuery = useQuery({
    queryKey: ['procedures', specialty || 'ALL'],
    queryFn: () =>
      api<Procedure[]>(specialty ? `/procedures?specialty=${encodeURIComponent(specialty)}` : '/procedures'),
    staleTime: 10 * 60_000,
    enabled: tab === 'facilities',
  })

  const specialtyLabels = useMemo(
    () => buildSpecialtyLabelMap(specialtiesQuery.data, i18n.language),
    [specialtiesQuery.data, i18n.language],
  )

  // Facilities API query string matching backend FacilityController
  const facilitiesPath = useMemo(() => {
    const qs = new URLSearchParams()
    if (userLocation) {
      qs.set('lat', String(userLocation.lat))
      qs.set('lng', String(userLocation.lng))
      if (radiusKm) qs.set('radiusKm', radiusKm)
    }
    if (specialty) qs.set('specialty', specialty)
    if (category) qs.set('category', category)
    if (type) qs.set('type', type)
    if (pmjay) qs.set('pmjay', 'true')
    if (emergency) qs.set('emergency', 'true')
    if (procedureCode) {
      qs.set('procedureCode', procedureCode)
      if (maxCost) qs.set('maxCost', maxCost)
    }
    if (urlQ.trim()) qs.set('q', urlQ.trim())
    if (sort) {
      const sortAllowed =
        (sort !== 'distance' || Boolean(userLocation)) &&
        (sort !== 'price' || Boolean(procedureCode))
      if (sortAllowed) qs.set('sort', sort)
    }
    qs.set('page', String(page))
    qs.set('size', String(PAGE_SIZE))
    return `/facilities?${qs.toString()}`
  }, [userLocation, radiusKm, specialty, category, type, pmjay, emergency, procedureCode, maxCost, urlQ, sort, page])

  const facilitiesQuery = useQuery({
    queryKey: ['discover-facilities', facilitiesPath],
    queryFn: () => api<Page<Facility>>(facilitiesPath),
    enabled: tab === 'facilities',
  })

  // Doctors API query string matching backend DoctorController
  const doctorsPath = useMemo(() => {
    const qs = new URLSearchParams()
    if (specialty) qs.set('specialty', specialty)
    if (facilityIdFilter !== null) qs.set('facilityId', String(facilityIdFilter))
    if (userLocation) {
      qs.set('lat', String(userLocation.lat))
      qs.set('lng', String(userLocation.lng))
    }
    const queryString = qs.toString()
    return queryString ? `/doctors?${queryString}` : '/doctors'
  }, [specialty, facilityIdFilter, userLocation])

  const doctorsQuery = useQuery({
    queryKey: ['discover-doctors', doctorsPath],
    queryFn: () => api<{ items: Doctor[] }>(doctorsPath),
    enabled: tab === 'doctors',
  })

  // Real facility coordinate index for plotting doctors without inventing coordinates
  const facilityCoordIndexQuery = useQuery({
    queryKey: ['discover-facility-coords'],
    queryFn: () => api<Page<Facility>>('/facilities?page=0&size=100'),
    enabled: tab === 'doctors',
    staleTime: 5 * 60_000,
  })

  const facilityCoords = useMemo(() => {
    const map = new Map<number, { lat: number; lng: number; name?: string }>()
    for (const f of facilityCoordIndexQuery.data?.items ?? []) {
      if (isValidCoord(f.lat, f.lng)) {
        map.set(f.id, { lat: f.lat, lng: f.lng, name: f.name })
      }
    }
    for (const f of facilitiesQuery.data?.items ?? []) {
      if (isValidCoord(f.lat, f.lng)) {
        map.set(f.id, { lat: f.lat, lng: f.lng, name: f.name })
      }
    }
    return map
  }, [facilityCoordIndexQuery.data, facilitiesQuery.data])

  const facilities = facilitiesQuery.data?.items ?? []
  const totalFacilities = facilitiesQuery.data?.total ?? 0
  const totalPages = Math.max(1, Math.ceil(totalFacilities / PAGE_SIZE))

  const filteredDoctors = useMemo(() => {
    const items = doctorsQuery.data?.items ?? []
    const needle = urlQ.trim().toLowerCase()
    if (!needle) return items
    return items.filter((d) => {
      const specLabel = specialtyLabels[d.specialty.toUpperCase()] ?? ''
      return [d.name, d.facilityName, d.qualification, d.specialty, specLabel, d.languages]
        .filter(Boolean)
        .some((field) => field.toLowerCase().includes(needle))
    })
  }, [doctorsQuery.data, urlQ, specialtyLabels])

  const activeFilterCount =
    (tab === 'facilities'
      ? [specialty, category, type, procedureCode, maxCost, radiusKm, pmjay ? '1' : '', emergency ? '1' : ''].filter(Boolean).length
      : [specialty, facilityIdFilter !== null ? '1' : ''].filter(Boolean).length)

  const activeQuery = tab === 'facilities' ? facilitiesQuery : doctorsQuery
  const errorDetail =
    activeQuery.error instanceof ApiError && activeQuery.error.message
      ? activeQuery.error.message
      : t('common.error')

  const hasPmjaySample = facilities.some((f) => f.pmjayEmpanelled && f.pmjaySynthetic)

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-xl font-semibold text-slate-900">{t('discover.title')}</h1>
        <button
          type="button"
          onClick={() => setShowMobileMap((v) => !v)}
          className="inline-flex items-center rounded-lg border bg-white px-3 text-xs font-medium text-slate-700 hover:bg-slate-50 sm:hidden"
        >
          {showMobileMap ? t('discover.hideMap') : t('discover.showMap')}
        </button>
      </div>

      {/* Mode toggle: Facilities | Doctors */}
      <div role="tablist" aria-label={t('discover.title')} className="grid grid-cols-2 gap-1 rounded-xl border bg-white p-1">
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'facilities'}
          onClick={() => switchTab('facilities')}
          className={`rounded-lg px-3 text-sm font-medium transition ${
            tab === 'facilities' ? 'bg-primary text-white' : 'text-slate-600 hover:bg-slate-50'
          }`}
        >
          {t('discover.hospitals')}
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'doctors'}
          onClick={() => switchTab('doctors')}
          className={`rounded-lg px-3 text-sm font-medium transition ${
            tab === 'doctors' ? 'bg-primary text-white' : 'text-slate-600 hover:bg-slate-50'
          }`}
        >
          {t('discover.doctors')}
        </button>
      </div>

      {/* Search + location + filters trigger */}
      <div className="space-y-2 rounded-xl border bg-white p-3">
        <input
          type="search"
          value={queryInput}
          onChange={(e) => setQueryInput(e.target.value)}
          placeholder={tab === 'facilities' ? t('discover.searchFacilities') : t('discover.searchDoctors')}
          className="h-11 w-full rounded-lg border border-slate-300 px-3 text-sm outline-none focus:border-primary focus:ring-2 focus:ring-primary/20"
        />

        <div className="flex flex-wrap items-center gap-2">
          {userLocation ? (
            <button
              type="button"
              onClick={clearLocation}
              className="inline-flex items-center rounded-lg border border-primary bg-primary/10 px-3 text-xs font-medium text-primary"
            >
              {t('discover.locationActive')} ×
            </button>
          ) : (
            <button
              type="button"
              onClick={handleUseLocation}
              disabled={locating}
              className="inline-flex items-center rounded-lg border border-slate-300 bg-white px-3 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-60"
            >
              {locating ? t('common.loading') : t('discover.useLocation')}
            </button>
          )}

          {tab === 'facilities' && (
            <>
              <button
                type="button"
                aria-pressed={pmjay}
                onClick={() => updateParams({ pmjay: pmjay ? null : 'true', page: null })}
                className={`inline-flex items-center rounded-lg border px-3 text-xs font-medium transition ${
                  pmjay
                    ? 'border-primary bg-primary text-white'
                    : 'border-slate-300 bg-white text-slate-700 hover:bg-slate-50'
                }`}
              >
                {t('discover.pmjay')}
              </button>
              <button
                type="button"
                aria-pressed={emergency}
                onClick={() => updateParams({ emergency: emergency ? null : 'true', page: null })}
                className={`inline-flex items-center rounded-lg border px-3 text-xs font-medium transition ${
                  emergency
                    ? 'border-danger bg-danger text-white'
                    : 'border-slate-300 bg-white text-slate-700 hover:bg-slate-50'
                }`}
              >
                {t('discover.emergency')}
              </button>
            </>
          )}

          <button
            type="button"
            aria-expanded={showFilters}
            onClick={() => setShowFilters((v) => !v)}
            className="ml-auto inline-flex items-center rounded-lg border border-slate-300 bg-white px-3 text-xs font-medium text-slate-700 hover:bg-slate-50"
          >
            {t('discover.filters')}
            {activeFilterCount > 0 ? ` (${activeFilterCount})` : ''}
          </button>
        </div>

        {locationMessage && <p className="text-xs text-slate-600">{locationMessage}</p>}

        {tab === 'doctors' && facilityIdFilter !== null && (
          <div className="flex items-center gap-2 pt-1">
            <button
              type="button"
              onClick={() => updateParams({ facilityId: null })}
              className="inline-flex items-center rounded-lg border border-primary/40 bg-primary/5 px-3 text-xs font-medium text-primary"
            >
              {t('discover.filteredByFacility', { id: facilityIdFilter })} ×
            </button>
          </div>
        )}

        {showFilters && (
          <div className="grid grid-cols-1 gap-3 border-t pt-3 sm:grid-cols-2">
            <label className="block space-y-1 text-xs font-medium text-slate-700">
              <span>{t('discover.specialty')}</span>
              <select
                value={specialty}
                onChange={(e) =>
                  updateParams({
                    specialty: e.target.value || null,
                    procedureCode: null,
                    maxCost: null,
                    page: null,
                  })
                }
                className="h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 text-sm font-normal text-slate-900"
              >
                <option value="">{t('discover.all')}</option>
                {(specialtiesQuery.data ?? []).map((s) => {
                  const code = s.code.toUpperCase()
                  return (
                    <option key={code} value={code}>
                      {i18n.language === 'hi' && s.nameHi ? s.nameHi : s.nameEn}
                    </option>
                  )
                })}
              </select>
            </label>

            {tab === 'facilities' && (
              <>
                <label className="block space-y-1 text-xs font-medium text-slate-700">
                  <span>{t('discover.category')}</span>
                  <select
                    value={category}
                    onChange={(e) => updateParams({ category: e.target.value || null, page: null })}
                    className="h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 text-sm font-normal text-slate-900"
                  >
                    <option value="">{t('discover.all')}</option>
                    {CATEGORIES.map((c) => (
                      <option key={c} value={c}>
                        {t(`discover.categories.${c}`)}
                      </option>
                    ))}
                  </select>
                </label>

                <label className="block space-y-1 text-xs font-medium text-slate-700">
                  <span>{t('discover.type')}</span>
                  <select
                    value={type}
                    onChange={(e) => updateParams({ type: e.target.value || null, page: null })}
                    className="h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 text-sm font-normal text-slate-900"
                  >
                    <option value="">{t('discover.all')}</option>
                    {TYPES.map((tp) => (
                      <option key={tp} value={tp}>
                        {t(`discover.types.${tp}`)}
                      </option>
                    ))}
                  </select>
                </label>

                <label className="block space-y-1 text-xs font-medium text-slate-700">
                  <span>{t('discover.treatment')}</span>
                  <select
                    value={procedureCode}
                    onChange={(e) =>
                      updateParams({
                        procedureCode: e.target.value || null,
                        maxCost: e.target.value ? maxCost || null : null,
                        sort: !e.target.value && sort === 'price' ? null : sort || null,
                        page: null,
                      })
                    }
                    className="h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 text-sm font-normal text-slate-900"
                  >
                    <option value="">{t('discover.all')}</option>
                    {(proceduresQuery.data ?? []).map((p) => (
                      <option key={p.code} value={p.code}>
                        {i18n.language === 'hi' && p.nameHi ? p.nameHi : p.nameEn}
                      </option>
                    ))}
                  </select>
                </label>

                <label className="block space-y-1 text-xs font-medium text-slate-700">
                  <span>{t('discover.maxBudget')}</span>
                  <input
                    type="number"
                    min={0}
                    step={500}
                    disabled={!procedureCode}
                    value={maxCost}
                    placeholder={procedureCode ? '50000' : t('discover.maxBudgetHint')}
                    onChange={(e) => {
                      const val = parseNonNegativeNumber(e.target.value)
                      updateParams({ maxCost: val || null, page: null })
                    }}
                    className="h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 text-sm font-normal text-slate-900 disabled:bg-slate-100 disabled:text-slate-400"
                  />
                </label>

                <label className="block space-y-1 text-xs font-medium text-slate-700">
                  <span>{t('discover.radius')}</span>
                  <select
                    disabled={!userLocation}
                    value={userLocation ? radiusKm : ''}
                    onChange={(e) => updateParams({ radiusKm: e.target.value || null, page: null })}
                    className="h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 text-sm font-normal text-slate-900 disabled:bg-slate-100 disabled:text-slate-400"
                  >
                    <option value="">
                      {userLocation ? t('discover.all') : t('discover.useLocation')}
                    </option>
                    {RADIUS_OPTIONS.map((km) => (
                      <option key={km} value={String(km)}>
                        ≤ {km} km
                      </option>
                    ))}
                  </select>
                </label>

                <label className="block space-y-1 text-xs font-medium text-slate-700">
                  <span>{t('discover.sort')}</span>
                  <select
                    value={sort}
                    onChange={(e) => updateParams({ sort: e.target.value || null, page: null })}
                    className="h-11 w-full rounded-lg border border-slate-300 bg-white px-2.5 text-sm font-normal text-slate-900"
                  >
                    <option value="">{userLocation ? t('discover.sortDistance') : t('discover.sortRating')}</option>
                    {userLocation && <option value="distance">{t('discover.sortDistance')}</option>}
                    <option value="rating">{t('discover.sortRating')}</option>
                    <option value="name">{t('discover.sortName')}</option>
                    {procedureCode && <option value="price">{t('discover.sortPrice')}</option>}
                  </select>
                </label>
              </>
            )}

            <div className="flex items-end">
              <button
                type="button"
                onClick={clearFilters}
                className="inline-flex w-full items-center justify-center rounded-lg border border-slate-300 px-3 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                {t('discover.clearFilters')}
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Unified Map */}
      <div ref={mapWrapperRef} className={showMobileMap ? 'block' : 'hidden sm:block'}>
        <DiscoverMap
          mode={tab}
          facilities={facilities}
          doctors={filteredDoctors}
          facilityCoords={facilityCoords}
          userLocation={userLocation}
          selectedFacilityId={selectedFacilityId}
          onSelectFacility={setSelectedFacilityId}
          specialtyLabels={specialtyLabels}
        />
      </div>

      {/* Result header */}
      {!activeQuery.isLoading && !activeQuery.isError && (
        <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-600">
          <span className="font-medium">
            {t('discover.resultsCount', {
              count: tab === 'facilities' ? totalFacilities : filteredDoctors.length,
            })}
          </span>
          {tab === 'facilities' && hasPmjaySample && (
            <span className="text-slate-500">{t('discover.pmjaySampleNote')}</span>
          )}
        </div>
      )}

      {/* Loading state */}
      {activeQuery.isLoading && (
        <div className="space-y-3" aria-live="polite">
          <p className="text-sm text-slate-500">{t('common.loading')}</p>
          {[0, 1, 2].map((i) => (
            <div key={i} className="h-28 animate-pulse rounded-xl border bg-white p-3" />
          ))}
        </div>
      )}

      {/* Error state */}
      {activeQuery.isError && (
        <div role="alert" className="rounded-xl border border-danger/30 bg-red-50 p-4 text-sm text-danger">
          <p>{errorDetail}</p>
          <button
            type="button"
            onClick={() => activeQuery.refetch()}
            className="mt-2 inline-flex items-center rounded-lg border border-danger bg-white px-4 text-xs font-semibold text-danger hover:bg-red-50"
          >
            {t('discover.retry')}
          </button>
        </div>
      )}

      {/* Facilities list */}
      {!activeQuery.isLoading && !activeQuery.isError && tab === 'facilities' && (
        facilities.length === 0 ? (
          <div className="rounded-xl border bg-white p-6 text-center text-sm text-slate-600">
            <p>{t('discover.noFacilities')}</p>
            <button
              type="button"
              onClick={clearFilters}
              className="mt-3 inline-flex items-center rounded-lg border border-primary px-4 text-xs font-semibold text-primary hover:bg-primary/5"
            >
              {t('discover.clearFilters')}
            </button>
          </div>
        ) : (
          <div className="space-y-3">
            {facilities.map((facility) => (
              <FacilityCard
                key={facility.id}
                facility={facility}
                specialtyLabels={specialtyLabels}
                selected={selectedFacilityId === facility.id}
                onShowOnMap={handleShowOnMap}
              />
            ))}

            {totalPages > 1 && (
              <div className="flex items-center justify-between gap-2 pt-2">
                <button
                  type="button"
                  disabled={page <= 0}
                  onClick={() => updateParams({ page: page - 1 <= 0 ? null : String(page - 1) })}
                  className="inline-flex items-center rounded-lg border bg-white px-4 text-xs font-medium text-slate-700 disabled:opacity-40"
                >
                  {t('discover.prev')}
                </button>
                <span className="text-xs text-slate-600">
                  {t('discover.pageOf', { page: page + 1, total: totalPages })}
                </span>
                <button
                  type="button"
                  disabled={page + 1 >= totalPages}
                  onClick={() => updateParams({ page: String(page + 1) })}
                  className="inline-flex items-center rounded-lg border bg-white px-4 text-xs font-medium text-slate-700 disabled:opacity-40"
                >
                  {t('discover.next')}
                </button>
              </div>
            )}
          </div>
        )
      )}

      {/* Doctors list */}
      {!activeQuery.isLoading && !activeQuery.isError && tab === 'doctors' && (
        filteredDoctors.length === 0 ? (
          <div className="rounded-xl border bg-white p-6 text-center text-sm text-slate-600">
            <p>{t('discover.noDoctors')}</p>
            <button
              type="button"
              onClick={clearFilters}
              className="mt-3 inline-flex items-center rounded-lg border border-primary px-4 text-xs font-semibold text-primary hover:bg-primary/5"
            >
              {t('discover.clearFilters')}
            </button>
          </div>
        ) : (
          <div className="space-y-3">
            {filteredDoctors.map((doctor) => (
              <DoctorCard
                key={doctor.id}
                doctor={doctor}
                specialtyLabels={specialtyLabels}
                hasMapCoords={facilityCoords.has(doctor.facilityId)}
                selected={selectedFacilityId === doctor.facilityId}
                onShowOnMap={handleShowOnMap}
              />
            ))}
          </div>
        )
      )}
    </div>
  )
}
