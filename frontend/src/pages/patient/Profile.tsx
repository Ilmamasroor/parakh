// Owner: Muneeba. Consented health profile + "Delete my data" (DPDP-aligned).
import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api, ApiError } from '../../api/client'
import type { Profile as ProfileT } from '../../api/types'
import Button from '../../components/Button'
import Icon from '../../components/Icon'
import { ErrorState, Loading, LoginNeeded, PageTitle, Segmented, Select } from '../../components/ui'
import { CITIES, formatDate, isLoggedIn, logout, useLang } from '../../lib/patient'

const AGES = ['0-17', '18-39', '40-59', '60+'] as const
type Yes = 'yes' | 'no' | 'unknown'

interface Me { user: { email: string; role: string } }

export default function Profile() {
  const { t } = useTranslation()
  const lang = useLang()
  const navigate = useNavigate()
  const qc = useQueryClient()
  const logged = isLoggedIn()
  const me = useQuery({ queryKey: ['me'], enabled: logged, queryFn: () => api<Me>('/me') })
  const prof = useQuery({ queryKey: ['profile'], enabled: logged, queryFn: async () => (await api<ProfileT | undefined>('/me/profile')) ?? null })

  const [consent, setConsent] = useState(false)
  const [age, setAge] = useState<string>('40-59')
  const [city, setCity] = useState('Vidisha')
  const [card, setCard] = useState<Yes>('unknown')
  const [note, setNote] = useState('')
  const [confirmDelete, setConfirmDelete] = useState(false)
  const [saved, setSaved] = useState(false)

  useEffect(() => {
    const p = prof.data
    if (!p) return
    setConsent(!!p.consentAt)
    if (p.ageBand) setAge(p.ageBand)
    if (p.homeCity) setCity(p.homeCity)
    setCard(p.hasPmjayCard == null ? 'unknown' : p.hasPmjayCard ? 'yes' : 'no')
    setNote(p.conditionsNote ?? '')
  }, [prof.data])

  const save = useMutation({
    mutationFn: () => api<ProfileT>('/me/profile', {
      method: 'PUT',
      body: { consent, ageBand: age, homeCity: city, hasPmjayCard: card === 'unknown' ? null : card === 'yes', conditionsNote: note.trim() },
    }),
    onSuccess: (p) => {
      localStorage.setItem('parakh.homeCity', p.homeCity ?? city)
      if (p.hasPmjayCard != null) localStorage.setItem('parakh.pmjay', String(p.hasPmjayCard))
      qc.setQueryData(['profile'], p)
      setSaved(true)
    },
  })

  const removeProfile = useMutation({
    mutationFn: () => api('/me/profile', { method: 'DELETE' }),
    onSuccess: () => { qc.setQueryData(['profile'], null); setConsent(false); setNote('') },
  })

  const deleteAll = useMutation({
    mutationFn: () => api('/me', { method: 'DELETE' }),
    onSuccess: () => {
      logout()
      localStorage.removeItem('parakh.homeCity'); localStorage.removeItem('parakh.pmjay')
      qc.clear()
      navigate('/')
    },
  })

  if (!logged) return <><PageTitle title={t('nav.profile')} /><LoginNeeded text={t('patient.profile.loginText')} /></>
  if (prof.isLoading) return <Loading lines={4} />
  if (prof.isError) return <ErrorState onRetry={() => prof.refetch()} />

  const onSubmit = (e: FormEvent) => { e.preventDefault(); setSaved(false); save.mutate() }
  const consentError = save.error instanceof ApiError && save.error.code === 'CONSENT_REQUIRED'

  return (
    <div className="space-y-5">
      <PageTitle title={t('nav.profile')} subtitle={me.data?.user.email}
        action={<Button variant="outline" onClick={() => { logout(); qc.clear(); navigate('/') }}>{t('patient.profile.logout')}</Button>} />

      <form onSubmit={onSubmit} className="space-y-5 rounded-3xl bg-white p-5 shadow-sm ring-1 ring-slate-200">
        <div>
          <h2 className="text-lg font-semibold">{t('patient.profile.health')}</h2>
          <p className="text-[15px] text-slate-600">{t('patient.profile.why')}</p>
        </div>

        <label htmlFor="pf-consent" className={`flex gap-3 rounded-2xl p-4 text-[15px] ${consentError ? 'bg-red-50 ring-1 ring-red-300' : 'bg-primary/5'}`}>
          <input id="pf-consent" type="checkbox" checked={consent} onChange={(e) => setConsent(e.target.checked)} className="mt-0.5 h-5 w-5 flex-none accent-primary" />
          <span>
            <strong>{t('patient.profile.consent')}</strong>
            <span className="mt-1 block text-sm text-slate-600">{t('patient.profile.consentText')}</span>
            {prof.data?.consentAt && <span className="mt-1 block text-xs text-slate-500">{t('patient.profile.consentAt', { date: formatDate(prof.data.consentAt, lang, true) })}</span>}
          </span>
        </label>

        <fieldset disabled={!consent} className="space-y-4 disabled:opacity-50">
          <Segmented label={t('patient.profile.age')} value={age} onChange={setAge} options={AGES.map((a) => ({ value: a, label: a }))} />
          <Select id="pf-city" label={t('patient.tc.homeCity')} value={city} onChange={(e) => setCity(e.target.value)}>
            {CITIES.map((c) => <option key={c.name} value={c.name}>{lang === 'hi' ? c.hi : c.name}</option>)}
          </Select>
          <Segmented label={t('patient.profile.pmjay')} value={card} onChange={setCard}
            options={(['yes', 'no', 'unknown'] as const).map((v) => ({ value: v, label: t(`patient.profile.${v}`) }))} />
          <div className="space-y-1.5">
            <label htmlFor="pf-note" className="block text-sm font-medium text-slate-700">{t('patient.profile.note')}</label>
            <textarea id="pf-note" rows={2} maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} placeholder={t('patient.profile.notePlaceholder')}
              className="w-full rounded-xl border border-slate-300 px-3 py-2 text-base outline-none focus:border-primary focus:ring-2 focus:ring-primary/20" />
          </div>
        </fieldset>

        {consentError && <ErrorState message={t('patient.profile.consentRequired')} />}
        {save.isError && !consentError && <ErrorState />}
        {saved && <p role="status" className="flex items-center gap-2 text-sm font-medium text-emerald-700"><Icon name="check" className="h-4 w-4" />{t('patient.profile.saved')}</p>}
        <div className="flex flex-wrap gap-3">
          <Button type="submit" loading={save.isPending}>{t('patient.save')}</Button>
          {prof.data && <Button type="button" variant="outline" loading={removeProfile.isPending} onClick={() => removeProfile.mutate()}>{t('patient.profile.removeProfile')}</Button>}
        </div>
      </form>

      <section className="rounded-3xl border border-red-200 bg-white p-5">
        <h2 className="flex items-center gap-2 text-lg font-semibold text-red-700"><Icon name="trash" className="h-5 w-5" />{t('patient.profile.deleteTitle')}</h2>
        <p className="mt-1 text-[15px] text-slate-600">{t('patient.profile.deleteText')}</p>
        {!confirmDelete ? (
          <Button variant="outline" className="mt-4 border-red-300 text-red-700" onClick={() => setConfirmDelete(true)}>{t('patient.profile.deleteButton')}</Button>
        ) : (
          <div role="alert" className="mt-4 rounded-2xl bg-red-50 p-4">
            <p className="font-semibold text-red-800">{t('patient.profile.deleteConfirm')}</p>
            <div className="mt-3 flex flex-wrap gap-3">
              <Button variant="danger" loading={deleteAll.isPending} onClick={() => deleteAll.mutate()}>{t('patient.profile.deleteYes')}</Button>
              <Button variant="outline" onClick={() => setConfirmDelete(false)}>{t('patient.cancel')}</Button>
            </div>
            {deleteAll.isError && <ErrorState />}
          </div>
        )}
      </section>
    </div>
  )
}
