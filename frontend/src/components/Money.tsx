// The only way money is shown in the app: ₹ with Indian grouping, optional lakh short form.
const full = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 })

export function formatInr(amount: number, short = false): string {
  if (short && amount >= 100000) return `₹${(amount / 100000).toFixed(amount % 100000 === 0 ? 0 : 1)}L`
  if (short && amount >= 1000) return `₹${Math.round(amount / 1000)}k`
  return full.format(amount)
}

export default function Money({ amount, short = false }: { amount: number; short?: boolean }) {
  return <span className="tabular-nums">{formatInr(amount, short)}</span>
}
