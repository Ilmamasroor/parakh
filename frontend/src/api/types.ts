// Types match the API contract in /docs/design-pack.md. Change the contract first, then these.
export type Confidence = 'LOW' | 'MEDIUM' | 'HIGH'
export type Method = 'ML' | 'STATISTICAL'
export type HospitalCategory = 'GOVT' | 'TRUST' | 'PRIVATE_STANDARD' | 'PRIVATE_PREMIUM'
export type RoomCategory = 'NA' | 'GENERAL' | 'SEMI_PRIVATE' | 'PRIVATE'
export type BillStatus = 'FAIR' | 'HIGH' | 'VERY_HIGH' | 'UNKNOWN'

export interface Source { name: string; year: number | null; url: string | null }
export interface Cost {
  low: number; mid: number; high: number
  confidence: Confidence; method: Method
  label: string; sources: Source[]
}
export interface Page<T> { items: T[]; page: number; size: number; total: number }

export interface Facility {
  id: number; name: string; type: 'HOSPITAL' | 'CLINIC' | 'DIAGNOSTIC'; category: HospitalCategory
  city: string; lat: number; lng: number; distanceKm?: number
  specialties: string[]; pmjayEmpanelled: boolean; pmjaySynthetic: boolean
  hasEmergency: boolean; rating: number | null; source: string
  priceLow?: number; priceHigh?: number
}
export interface Doctor {
  id: number; name: string; specialty: string; qualification: string
  facilityId: number; facilityName: string; distanceKm?: number
  opdDays: string; opdTime: string; consultFee: number; languages: string; synthetic: boolean
}
export interface AssistantReply {
  sessionId: number; emergency: boolean; fallback: boolean; reply: string
  specialties?: { code: string; name: string }[]
  suggestedActions?: string[]
  callNumber?: string
  helpline?: string
  nearestEmergency?: { id: number; name: string; distanceKm: number; lat: number; lng: number; phone?: string | null }[]
}
export interface Estimate {
  id: number; procedure: { code: string; name: string }; cost: Cost
  items: { name: string; low: number; high: number }[]; fallback: boolean
  cityTier?: number; hospitalCategory?: HospitalCategory; roomCategory?: RoomCategory
  stayDays?: number; notes?: string[]
}
export interface TrueCost {
  treatmentMid: number
  lines: { name: string; amount: number; formula: string }[]
  trueTotal: number
  pmjay: { eligible: boolean; coveredUpTo: number | null; outOfPocketLow: number | null; outOfPocketHigh: number | null; note: string } | null
  distanceKm?: number
}
export type TravelMode = 'BUS' | 'TRAIN' | 'CAR' | 'BIKE'
export interface Procedure {
  code: string; nameEn: string; nameHi: string; specialty: string
  type: 'CONSULT' | 'TEST' | 'PROCEDURE'; typicalStayDays: number
}
export interface Profile {
  ageBand: string | null; homeCity: string | null; hasPmjayCard: boolean | null
  conditionsNote: string | null; consentAt: string | null
}
export interface Reminder { id: number; title: string; remindAt: string; done: boolean; planId?: number }
export interface Review { estimateId: number; withinRange: boolean | null; errorPct: number | null; rating: number }
export type ExpenseCategory = 'TREATMENT' | 'MEDICINE' | 'TEST' | 'TRAVEL' | 'STAY' | 'OTHER'
export interface TrackRecord {
  procedureCode: string; reviews: number; withinRangeRate: number | null
  medianErrorPct: number | null; avgRating: number | null; includesSynthetic: boolean
  byConfidence: { confidence: Confidence; reviews: number; withinRangeRate: number | null }[]
}
export interface BillCheckItem {
  text: string; amount: number; matchedCode: string | null; matchedName: string | null
  benchmarkLow: number | null; benchmarkHigh: number | null; status: BillStatus; question: string | null
}
export interface BillCheck {
  id: number; totalBilled: number; fallback: boolean; items: BillCheckItem[]
  summary: { fair: number; high: number; veryHigh: number; unknown: number; possibleExtra: number }
}
export interface Plan {
  id: number; title: string; budget: number; spent: number; estimateId: number | null
  items?: { id: number; title: string; dueDate: string | null; done: boolean }[]
  expenses?: { id: number; category: ExpenseCategory; amount: number; spentOn: string; note: string | null }[]
  reminders?: { id: number; title: string; remindAt: string; done: boolean }[]
}
export interface ApiErrorBody { error: { code: string; message: string; field?: string } }
export interface Specialty { code: string; nameEn: string; nameHi: string }
