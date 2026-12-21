import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { useTranslation } from 'react-i18next'
import { api, ApiError } from '../../api/client'
import Input from '../../components/Input'
import Button from '../../components/Button'

type LoginResponse = {
  token: string
  expiresIn: number
  user: {
    id: number
    email: string
    role: string
    language: string
    facilityId: number | null
  }
}

export default function Login() {
  const navigate = useNavigate()
  const { t } = useTranslation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    setLoading(true)

    try {
      const response = await api<LoginResponse>('/auth/login', {
        method: 'POST',
        body: { email, password },
      })

      if (!response.token) throw new Error('Login token was not received.')

      localStorage.setItem('parakh.token', response.token)
      navigate('/')
    } catch (err) {
      setError(
        err instanceof ApiError
          ? err.message
          : err instanceof Error
            ? err.message
            : t('common.error'),
      )
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="flex min-h-[70vh] items-center justify-center px-4 py-10">
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
        <h1 className="text-2xl font-bold text-slate-900">{t('auth.title')}</h1>
        <p className="mt-2 text-sm text-slate-600">{t('auth.subtitle')}</p>

        <form onSubmit={handleSubmit} className="mt-6 space-y-5">
          <Input
            label={t('auth.email')}
            type="email"
            name="email"
            placeholder={t('auth.emailPlaceholder')}
            autoComplete="email"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            required
          />

          <Input
            label={t('auth.password')}
            type="password"
            name="password"
            placeholder={t('auth.passwordPlaceholder')}
            autoComplete="current-password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            required
          />

          {error && (
            <p role="alert" className="text-sm text-danger">{error}</p>
          )}

          <Button type="submit" loading={loading} className="w-full">
            {t('auth.login')}
          </Button>
        </form>

        <p className="mt-5 text-center text-xs text-slate-500">
          Parakh Healthcare Navigator
        </p>
      </div>
    </div>
  )
}
