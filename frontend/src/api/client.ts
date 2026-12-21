// One fetch client for the whole app. With VITE_USE_MOCKS=true (default) every call is served
// from src/mocks, so screens can be built before the backend is live.
import type { ApiErrorBody } from './types'

const BASE = import.meta.env.VITE_API_URL ?? 'http://localhost:8080/api/v1'
const USE_MOCKS = (import.meta.env.VITE_USE_MOCKS ?? 'true') !== 'false'

const mockFiles = import.meta.glob('../mocks/*.json')

// METHOD + path pattern -> mock file name. Add a line when you add an endpoint.
const MOCK_ROUTES: [string, RegExp, string][] = [
  ['POST', /^\/auth\/(login|register)$/, 'auth-login'],
  ['GET', /^\/me\/profile$/, 'me-profile'],
  ['GET', /^\/specialties$/, 'specialties'],
  ['GET', /^\/procedures/, 'procedures'],
  ['GET', /^\/facilities\/\d+\/services$/, 'facility-services'],
  ['GET', /^\/facilities\/\d+$/, 'facility-detail'],
  ['GET', /^\/facilities/, 'facilities'],
  ['GET', /^\/doctors/, 'doctors'],
  ['POST', /^\/assistant\/messages$/, 'assistant-normal'],
  ['POST', /^\/estimates\/\d+\/true-cost$/, 'true-cost'],
  ['POST', /^\/estimates\/\d+\/review$/, 'review'],
  ['GET', /^\/estimates\/track-record/, 'track-record'],
  ['POST', /^\/estimates$/, 'estimate'],
  ['POST', /^\/compare$/, 'compare'],
  ['POST', /^\/bill-checks$/, 'bill-check'],
  ['GET', /^\/plans\/\d+$/, 'plan-detail'],
  ['GET', /^\/plans$/, 'plans'],
  ['POST', /^\/plans\/from-estimate\/\d+$/, 'plan-detail'],
  ['GET', /^\/reminders\/upcoming$/, 'reminders-upcoming'],
  ['GET', /^\/home\/recommendations$/, 'home-recommendations'],
  ['POST', /^\/reports\/summarize$/, 'report-summary'],
  ['GET', /^\/admin\/services/, 'admin-services'],
  ['GET', /^\/admin\/audit/, 'admin-audit'],
  ['GET', /^\/model\/metrics$/, 'model-metrics'],
  ['GET', /^\/health$/, 'health'],
]

let adminFacilityState: any | null = null
let adminServicesState: any[] | null = null
let nextAdminServiceId = 2
// Endpoints in the contract that the backend does not serve yet: always answered from mocks.
// Delete a line as soon as its endpoint is live.
const NOT_LIVE: [string, RegExp][] = [
  ['GET', /^\/estimates\/track-record$/],
  ['POST', /^\/estimates\/\d+\/review$/],
]

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string, public field?: string) {
    super(message)
  }
}

async function fromMock<T>(method: string, path: string, body?: unknown): Promise<T> {
  // Lets you see the emergency screen with mocks: any message containing "chest pain" or "\u0938\u0940\u0928\u0947".
  if (path === '/assistant/messages' && typeof body === 'object' && body && 'message' in body) {
    const msg = String((body as { message: string }).message).toLowerCase()
    if (msg.includes('chest pain') || msg.includes('\u0938\u0940\u0928\u0947')) {
      const m = (await mockFiles['../mocks/assistant-emergency.json']()) as { default: T }
      return m.default
    }
    // The sample reply follows the chosen language, like the real backend.
    if ((body as { language?: string }).language === 'en') {
      const m = (await mockFiles['../mocks/assistant-normal-en.json']()) as { default: T }
      return m.default
    }
  }
  // In-memory mock CRUD for Admin Facility
  if (path.split('?')[0] === '/admin/facility') {
    if (adminFacilityState === null) {
      const initial = (await mockFiles['../mocks/facility-detail.json']()) as { default: any }
      const saved = localStorage.getItem('parakh-admin-facility')
      try {
        adminFacilityState = saved ? JSON.parse(saved) : { ...initial.default }
      } catch {
        adminFacilityState = { ...initial.default }
      }
    }

    await new Promise((r) => setTimeout(r, 300))

    if (method === 'GET') return adminFacilityState as T

    if (method === 'PUT') {
      const input = body as any

      if (!input?.name?.trim() || !input?.city?.trim() || !Array.isArray(input?.specialties)) {
        throw new ApiError(400, 'VALIDATION_ERROR', 'Please complete the required facility fields.')
      }

      adminFacilityState = { ...adminFacilityState, ...input }
      localStorage.setItem('parakh-admin-facility', JSON.stringify(adminFacilityState))
      return adminFacilityState as T
    }
  }
  // In-memory mock CRUD for Admin Services
  if (path.split('?')[0].startsWith('/admin/services')) {
    if (adminServicesState === null) {
      const initial = (await mockFiles['../mocks/admin-services.json']()) as { default: any[] }
      adminServicesState = initial.default.map((item, index) => ({
        ...item,
        id: index + 1,
      }))
      nextAdminServiceId = adminServicesState.length + 1
    }

    const cleanPath = path.split('?')[0]
    const idMatch = cleanPath.match(/^\/admin\/services\/(\d+)$/)

    if (method === 'GET') return adminServicesState as T

    const input = body as any
    if (method === 'POST' || method === 'PUT') {
      if (!input?.procedureCode?.trim() || !input?.roomCategory ||
          input.priceLow === '' || input.priceLow == null ||
          input.priceHigh === '' || input.priceHigh == null ||
          !Number.isFinite(Number(input.priceLow)) ||
          !Number.isFinite(Number(input.priceHigh))) {
        throw new ApiError(400, 'VALIDATION_ERROR', 'Please complete all fields.')
      }

      if (Number(input.priceHigh) < Number(input.priceLow)) {
        throw new ApiError(400, 'VALIDATION_ERROR', 'Maximum price cannot be lower than minimum price.')
      }

      const saved = {
        ...input,
        priceLow: Number(input.priceLow),
        priceHigh: Number(input.priceHigh),
        id: method === 'POST' ? nextAdminServiceId++ : Number(idMatch?.[1]),
        updatedAt: new Date().toISOString(),
      }

      if (method === 'POST') {
        adminServicesState.push(saved)
        return saved as T
      }

      const index = adminServicesState.findIndex(item => item.id === saved.id)
      if (index === -1) throw new ApiError(404, 'NOT_FOUND', 'Service not found.')
      adminServicesState[index] = saved
      return saved as T
    }

    if (method === 'DELETE' && idMatch) {
      const index = adminServicesState.findIndex(item => item.id === Number(idMatch[1]))
      if (index === -1) throw new ApiError(404, 'NOT_FOUND', 'Service not found.')
      adminServicesState.splice(index, 1)
      return undefined as T
    }
  }
  const route = MOCK_ROUTES.find(([m, re]) => m === method && re.test(path.split('?')[0]))
  if (!route) throw new ApiError(404, 'NOT_FOUND', `No mock for ${method} ${path}`)
  const loader = mockFiles[`../mocks/${route[2]}.json`]
  const mod = (await loader()) as { default: T }
  await new Promise((r) => setTimeout(r, 300)) // feel the loading states
  if (path === "/bill-checks" && method === "POST") {
    const sample = mod.default as any
    const input = ((body as any)?.items ?? []).slice(0, 60)

    const items = input.map((line: any) => {
      const matched = sample.items.find(
        (item: any) => item.text.toLowerCase() === line.text.trim().toLowerCase(),
      )

      if (!matched || matched.benchmarkHigh == null) {
        return {
          text: line.text,
          amount: line.amount,
          matchedCode: matched?.matchedCode ?? null,
          matchedName: matched?.matchedName ?? null,
          benchmarkLow: matched?.benchmarkLow ?? null,
          benchmarkHigh: matched?.benchmarkHigh ?? null,
          status: "UNKNOWN",
          question: "Ask for an itemised bill.",
        }
      }

      const amount = Number(line.amount)
      const high = matched.benchmarkHigh
      const status = amount > high * 1.5 ? "VERY_HIGH" : amount > high ? "HIGH" : "FAIR"

      return {
        ...matched,
        text: line.text,
        amount,
        status,
        question: status === "VERY_HIGH"
          ? "Please review this charge; it is significantly above the usual range."
          : status === "HIGH"
            ? "Please explain why this charge is above the usual range."
            : null,
      }
    })

    return {
      ...sample,
      totalBilled: items.reduce((sum: number, item: any) => sum + item.amount, 0),
      items,
      summary: {
        fair: items.filter((item: any) => item.status === "FAIR").length,
        high: items.filter((item: any) => item.status === "HIGH").length,
        veryHigh: items.filter((item: any) => item.status === "VERY_HIGH").length,
        unknown: items.filter((item: any) => item.status === "UNKNOWN").length,
        possibleExtra: items.reduce(
          (sum: number, item: any) =>
            sum + (item.benchmarkHigh != null ? Math.max(0, item.amount - item.benchmarkHigh) : 0),
          0,
        ),
      },
    } as T
  }
  return mod.default
}

export async function api<T>(path: string, opts: { method?: string; body?: unknown } = {}): Promise<T> {
  const method = opts.method ?? 'GET'
  if (USE_MOCKS || NOT_LIVE.some(([m, re]) => m === method && re.test(path.split('?')[0]))) {
    return fromMock<T>(method, path, opts.body)
  }

  const token = localStorage.getItem('parakh.token')
  const res = await fetch(BASE + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      'Accept-Language': localStorage.getItem('parakh.lang') ?? 'hi',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: opts.body === undefined ? undefined : JSON.stringify(opts.body),
  })
  if (res.status === 204) return undefined as T
  const data = await res.json().catch(() => null)
  if (!res.ok) {
    const e = (data as ApiErrorBody | null)?.error
    throw new ApiError(res.status, e?.code ?? 'INTERNAL', e?.message ?? res.statusText, e?.field)
  }
  return data as T
}




