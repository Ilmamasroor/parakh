// Owner: Muneeba. Symptom → specialty chat (never a diagnosis). Red flags open the emergency overlay.
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useMutation } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api, ApiError } from '../../api/client'
import type { AssistantReply } from '../../api/types'
import EmergencyBanner from '../../components/EmergencyBanner'
import Icon from '../../components/Icon'
import { cityByName, useLang } from '../../lib/patient'

interface Msg { id: number; from: 'user' | 'bot'; text: string; reply?: AssistantReply; failed?: boolean }

// Minimal typing for the Web Speech API (not in TypeScript's DOM lib).
interface SpeechRec { lang: string; interimResults: boolean; start(): void; stop(): void
  onresult: ((e: { results: { 0: { transcript: string } }[] }) => void) | null; onend: (() => void) | null; onerror: (() => void) | null }
type SpeechCtor = new () => SpeechRec
const speechCtor = (): SpeechCtor | undefined => {
  const w = window as unknown as { SpeechRecognition?: SpeechCtor; webkitSpeechRecognition?: SpeechCtor }
  return w.SpeechRecognition ?? w.webkitSpeechRecognition
}

function useLocation(): { lat: number; lng: number } | null {
  const [pos, setPos] = useState<{ lat: number; lng: number } | null>(() => {
    const c = cityByName(localStorage.getItem('parakh.homeCity'))
    return c ? { lat: c.lat, lng: c.lng } : null
  })
  useEffect(() => {
    navigator.geolocation?.getCurrentPosition((p) => setPos({ lat: p.coords.latitude, lng: p.coords.longitude }), () => {}, { timeout: 8000, maximumAge: 600_000 })
  }, [])
  return pos
}

export default function Assistant() {
  const { t } = useTranslation()
  const lang = useLang()
  const [params] = useSearchParams()
  const [text, setText] = useState(params.get('q') ?? '')
  const [msgs, setMsgs] = useState<Msg[]>([])
  const [sessionId, setSessionId] = useState<number | null>(null)
  const [emergency, setEmergency] = useState<AssistantReply | null>(null)
  const [listening, setListening] = useState(false)
  const recRef = useRef<SpeechRec | null>(null)
  const endRef = useRef<HTMLDivElement>(null)
  const sentInitial = useRef(false)
  const loc = useLocation()

  const send = useMutation({
    mutationFn: (message: string) => api<AssistantReply>('/assistant/messages', {
      method: 'POST', body: { sessionId, message, language: lang, lat: loc?.lat, lng: loc?.lng },
    }),
    onSuccess: (reply) => {
      setSessionId(reply.sessionId)
      if (reply.emergency) setEmergency(reply)
      setMsgs((m) => [...m, { id: Date.now(), from: 'bot', text: reply.reply, reply }])
    },
    onError: (e) => {
      const msg = e instanceof ApiError && e.status === 429 ? t('patient.rateLimited') : t('common.error')
      setMsgs((m) => [...m, { id: Date.now(), from: 'bot', text: msg, failed: true }])
    },
  })

  const submit = (value: string) => {
    const message = value.trim().slice(0, 1000)
    if (!message || send.isPending) return
    setMsgs((m) => [...m, { id: Date.now(), from: 'user', text: message }])
    setText('')
    send.mutate(message)
  }

  // Coming from the Home search box with ?q=… sends it straight away.
  useEffect(() => {
    if (!sentInitial.current && params.get('q')) { sentInitial.current = true; submit(params.get('q') ?? '') }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  useEffect(() => { endRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' }) }, [msgs, send.isPending])

  const Speech = speechCtor()
  const toggleMic = () => {
    if (!Speech) return
    if (listening) { recRef.current?.stop(); return }
    const rec = new Speech()
    rec.lang = lang === 'hi' ? 'hi-IN' : 'en-IN'
    rec.interimResults = false
    rec.onresult = (e) => setText((prev) => `${prev} ${e.results[0][0].transcript}`.trim())
    rec.onend = () => setListening(false)
    rec.onerror = () => setListening(false)
    recRef.current = rec
    setListening(true)
    rec.start()
  }

  const onSubmit = (e: FormEvent) => { e.preventDefault(); submit(text) }
  const examples = [t('patient.ask.ex1'), t('patient.ask.ex2'), t('patient.ask.ex3')]

  return (
    <div className="flex flex-col">
      {emergency && <EmergencyBanner reply={emergency} onClose={() => setEmergency(null)} />}

      <div className="mb-4 flex items-start gap-2 rounded-2xl bg-amber-50 px-4 py-3 text-sm text-amber-900">
        <Icon name="info" className="mt-0.5 h-4 w-4 flex-none" />
        <p>{t('common.notDiagnosis')}</p>
      </div>

      {msgs.length === 0 && (
        <section className="rounded-3xl bg-white p-5 shadow-sm ring-1 ring-slate-200">
          <h1 className="text-2xl font-bold tracking-tight">{t('patient.ask.title')}</h1>
          <p className="mt-1 text-[15px] text-slate-600">{t('patient.ask.intro')}</p>
          <p className="mt-5 text-sm font-medium text-slate-500">{t('patient.ask.tryThese')}</p>
          <div className="mt-2 flex flex-col gap-2">
            {examples.map((ex) => (
              <button key={ex} onClick={() => submit(ex)} className="flex items-center justify-between rounded-xl border border-slate-200 px-4 text-left text-[15px] hover:border-primary hover:bg-primary/5">
                {ex}<Icon name="arrow" className="h-4 w-4 flex-none text-primary" />
              </button>
            ))}
          </div>
        </section>
      )}

      <ol className="space-y-3" aria-live="polite">
        {msgs.map((m) => (
          <li key={m.id} className={m.from === 'user' ? 'flex justify-end' : 'flex justify-start'}>
            {m.from === 'user' ? (
              <p className="max-w-[85%] rounded-2xl rounded-br-md bg-primary px-4 py-2.5 text-[15px] text-white">{m.text}</p>
            ) : (
              <BotBubble msg={m} onRetry={() => { const last = [...msgs].reverse().find((x) => x.from === 'user'); if (last) send.mutate(last.text) }} />
            )}
          </li>
        ))}
        {send.isPending && (
          <li className="flex" aria-label={t('patient.ask.typing')}>
            <span className="flex gap-1 rounded-2xl rounded-bl-md bg-white px-4 py-3.5 shadow-sm ring-1 ring-slate-200">
              {[0, 1, 2].map((i) => <span key={i} className="h-2 w-2 animate-bounce rounded-full bg-slate-400 motion-reduce:animate-none" style={{ animationDelay: `${i * 150}ms` }} />)}
            </span>
          </li>
        )}
      </ol>
      <div ref={endRef} className="h-24" />

      <form onSubmit={onSubmit} className="fixed inset-x-0 bottom-[calc(4rem+env(safe-area-inset-bottom))] z-30 border-t border-slate-200 bg-slate-50/95 backdrop-blur">
        <div className="mx-auto flex max-w-3xl items-end gap-2 px-4 py-2.5">
          {Speech && (
            <button type="button" onClick={toggleMic} aria-pressed={listening} aria-label={t('patient.ask.speak')}
              className={`flex h-12 w-12 flex-none items-center justify-center rounded-full ${listening ? 'animate-pulse bg-danger text-white motion-reduce:animate-none' : 'bg-white text-slate-700 ring-1 ring-slate-300'}`}>
              <Icon name="mic" />
            </button>
          )}
          <label htmlFor="ask-input" className="sr-only">{t('home.search')}</label>
          <textarea id="ask-input" rows={1} value={text} maxLength={1000}
            onChange={(e) => setText(e.target.value)}
            onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); submit(text) } }}
            placeholder={listening ? t('patient.ask.listening') : t('home.search')}
            className="max-h-32 min-h-12 flex-1 resize-none rounded-2xl border border-slate-300 bg-white px-4 py-3 text-base outline-none focus:border-primary focus:ring-2 focus:ring-primary/20" />
          <button type="submit" disabled={!text.trim() || send.isPending} aria-label={t('patient.ask.send')}
            className="flex h-12 w-12 flex-none items-center justify-center rounded-full bg-primary text-white disabled:opacity-40">
            <Icon name="send" />
          </button>
        </div>
      </form>
    </div>
  )
}

function BotBubble({ msg, onRetry }: { msg: Msg; onRetry: () => void }) {
  const { t } = useTranslation()
  const r = msg.reply
  if (r?.emergency) {
    return (
      <div className="max-w-[90%] rounded-2xl rounded-bl-md bg-red-50 px-4 py-3 text-[15px] text-red-900 ring-1 ring-red-200">
        <p className="font-semibold">{msg.text}</p>
        <a href="tel:108" className="mt-2 inline-flex items-center gap-1.5 rounded-xl bg-danger px-4 font-bold text-white"><Icon name="phone" className="h-4 w-4" />{t('emergency.call')}</a>
      </div>
    )
  }
  return (
    <div className={`max-w-[90%] rounded-2xl rounded-bl-md px-4 py-3 text-[15px] shadow-sm ring-1 ${msg.failed ? 'bg-red-50 ring-red-200' : 'bg-white ring-slate-200'}`}>
      <p className="whitespace-pre-line">{msg.text}</p>
      {msg.failed && <button onClick={onRetry} className="mt-1 text-sm font-semibold text-primary underline">{t('patient.retry')}</button>}

      {!!r?.specialties?.length && (
        <div className="mt-3 border-t border-slate-100 pt-3">
          <p className="text-xs font-medium text-slate-500">{t('patient.ask.seeSpecialist')}</p>
          <div className="mt-1.5 flex flex-wrap gap-2">
            {r.specialties.map((s) => (
              <Link key={s.code} to={`/discover?specialty=${s.code}`} className="inline-flex items-center gap-1.5 rounded-full bg-primary/10 px-3.5 text-sm font-semibold text-primary hover:bg-primary/15">
                <Icon name="map" className="h-4 w-4" />{s.name}
              </Link>
            ))}
          </div>
        </div>
      )}
      {r?.suggestedActions?.includes('ESTIMATE_COST') && (
        <Link to={`/estimate${r.specialties?.[0] ? `?specialty=${r.specialties[0].code}` : ''}`} className="mt-2 inline-flex items-center gap-1.5 rounded-full border border-slate-300 px-3.5 text-sm font-medium hover:border-primary">
          <Icon name="rupee" className="h-4 w-4" />{t('patient.ask.checkCost')}
        </Link>
      )}
      {r?.fallback && <p className="mt-2 text-xs text-slate-500">{t('patient.ask.fallback')}</p>}
    </div>
  )
}
