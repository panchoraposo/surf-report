import { useEffect, useMemo, useState } from 'react'
import { listSpots, getSpotForecast } from '../lib/api'
import type { SpotForecastResponse, SpotSummary } from '../lib/types'
import { SpotCard } from '../components/SpotCard'

export function DashboardPage() {
  const [spots, setSpots] = useState<SpotSummary[] | null>(null)
  const [forecasts, setForecasts] = useState<Record<string, SpotForecastResponse>>({})
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false
    listSpots()
      .then((s) => {
        if (cancelled) return
        setSpots(s)
      })
      .catch((e: unknown) => setError(e instanceof Error ? e.message : String(e)))
    return () => {
      cancelled = true
    }
  }, [])

  useEffect(() => {
    if (!spots) return
    let cancelled = false

    ;(async () => {
      for (const spot of spots) {
        try {
          const f = await getSpotForecast(spot.id, 72)
          if (cancelled) return
          setForecasts((prev) => ({ ...prev, [spot.id]: f }))
        } catch (e: unknown) {
          if (cancelled) return
          setError(e instanceof Error ? e.message : String(e))
          return
        }
      }
    })()

    return () => {
      cancelled = true
    }
  }, [spots])

  const cards = useMemo(() => {
    if (!spots) return []
    return spots.map((s) => ({
      spot: s,
      forecast: forecasts[s.id] ?? null,
    }))
  }, [spots, forecasts])

  return (
    <div>
      <div className="flex items-end justify-between gap-6">
        <div>
          <h1 className="text-4xl md:text-5xl font-semibold tracking-tight">Pronóstico de olas — Chile</h1>
          <p className="mt-3 text-slate-300 max-w-2xl">
            Dashboard para demo en OpenShift: WW3→Kafka→Quarkus→Postgres (+ scoring). Esta vista calcula un score heurístico
            desde el forecast (MVP).
          </p>
        </div>
        <div className="hidden md:block text-right text-sm text-slate-300">
          <div>API</div>
          <div className="text-slate-100 font-semibold">{import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080'}</div>
        </div>
      </div>

      {error && (
        <div className="mt-6 rounded-2xl border border-rose-400/20 bg-rose-500/10 p-4 text-rose-100">
          <div className="font-semibold">Error</div>
          <div className="mt-1 text-sm opacity-90">{error}</div>
        </div>
      )}

      {!spots && !error && (
        <div className="mt-10 glass rounded-2xl p-6 text-slate-200">Cargando spots…</div>
      )}

      {spots && (
        <div className="mt-8 grid grid-cols-1 md:grid-cols-2 gap-6">
          {cards.map((c) => (
            <SpotCard key={c.spot.id} spot={c.spot} forecast={c.forecast} />
          ))}
        </div>
      )}
    </div>
  )
}

