import type { HTMLAttributes, ReactNode } from 'react'

type CardProps = HTMLAttributes<HTMLDivElement> & {
  title?: string
  children: ReactNode
}

export default function Card({
  title,
  children,
  className = '',
  ...props
}: CardProps) {
  return (
    <div
      className={`rounded-xl border border-slate-200 bg-white p-4 shadow-sm ${className}`}
      {...props}
    >
      {title && (
        <h2 className="mb-3 text-lg font-semibold text-slate-900">
          {title}
        </h2>
      )}
      {children}
    </div>
  )
}
