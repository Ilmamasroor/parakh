// Shown whenever the assistant returns emergency: true. Nothing else on screen competes with it.
import { useTranslation } from 'react-i18next'
import type { AssistantReply } from '../api/types'

export default function EmergencyBanner({ reply, onClose }: { reply: AssistantReply; onClose: () => void }) {
  const { t } = useTranslation()
  return (
    <div role="alertdialog" aria-label={t('emergency.title')} className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
      <div className="w-full max-w-md rounded-2xl bg-white p-6">
        <h2 className="text-xl font-bold text-danger">{t('emergency.title')}</h2>
        <a href="tel:108" className="mt-4 flex items-center justify-center rounded-xl bg-danger px-4 py-3 text-lg font-bold text-white">
          {t('emergency.call')}
        </a>
        <h3 className="mt-4 font-semibold">{t('emergency.nearest')}</h3>
        <ul className="mt-2 space-y-1">
          {reply.nearestEmergency?.map((f) => (
            <li key={f.id}>
              <a className="underline" href={`https://www.openstreetmap.org/directions?to=${f.lat},${f.lng}`} target="_blank" rel="noreferrer">
                {f.name}
              </a>{' '}
              · {f.distanceKm} km
            </li>
          ))}
        </ul>
        <button onClick={onClose} className="mt-4 text-sm text-slate-500 underline">OK</button>
      </div>
    </div>
  )
}
