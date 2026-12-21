import type { ButtonHTMLAttributes } from 'react'
import { useTranslation } from 'react-i18next'

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: 'primary' | 'secondary' | 'outline' | 'danger'
  loading?: boolean
}

export default function Button({
  children,
  variant = 'primary',
  loading = false,
  disabled,
  className = '',
  ...props
}: ButtonProps) {
  const { t } = useTranslation()
  const base =
    'inline-flex min-h-11 items-center justify-center gap-2 rounded-xl px-4 py-2 text-sm font-semibold transition-colors disabled:cursor-not-allowed disabled:opacity-50'

  const variants = {
    primary: 'bg-primary text-white hover:bg-teal-800',
    secondary: 'bg-accent text-slate-900 hover:bg-amber-400',
    outline: 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-100',
    danger: 'bg-danger text-white hover:bg-red-700',
  }

  return (
    <button
      className={`${base} ${variants[variant]} ${className}`}
      disabled={disabled || loading}
      {...props}
    >
      {loading ? t('patient.wait') : children}
    </button>
  )
}
