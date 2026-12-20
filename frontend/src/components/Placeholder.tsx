import { useTranslation } from 'react-i18next'

// Temporary screen. Replace the whole component when you build the real one.
export default function Placeholder({ title, owner, route, notes }: { title: string; owner: string; route: string; notes: string }) {
  const { t } = useTranslation()
  return (
    <section className="rounded-xl border border-dashed border-slate-300 bg-white p-6">
      <h1 className="text-xl font-semibold">{title}</h1>
      <p className="mt-1 text-sm text-slate-500">{route} · {t('owner')}: {owner}</p>
      <p className="mt-3 text-sm">{t('todo')}: {notes}</p>
    </section>
  )
}
