import { useEffect, useMemo, useState } from 'react'
import { API_BASE, getSpotContext, getSpotForecast, listSpots } from '../lib/api'
import type { SpotContextResponse, SpotForecastResponse, SpotSummary } from '../lib/types'
import { SpotCard } from '../components/SpotCard'

export function DashboardPage() {
  const [spots, setSpots] = useState<SpotSummary[] | null>(null)
  const [forecasts, setForecasts] = useState<Record<string, SpotForecastResponse>>({})
  const [contexts, setContexts] = useState<Record<string, SpotContextResponse>>({})
  const [error, setError] = useState<string | null>(null)
  const [refreshTick, setRefreshTick] = useState(0)
  const [lastRefreshAt, setLastRefreshAt] = useState<number | null>(null)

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
      setError(null)
      const results = await Promise.all(
        spots.map(async (spot) => {
          try {
            const [forecast, context] = await Promise.all([
              getSpotForecast(spot.id, 72),
              getSpotContext(spot.id, 48).catch(() => null),
            ])
            return { id: spot.id, forecast, context, error: null as string | null }
          } catch (e: unknown) {
            return {
              id: spot.id,
              forecast: null,
              context: null,
              error: e instanceof Error ? e.message : String(e),
            }
          }
        }),
      )
      if (cancelled) return
      setForecasts((prev) => {
        const next = { ...prev }
        for (const result of results) {
          if (result.forecast) next[result.id] = result.forecast
        }
        return next
      })
      setContexts((prev) => {
        const next = { ...prev }
        for (const result of results) {
          if (result.context) next[result.id] = result.context
        }
        return next
      })
      const failed = results.filter((result) => result.error)
      setError(failed.length ? failed.map((result) => `${result.id}: ${result.error}`).join(' · ') : null)
      if (results.some((result) => result.forecast)) setLastRefreshAt(Date.now())
    })()

    return () => {
      cancelled = true
    }
  }, [spots, refreshTick])

  useEffect(() => {
    const t = setInterval(() => setRefreshTick((x) => x + 1), 5 * 60_000)
    return () => clearInterval(t)
  }, [])

  const cards = useMemo(() => {
    if (!spots) return []
    return spots.map((s) => ({
      spot: s,
      forecast: forecasts[s.id] ?? null,
      context: contexts[s.id] ?? null,
    }))
  }, [spots, forecasts, contexts])

  return (
    <div>
      <div className="flex items-end justify-between gap-6">
        <div>
          <h1 className="text-4xl md:text-5xl font-semibold tracking-tight">Pronóstico de olas — Chile</h1>
          <p className="mt-3 text-slate-300 max-w-2xl">
            Dashboard para demo en OpenShift: WW3→Kafka→Quarkus→Postgres (+ scoring). Esta vista calcula un score heurístico
            desde el forecast (MVP).
          </p>
          <div className="mt-4 flex flex-wrap items-center gap-3 text-xs text-slate-300">
            <button
              onClick={() => setRefreshTick((x) => x + 1)}
              className="rounded-xl border border-white/10 bg-white/5 px-3 py-2 hover:bg-white/10 text-slate-100"
            >
              Refrescar
            </button>
            <div className="text-slate-400">
              Auto-refresh: <span className="text-slate-200">5 min</span>
              {lastRefreshAt ? (
                <>
                  {' '}
                  · Última actualización: <span className="text-slate-200 tabular-nums">{new Date(lastRefreshAt).toLocaleString()}</span>
                </>
              ) : null}
            </div>
          </div>
        </div>
        <div className="hidden md:block text-right text-sm text-slate-300">
          <div>API</div>
          <div className="text-slate-100 font-semibold">{API_BASE}</div>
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
            <SpotCard key={c.spot.id} spot={c.spot} forecast={c.forecast} context={c.context} />
          ))}
        </div>
      )}
    </div>
  )
}

