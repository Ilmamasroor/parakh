import { useState } from 'react'
import { createWorker } from 'tesseract.js'
import { api } from '../../api/client'

type ReportResult = {
  summary: string
  valuesOutsideRange: {
    test: string
    value: string
    normalRange: string
  }[]
  disclaimer: string
}

export default function Report() {
  const [text, setText] = useState('')
  const [result, setResult] = useState<ReportResult | null>(null)
  const [loading, setLoading] = useState(false)
  const [message, setMessage] = useState('')
  const [fileName, setFileName] = useState('')

  async function handleUpload(file?: File) {
    if (!file) return

    if (!file.type.startsWith('image/')) {
      setMessage('Please upload an image file.')
      return
    }

    setLoading(true)
    setMessage('')
    setResult(null)
    setFileName(file.name)

    let worker: Awaited<ReturnType<typeof createWorker>> | undefined

    try {
      worker = await createWorker('eng')
      const { data } = await worker.recognize(file)
      setText(data.text.trim())
      setMessage(data.text.trim() ? 'Text extracted successfully.' : 'No text detected. Try another image.')
    } catch {
      setMessage('Unable to read the report. Please try again.')
    } finally {
      if (worker) await worker.terminate()
      setLoading(false)
    }
  }

  async function handleSummarize() {
    if (!text.trim()) {
      setMessage('Please upload a report or enter report text.')
      return
    }

    setLoading(true)
    setMessage('')
    setResult(null)

    try {
      const data = await api<ReportResult>('/reports/summarize', {
        method: 'POST',
        body: {
          text: text.trim(),
          language: localStorage.getItem('parakh.lang') ?? 'en',
        },
      })

      setResult(data)
    } catch {
      setMessage('Unable to summarize the report. Please try again.')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6 px-4 py-8">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Report Summary</h1>
        <p className="mt-2 text-sm text-slate-600">
          Upload your lab report to extract and review its information.
        </p>
      </div>

      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
        <label className="block text-sm font-semibold text-slate-700">
          Upload Lab Report (Image)
        </label>
        <input
          type="file"
          accept="image/*"
          onChange={(event) => handleUpload(event.target.files?.[0])}
          className="mt-3 block w-full rounded-lg border border-slate-300 p-3 text-sm"
        />

        {fileName && (
          <p className="mt-2 text-xs text-slate-500">Selected: {fileName}</p>
        )}

        {loading && (
          <p className="mt-3 text-sm text-primary">Processing report...</p>
        )}

        <label className="mt-5 block text-sm font-semibold text-slate-700">
          Extracted Report Text
        </label>
        <textarea
          value={text}
          onChange={(event) => {
            setText(event.target.value)
            setResult(null)
          }}
          rows={7}
          placeholder="Extracted report text will appear here. You can also enter it manually."
          className="mt-2 w-full rounded-lg border border-slate-300 p-3 text-sm outline-none focus:border-primary"
        />

        {message && (
          <p role="status" className="mt-3 text-sm text-slate-600">
            {message}
          </p>
        )}

        <button
          type="button"
          onClick={handleSummarize}
          disabled={loading || !text.trim()}
          className="mt-4 w-full rounded-lg bg-primary px-5 py-3 font-semibold text-white transition hover:opacity-90 disabled:cursor-not-allowed disabled:opacity-50"
        >
          {loading ? 'Please wait...' : 'Summarize Report'}
        </button>
      </section>

      {result && (
        <section className="space-y-4 rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <h2 className="text-xl font-bold text-slate-900">Report Summary</h2>

          <p className="rounded-lg bg-slate-50 p-4 text-sm leading-6 text-slate-700">
            {result.summary}
          </p>

          <h3 className="font-semibold text-slate-900">
            Values Outside Normal Range
          </h3>

          {result.valuesOutsideRange.length ? (
            <div className="space-y-3">
              {result.valuesOutsideRange.map((item, index) => (
                <div
                  key={`${item.test}-${index}`}
                  className="rounded-lg border border-amber-200 bg-amber-50 p-4"
                >
                  <p className="font-semibold text-slate-900">{item.test}</p>
                  <p className="mt-1 text-sm text-slate-700">
                    Value: {item.value}
                  </p>
                  <p className="text-sm text-slate-600">
                    Normal range: {item.normalRange}
                  </p>
                </div>
              ))}
            </div>
          ) : (
            <p className="text-sm text-slate-600">
              No values outside the provided normal ranges were reported.
            </p>
          )}

          <p className="rounded-lg bg-blue-50 p-4 text-sm text-blue-800">
            {result.disclaimer}
          </p>
        </section>
      )}
    </div>
  )
}
