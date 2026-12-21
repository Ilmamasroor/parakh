import type { Doctor, Facility, Specialty } from '../../api/types'

export interface LatLngPoint {
  lat: number
  lng: number
}

export interface DoctorLocationGroup {
  facilityId: number
  facilityName: string
  lat: number
  lng: number
  doctors: Doctor[]
}

export function isValidCoord(lat: unknown, lng: unknown): lat is number {
  return (
    typeof lat === 'number' &&
    typeof lng === 'number' &&
    Number.isFinite(lat) &&
    Number.isFinite(lng) &&
    lat >= -90 &&
    lat <= 90 &&
    lng >= -180 &&
    lng <= 180
  )
}

export function hasValidLocation(facility: Pick<Facility, 'lat' | 'lng'>): boolean {
  return isValidCoord(facility.lat, facility.lng)
}

export function buildSpecialtyLabelMap(specialties: Specialty[] | undefined, lang: string): Record<string, string> {
  const map: Record<string, string> = {}
  if (!specialties) return map
  for (const s of specialties) {
    map[s.code.toUpperCase()] = lang === 'hi' && s.nameHi ? s.nameHi : s.nameEn
  }
  return map
}

export function formatDistance(km: number | undefined): string | null {
  if (typeof km !== 'number' || !Number.isFinite(km) || km < 0) return null
  return km < 10 ? km.toFixed(1) : Math.round(km).toString()
}

export function buildDoctorLocationGroups(
  doctors: Doctor[],
  facilityCoords: Map<number, { lat: number; lng: number; name?: string }>,
): { groups: DoctorLocationGroup[]; unmappedCount: number } {
  const byFacility = new Map<number, DoctorLocationGroup>()
  let unmappedCount = 0

  for (const doc of doctors) {
    const coord = facilityCoords.get(doc.facilityId)
    if (!coord || !isValidCoord(coord.lat, coord.lng)) {
      unmappedCount += 1
      continue
    }
    const existing = byFacility.get(doc.facilityId)
    if (existing) {
      existing.doctors.push(doc)
    } else {
      byFacility.set(doc.facilityId, {
        facilityId: doc.facilityId,
        facilityName: doc.facilityName || coord.name || `#${doc.facilityId}`,
        lat: coord.lat,
        lng: coord.lng,
        doctors: [doc],
      })
    }
  }

  return { groups: Array.from(byFacility.values()), unmappedCount }
}
