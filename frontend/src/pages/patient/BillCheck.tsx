import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { createWorker } from 'tesseract.js'
import { api } from '../../api/client'
import type { BillCheck as BillCheckType, BillStatus } from '../../api/types'

type BillLine = {
  text: string
  amount: number
}

const statusStyles: Record<BillStatus, string> = {
  FAIR: 'bg-green-100 text-green-700',
  HIGH: 'bg-amber-100 text-amber-700',
  VERY_HIGH: 'bg-red-100 text-red-700',
  UNKNOWN: 'bg-slate-100 text-slate-600',
}

export default function BillCheck() {
  const { t } = useTranslation()
  const [lines, setLines] = useState<BillLine[]>([])
  const [hospitalCategory, setHospitalCategory] = useState('PRIVATE_STANDARD')
  const [message, setMessage] = useState('')
  const [result, setResult] = useState<BillCheckType | null>(null)
  const [ocrLoading, setOcrLoading] = useState(false)

  const mutation = useMutation({
    mutationFn: () =>
      api<BillCheckType>('/bill-checks', {
        method: 'POST',
        body: {          hospitalCategory,
          items: lines,
        },
      }),
    onSuccess: (data) => setResult(data),
    onError: () => setMessage(t('common.error')),
  })

  async function handleUpload(file?: File) {
    if (!file) return

    if (file.type === 'application/pdf') {
      setMessage(t('billCheck.pdfUnsupported'))
      return
    }

    if (!file.type.startsWith('image/')) {
      setMessage(t('billCheck.imageOnly'))
      return
    }

    setOcrLoading(true)
    setMessage('')
    setResult(null)

    try {
      const worker = await createWorker('eng')
      const { data } = await worker.recognize(file)
      await worker.terminate()

      const extracted: BillLine[] = data.text
        .split('\n')
        .map((line) => line.trim())
        .filter(Boolean)
        .map((line) => {
          const match = line.match(/(?:\u20B9|Rs\.?|INR)?\s*([\d,]+(?:\.\d{1,2})?)\s*$/i)
          if (!match) return null

          return {
            text: line.replace(match[0], '').trim(),
            amount: Number(match[1].replace(/,/g, '')),
          }
        })
        .filter((item): item is BillLine => Boolean(item && item.text && item.amount > 0))
        .slice(0, 60)

      setLines(extracted)
      setMessage(
        extracted.length
          ? `${extracted.length} ${t('billCheck.extracted')}`
          : t('billCheck.noDetected'),
      )
    } catch {
      setMessage(t('billCheck.readError'))
    } finally {
      setOcrLoading(false)
    }
  }

  function updateLine(index: number, field: keyof BillLine, value: string) {
    setResult(null)
    setLines((previous) =>
      previous.map((line, i) =>
        i === index
          ? {
              ...line,
              [field]: field === 'amount' ? Number(value) : value,
            }
          : line,
      ),
    )
  }

  function addLine() {
    setResult(null)
    setLines((previous) =>
      previous.length >= 60 ? previous : [...previous, { text: '', amount: 0 }],
    )
  }

  function removeLine(index: number) {
    setResult(null)
    setLines((previous) => previous.filter((_, i) => i !== index))
  }

  const total = lines.reduce((sum, line) => sum + line.amount, 0)

  return (
    <section className="space-y-5">
      <div>
        <h1 className="text-2xl font-bold">{t('billCheck.title')}</h1>
        <p className="mt-1 text-sm text-slate-600">
          {t('billCheck.description')}
        </p>
      </div>

      <div className="rounded-xl border bg-white p-5">
        <label htmlFor="bill-upload" className="mb-2 block font-semibold">{t('billCheck.upload')}</label>
        <input
          type="file"
          accept="image/*,.pdf"
          onChange={(event) => handleUpload(event.target.files?.[0])}
          className="w-full rounded-lg border p-3 text-sm"
        />
        {ocrLoading && <p className="mt-3 text-sm text-primary">{t('billCheck.reading')}</p>}
        {message && <p className="mt-3 text-sm text-slate-600">{message}</p>}
      </div>

      <div className="rounded-xl border bg-white p-5">
        <div className="mb-4">
          <label htmlFor="hospital-category" className="mb-2 block font-semibold">
            Hospital type
          </label>
          <select
            id="hospital-category"
            value={hospitalCategory}
            onChange={(event) => setHospitalCategory(event.target.value)}
            className="w-full rounded-lg border p-3 text-sm"
          >
            <option value="GOVT">Government</option>
            <option value="TRUST">Trust</option>
            <option value="PRIVATE_STANDARD">Private Standard</option>
            <option value="PRIVATE_PREMIUM">Private Premium</option>
          </select>
        </div>
        <div className="mb-4 flex items-center justify-between">
          <h2 className="font-semibold">{t('billCheck.items')}</h2>
          <button
            onClick={addLine}
            className="rounded-lg bg-primary px-4 text-sm font-medium text-white"
          >
            {`+ ${t('billCheck.add')}`}
          </button>
        </div>

        {lines.length === 0 && (
          <p className="text-sm text-slate-500">
            {t('billCheck.empty')}
          </p>
        )}

        <div className="space-y-3">
          {lines.map((line, index) => (
            <div key={index} className="flex flex-wrap gap-2">
              <input
                value={line.text}
                onChange={(event) => updateLine(index, 'text', event.target.value)}
                aria-label={`${t("billCheck.descriptionPlaceholder")} ${index + 1}`}
                placeholder={t("billCheck.descriptionPlaceholder")}
                className="min-w-0 flex-1 rounded-lg border p-3 text-sm"
              />
              <input
                type="number"
                min="0"
                value={line.amount || ''}
                onChange={(event) => updateLine(index, 'amount', event.target.value)}
                placeholder={`Amount ${String.fromCharCode(0x20B9)}`}
                className="w-28 rounded-lg border p-3 text-sm"
              />
              <button
                onClick={() => removeLine(index)}
                className="rounded-lg px-3 text-sm text-red-600"
                aria-label={`${t("billCheck.remove")} ${line.text || index + 1}`}
              >
                Remove
              </button>
            </div>
          ))}
        </div>

        <div className="mt-5 flex justify-between border-t pt-4 font-semibold">
          <span>{t('billCheck.total')}</span>
          <span>{'\u20B9'}{total.toLocaleString('en-IN')}</span>
        </div>

        <button
          disabled={!lines.length || lines.some((line) => !line.text.trim() || line.amount <= 0) || mutation.isPending}
          onClick={() => {
            setMessage('')
            setResult(null)
            mutation.mutate()
          }}
          className="mt-5 w-full rounded-lg bg-primary px-4 py-3 font-semibold text-white disabled:cursor-not-allowed disabled:opacity-50"
        >
          {mutation.isPending ? t('billCheck.checking') : t('billCheck.verify')}
        </button>
      </div>

      {result && (
        <div className="space-y-4">
          <div className="rounded-xl border bg-white p-5">
            <h2 className="font-bold">{t('billCheck.summary')}</h2>
            <p className="mt-2 text-xl font-bold">
              {'\u20B9'}{result.totalBilled.toLocaleString('en-IN')}
            </p>
            <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
              {(['fair', 'high', 'veryHigh', 'unknown'] as const).map((key) => (
                <div key={key} className="rounded-lg bg-slate-50 p-3">
                  <p className="text-xl font-bold">{result.summary[key]}</p>
                  <p className="text-xs text-slate-600">{t(`billCheck.${key}`)}</p>
                </div>
              ))}
            </div>
          </div>

          {result.items.map((item, index) => (
            <div key={index} className="rounded-xl border bg-white p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h3 className="font-semibold">{item.text}</h3>
                <span className={`rounded-full px-3 py-1 text-xs font-semibold ${statusStyles[item.status]}`}>
                  {t(`bill.${item.status}`)}
                </span>
              </div>

              <p className="mt-2 text-sm">
                Billed: {'\u20B9'}{item.amount.toLocaleString('en-IN')}
              </p>

              {item.benchmarkLow !== null && item.benchmarkHigh !== null && (
                <p className="mt-1 text-sm text-slate-600">
                  Usual range: {'\u20B9'}{item.benchmarkLow.toLocaleString('en-IN')} {'\u2013'} {'\u20B9'}
                  {item.benchmarkHigh.toLocaleString('en-IN')}
                </p>
              )}

              {item.question && (
                <p className="mt-3 rounded-lg bg-amber-50 p-3 text-sm text-amber-800">
                  {t('billCheck.suggested')}: {item.question}
                </p>
              )}
            </div>
          ))}

          <p className="text-xs text-slate-500">
            {t('billCheck.disclaimer')}
          </p>
        </div>
      )}
    </section>
  )
}

