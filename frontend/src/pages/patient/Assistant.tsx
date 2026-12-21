import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { api } from '../../api/client'
import type { AssistantReply } from '../../api/types'

type ReplyWithHelpline = AssistantReply & { helpline?: string }

interface ChatMessage {
  role: 'user' | 'assistant'
  text: string
  specialties?: AssistantReply['specialties']
}

export default function Assistant() {
  const { i18n } = useTranslation()
  const [message, setMessage] = useState('')
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [emergency, setEmergency] = useState<ReplyWithHelpline | null>(null)

  async function sendMessage(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const text = message.trim()
    if (!text || loading || text.length > 1000) return

    setMessages((previous) => [...previous, { role: 'user', text }])
    setMessage('')
    setError('')
    setLoading(true)

    try {
      const result = await api<ReplyWithHelpline>('/assistant/messages', {
        method: 'POST',
        body: { message: text, language: i18n.language === 'hi' ? 'hi' : 'en' },
      })

      if (result.emergency) {
        setEmergency(result)
      } else {
        setMessages((previous) => [
          ...previous,
          {
            role: 'assistant',
            text: result.reply,
            specialties: result.specialties,
          },
        ])
      }
    } catch {
      setError('Unable to get a response. Please try again.')
    } finally {
      setLoading(false)
    }
  }

  if (emergency) {
    return (
      <main className="min-h-[75vh] rounded-2xl bg-red-700 p-5 text-white">
        <div className="mx-auto max-w-2xl space-y-6 py-8">
          <div className="text-5xl" aria-hidden="true">⚠️</div>
          <h1 className="text-3xl font-bold">Emergency Alert</h1>
          <p className="text-lg">{emergency.reply}</p>
          <a
            href="tel:108"
            className="inline-flex w-full items-center justify-center rounded-xl bg-white px-6 py-4 text-xl font-bold text-red-700"
          >
            Call 108
          </a>

          {emergency.nearestEmergency && emergency.nearestEmergency.length > 0 && (
            <section className="space-y-3">
              <h2 className="text-xl font-semibold">Nearest Emergency Facilities</h2>
              {emergency.nearestEmergency.map((facility) => (
                <div key={facility.id} className="rounded-xl bg-white/15 p-4">
                  <p className="font-semibold">{facility.name}</p>
                  <p className="text-sm">{facility.distanceKm} km away</p>
                  <a
                    className="mt-2 inline-block underline"
                    href={`https://www.google.com/maps/search/?api=1&query=${facility.lat},${facility.lng}`}
                    target="_blank"
                    rel="noreferrer"
                  >
                    View location
                  </a>
                </div>
              ))}
            </section>
          )}

          {emergency.helpline && (
            <a
              href="tel:14416"
              className="block rounded-xl border border-white px-5 py-4 text-center font-semibold"
            >
              Tele-MANAS 14416
            </a>
          )}
          <button
            onClick={() => setEmergency(null)}
            className="text-sm underline"
          >
            Back to Assistant
          </button>
        </div>
      </main>
    )
  }

  return (
    <main className="mx-auto flex min-h-[70vh] max-w-3xl flex-col gap-4">
      <header>
        <h1 className="text-2xl font-bold text-slate-800">Parakh Assistant</h1>
        <p className="mt-1 text-sm text-slate-500">
          Ask health-related questions and find the right medical specialty.
        </p>
      </header>

      <section
        aria-live="polite"
        className="flex-1 space-y-4 rounded-2xl border bg-white p-4"
      >
        {messages.length === 0 && (
          <p className="py-10 text-center text-slate-500">
            Namaste! How can I help you today?
          </p>
        )}

        {messages.map((item, index) => (
          <div
            key={index}
            className={`max-w-[90%] rounded-2xl p-3 ${
              item.role === 'user'
                ? 'ml-auto bg-blue-700 text-white'
                : 'mr-auto bg-slate-100 text-slate-800'
            }`}
          >
            <p className="whitespace-pre-wrap">{item.text}</p>
            {item.specialties && item.specialties.length > 0 && (
              <div className="mt-3 flex flex-wrap gap-2">
                {item.specialties.map((specialty) => (
                  <Link
                    key={specialty.code}
                    to={`/discover?specialty=${encodeURIComponent(specialty.code)}`}
                    className="rounded-full border border-blue-300 bg-white px-3 py-1 text-sm font-medium text-blue-700"
                  >
                    {specialty.name}
                  </Link>
                ))}
              </div>
            )}
          </div>
        ))}

        {loading && <p className="text-sm text-slate-500">Assistant is typing...</p>}
        {error && <p role="alert" className="text-sm text-red-600">{error}</p>}
      </section>

      <form onSubmit={sendMessage} className="flex gap-2">
        <input
          value={message}
          onChange={(event) => setMessage(event.target.value.slice(0, 1000))}
          maxLength={1000}
          placeholder="Describe your concern..."
          aria-label="Your message"
          className="min-w-0 flex-1 rounded-xl border bg-white px-4 py-3 outline-none focus:border-blue-500"
        />
        <button
          type="submit"
          disabled={!message.trim() || loading}
          className="rounded-xl bg-blue-700 px-5 py-3 font-semibold text-white disabled:opacity-50"
        >
          Send
        </button>
      </form>

      <p className="text-center text-xs text-slate-500">
        This assistant does not provide a medical diagnosis. Please consult a qualified doctor.
      </p>
    </main>
  )
}
