// Shown whenever the assistant returns emergency: true. Nothing else on screen competes with it.
import { useEffect, useRef } from 'react'
import { useTranslation } from 'react-i18next'
import type { AssistantReply } from '../api/types'
import Icon from './Icon'

export default function EmergencyBanner({ reply, onClose }: { reply: AssistantReply; onClose: () => void }) {
  const { t } = useTranslation()
  const callRef = useRef<HTMLAnchorElement>(null)
  const number = reply.callNumber ?? '108'

  useEffect(() => {
    callRef.current?.focus()
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  return (
    <div role="alertdialog" aria-modal="true" aria-labelledby="emergency-title" className="fixed inset-0 z-50 overflow-y-auto bg-danger text-white">
      <div className="mx-auto flex min-h-full max-w-md flex-col px-5 py-8">
        <span className="flex h-14 w-14 items-center justify-center rounded-full bg-white/15">
          <Icon name="phone" className="h-7 w-7" />
        </span>
        <h2 id="emergency-title" className="mt-4 text-3xl font-bold leading-tight">{t('emergency.title')}</h2>
        <p className="mt-2 text-lg text-white/90">{reply.reply}</p>

        <a ref={callRef} href={`tel:${number}`} className="mt-6 flex min-h-16 items-center justify-center gap-3 rounded-2xl bg-white text-2xl font-bold text-danger shadow-lg focus:outline-none focus:ring-4 focus:ring-white/60">
          <Icon name="phone" className="h-7 w-7" />
          {t('emergency.call')}
        </a>
        {reply.helpline && (
          <a href={`tel:${reply.helpline}`} className="mt-3 flex min-h-12 items-center justify-center rounded-2xl border-2 border-white/70 font-semibold">
            {t('patient.helpline', { number: reply.helpline })}
          </a>
        )}

        <h3 className="mt-8 text-sm font-semibold text-white/80">{t('emergency.nearest')}</h3>
        {reply.nearestEmergency?.length ? (
          <ul className="mt-2 space-y-2">
            {reply.nearestEmergency.slice(0, 3).map((f) => (
              <li key={f.id} className="rounded-2xl bg-white p-4 text-slate-900">
                <p className="font-semibold">{f.name}</p>
                <p className="text-sm text-slate-600">{t('patient.kmAway', { km: f.distanceKm.toFixed(1) })}</p>
                <div className="mt-3 flex gap-2">
                  <a href={`https://www.openstreetmap.org/directions?to=${f.lat},${f.lng}`} target="_blank" rel="noreferrer"
                    className="flex flex-1 items-center justify-center gap-1.5 rounded-xl bg-slate-100 text-sm font-semibold">
                    <Icon name="pin" className="h-4 w-4" />{t('patient.directions')}
                  </a>
                  {f.phone && (
                    <a href={`tel:${f.phone}`} className="flex flex-1 items-center justify-center gap-1.5 rounded-xl bg-slate-100 text-sm font-semibold">
                      <Icon name="phone" className="h-4 w-4" />{t('patient.callHospital')}
                    </a>
                  )}
                </div>
              </li>
            ))}
          </ul>
        ) : (
          <p className="mt-2 rounded-2xl bg-white/10 p-4 text-sm">{t('patient.noLocation')}</p>
        )}

        <button onClick={onClose} className="mt-auto pt-8 text-sm text-white/80 underline">{t('patient.emergencyClose')}</button>
      </div>
    </div>
  )
}
