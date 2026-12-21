// "Make my plan": builds a treatment plan from an estimate using the live /plans CRUD endpoints.
// Steps follow the procedure type (consult → tests → procedure → follow-ups) with typical gaps in days.
import type { TFunction } from 'i18next'
import { api } from '../api/client'
import type { Plan, Procedure } from '../api/types'
import { addDays, localDateTime } from './patient'

interface Step { key: string; offset: number }

function stepsFor(type: Procedure['type'] | undefined, stayDays: number): Step[] {
  if (type === 'CONSULT') return [{ key: 'consult', offset: 0 }, { key: 'followUp', offset: 14 }]
  if (type === 'TEST') return [{ key: 'test', offset: 0 }, { key: 'review', offset: 2 }]
  const after = 7 + Math.max(stayDays, 1)
  return [
    { key: 'consult', offset: 0 },
    { key: 'tests', offset: 2 },
    { key: 'procedure', offset: 7 },
    { key: 'followUp', offset: after + 7 },
    { key: 'followUp2', offset: after + 30 },
  ]
}

export async function makePlan(opts: {
  t: TFunction; estimateId: number; procedureName: string; type: Procedure['type'] | undefined
  stayDays: number; budget: number; startDate: string
}): Promise<Plan> {
  const { t, estimateId, procedureName, type, stayDays, budget, startDate } = opts
  const plan = await api<Plan>('/plans', { method: 'POST', body: { title: procedureName, estimateId, budget } })
  const steps = stepsFor(type, stayDays)

  for (const s of steps) {
    await api(`/plans/${plan.id}/items`, { method: 'POST', body: { title: t(`patient.step.${s.key}`, { name: procedureName }), dueDate: addDays(startDate, s.offset) } })
  }

  const main = steps.find((s) => s.key === 'procedure') ?? steps[0]
  const reminders = [
    { title: t('patient.reminder.documents'), date: addDays(startDate, Math.max(main.offset - 1, 0)), time: '18:00' },
    { title: t('patient.reminder.firstVisit'), date: startDate, time: '08:00' },
  ]
  if (main.key === 'procedure') reminders.push({ title: t('patient.reminder.fasting'), date: addDays(startDate, main.offset - 1), time: '21:00' })
  for (const r of reminders) {
    await api(`/plans/${plan.id}/reminders`, { method: 'POST', body: { title: r.title, remindAt: localDateTime(r.date, r.time) } })
  }
  return plan
}
