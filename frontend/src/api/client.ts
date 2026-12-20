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

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string, public field?: string) {
    super(message)
  }
}

async function fromMock<T>(method: string, path: string, body?: unknown): Promise<T> {
  // Lets you see the emergency screen with mocks: any message containing "chest pain" or "सीने".
  if (path === '/assistant/messages' && typeof body === 'object' && body && 'message' in body) {
    const msg = String((body as { message: string }).message).toLowerCase()
    if (msg.includes('chest pain') || msg.includes('सीने')) {
      const m = (await mockFiles['../mocks/assistant-emergency.json']()) as { default: T }
      return m.default
    }
  }
  const route = MOCK_ROUTES.find(([m, re]) => m === method && re.test(path.split('?')[0]))
  if (!route) throw new ApiError(404, 'NOT_FOUND', `No mock for ${method} ${path}`)
  const loader = mockFiles[`../mocks/${route[2]}.json`]
  const mod = (await loader()) as { default: T }
  await new Promise((r) => setTimeout(r, 300)) // feel the loading states
  return mod.default
}

export async function api<T>(path: string, opts: { method?: string; body?: unknown } = {}): Promise<T> {
  const method = opts.method ?? 'GET'
  if (USE_MOCKS) return fromMock<T>(method, path, opts.body)

  const token = localStorage.getItem('parakh.token')
  const res = await fetch(BASE + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      'Accept-Language': localStorage.getItem('parakh.lang') ?? 'en',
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
