import { useEffect, useMemo, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getSpotContext, getSpotForecast, getSpotWeekends, listSpots } from '../lib/api'
import type { SpotContextResponse, SpotForecastResponse, SpotSummary, WeekendForecastResponse } from '../lib/types'
import { HEADLINE_SCORE_LABEL, bestWindowForLevel, headlineWindow, pointsInHeadlineWindow, scorePoint, surfableWindows } from '../lib/surfScore'
import { Area, AreaChart, CartesianGrid, Line, ReferenceArea, ReferenceDot, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { WeekendForecast } from '../components/WeekendForecast'

function fmt(n: number | null | undefined, digits = 1) {
  if (n == null) return '—'
  return n.toFixed(digits)
}

function hourInTimeZone(ts: number, timeZone: string) {
  const h = new Intl.DateTimeFormat('en-US', { timeZone, hour: '2-digit', hour12: false }).format(new Date(ts))
  const n = Number.parseInt(h, 10)
  return Number.isFinite(n) ? n : new Date(ts).getHours()
}

function dateKeyInTimeZone(ts: number, timeZone: string) {
  // YYYY-MM-DD in a stable locale
  return new Intl.DateTimeFormat('en-CA', { timeZone, year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date(ts))
}

function degToCardinal(deg: number | null | undefined) {
  if (deg == null || Number.isNaN(deg)) return '—'
  const dirs = ['N', 'NNE', 'NE', 'ENE', 'E', 'ESE', 'SE', 'SSE', 'S', 'SSW', 'SW', 'WSW', 'W', 'WNW', 'NW', 'NNW']
  const idx = Math.round(((deg % 360) / 22.5)) % 16
  return dirs[(idx + 16) % 16]
}

function degToArrow(deg: number | null | undefined) {
  if (deg == null || Number.isNaN(deg)) return '—'
  // 8-way arrow for simplicity (wind coming *from*)
  const arrows = ['↑', '↗', '→', '↘', '↓', '↙', '←', '↖']
  const idx = Math.round(((deg % 360) / 45)) % 8
  return arrows[(idx + 8) % 8]
}

function WindDirectionStrip(props: { series: any[]; timeZone: string }) {
  const { series, timeZone } = props
  if (!series.length) return null
  const take = 8
  const step = Math.max(1, Math.floor(series.length / take))
  const sampled = series.filter((_, i) => i % step === 0).slice(0, take)
  const fmtStrip = new Intl.DateTimeFormat('es-CL', { timeZone, weekday: 'short', hour: '2-digit', minute: '2-digit' })

  return (
    <div className="mt-4 rounded-2xl border border-white/10 bg-white/5 px-4 py-3">
      <div className="text-xs text-slate-400">
        Dirección del viento (10m) · muestreo{' '}
        <span className="text-slate-500">(meteorológica: “viene desde” · horas locales)</span>
      </div>
      <div className="mt-3 grid grid-cols-4 gap-3 sm:grid-cols-8">
        {sampled.map((r) => {
          const wd = r.windDirection10m as number | null | undefined
          const ts = Number(r.ts)
          const label = Number.isFinite(ts) ? fmtStrip.format(new Date(ts)) : '—'
          return (
            <div key={String(r.ts)} className="text-center">
              <div className="text-[10px] text-slate-300 tabular-nums">{label}</div>
              <div className="mt-2 text-lg leading-none text-slate-100">{degToArrow(wd)}</div>
              <div className="mt-1 text-[11px] text-slate-200 tabular-nums">
                {degToCardinal(wd)} <span className="text-slate-400">({fmt(wd, 0)}°)</span>
              </div>
            </div>
          )
        })}
      </div>
    </div>
  )
}

function SimpleTooltip(props: any) {
  const { active, payload, label } = props
  if (!active || !payload?.length) return null
  const row = payload[0]?.payload ?? {}
  const ws = row.windSpeed10m as number | null | undefined
  const wd = row.windDirection10m as number | null | undefined
  const wg = row.windGusts10m as number | null | undefined
  const wavePower = row.wavePowerKwPerM as number | null | undefined
  const swellPower = row.swellPowerKwPerM as number | null | undefined
  const sc = row.score as number | null | undefined
  const scLabel = row.scoreLabel as string | null | undefined
  const reasons = (row.reasons as string[] | null | undefined) ?? []
  return (
    <div className="rounded-xl border border-white/10 bg-slate-950/90 px-4 py-3 text-xs text-slate-200">
      <div className="text-slate-100 font-semibold">{row.tLabelFull ?? String(label)}</div>
      <div className="mt-2 grid grid-cols-2 gap-x-4 gap-y-1">
        <div className="text-slate-400">Score</div>
        <div className="tabular-nums">
          {sc == null ? '—' : sc} {scLabel ? <span className="text-slate-400">({scLabel})</span> : null}
        </div>
        <div className="text-slate-400">Altura</div>
        <div className="tabular-nums">{fmt(row.thgt)} m</div>
        <div className="text-slate-400">Periodo</div>
        <div className="tabular-nums">{fmt(row.tper)} s</div>
        <div className="text-slate-400">Energía</div>
        <div className="tabular-nums">
          {swellPower != null ? `${fmt(swellPower, 1)} kW/m (swell)` : wavePower != null ? `${fmt(wavePower, 1)} kW/m` : '—'}
        </div>
        <div className="text-slate-400">Viento 10m</div>
        <div className="tabular-nums">
          {fmt(ws)} km/h · desde {degToArrow(wd)} {degToCardinal(wd)} ({fmt(wd, 0)}°)
        </div>
        <div className="text-slate-400">Ráfagas</div>
        <div className="tabular-nums">{fmt(wg)} km/h</div>
      </div>

      {reasons.length ? (
        <div className="mt-3 border-t border-white/10 pt-2">
          <div className="text-[10px] uppercase tracking-wide text-slate-400">Por qué</div>
          <div className="mt-1 space-y-1">
            {reasons.slice(0, 5).map((r) => (
              <div key={r} className="text-[11px] text-slate-200">
                - {r}
              </div>
            ))}
          </div>
        </div>
      ) : null}
    </div>
  )
}

export function SpotPage() {
  const { spotId } = useParams()
  const [spot, setSpot] = useState<SpotSummary | null>(null)
  const [forecast, setForecast] = useState<SpotForecastResponse | null>(null)
  const [weekends, setWeekends] = useState<WeekendForecastResponse | null>(null)
  const [context, setContext] = useState<SpotContextResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [tab, setTab] = useState<'timeline' | 'weekend'>('timeline')
  const [hours, setHours] = useState<number>(96)
  const [refreshTick, setRefreshTick] = useState(0)
  const [lastRefreshAt, setLastRefreshAt] = useState<number | null>(null)

  useEffect(() => {
    if (!spotId) return
    let cancelled = false
    ;(async () => {
      try {
        setError(null)
        const spots = await listSpots()
        const s = spots.find((x) => x.id === spotId) ?? null
        if (cancelled) return
        setSpot(s)
        const w = await getSpotWeekends(spotId, 4)
        if (cancelled) return
        setWeekends(w)
      } catch (e: unknown) {
        if (cancelled) return
        setError(e instanceof Error ? e.message : String(e))
      }
    })()
    return () => {
      cancelled = true
    }
  }, [spotId])

  useEffect(() => {
    if (!spotId) return
    let cancelled = false
    ;(async () => {
      try {
        setError(null)
        const f = await getSpotForecast(spotId, hours)
        if (cancelled) return
        setForecast(f)

        const c = await getSpotContext(spotId, hours)
        if (cancelled) return
        setContext(c)
        if (!cancelled) setLastRefreshAt(Date.now())
      } catch (e: unknown) {
        if (cancelled) return
        setError(e instanceof Error ? e.message : String(e))
      }
    })()
    return () => {
      cancelled = true
    }
  }, [spotId, hours, refreshTick])

  useEffect(() => {
    const t = setInterval(() => setRefreshTick((x) => x + 1), 5 * 60_000)
    return () => clearInterval(t)
  }, [])

  const timeZone = context?.timezone ?? 'America/Santiago'
  const fmtFullUi = useMemo(
    () =>
      new Intl.DateTimeFormat('es-CL', {
        timeZone,
        weekday: 'short',
        day: '2-digit',
        month: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
      }),
    [timeZone],
  )
  const fmtTimeUi = useMemo(
    () => new Intl.DateTimeFormat('es-CL', { timeZone, hour: '2-digit', minute: '2-digit' }),
    [timeZone],
  )

  const dayPoints = useMemo(() => {
    if (!forecast) return []
    const byDate = new Map<string, { sunrise: number; sunset: number }>()
    for (const d of context?.daylight?.days ?? []) {
      const sr = Date.parse(d.sunrise)
      const ss = Date.parse(d.sunset)
      if (Number.isFinite(sr) && Number.isFinite(ss)) {
        // buffer: avoid pre-dawn / last light
        byDate.set(d.date, { sunrise: sr + 20 * 60_000, sunset: ss - 20 * 60_000 })
      }
    }

    return forecast.points.filter((p) => {
      const ts = new Date(p.validTime).getTime()
      const k = dateKeyInTimeZone(ts, timeZone)
      const d = byDate.get(k)
      if (d) return ts >= d.sunrise && ts <= d.sunset
      // Fallback if daylight not available: 07:00–19:00 local (more conservative than 06:00)
      const h = hourInTimeZone(ts, timeZone)
      return h >= 7 && h <= 19
    })
  }, [forecast, timeZone, context])

  const series = useMemo(() => {
    if (!dayPoints.length) return []
    return dayPoints.map((p) => {
      const ts = new Date(p.validTime).getTime()
      const s = spot ? scorePoint(spot, p) : null
      return {
        ts,
        tLabelFull: fmtFullUi.format(new Date(ts)),
        score: s?.score ?? null,
        scoreLabel: s?.label ?? null,
        reasons: s?.reasons ?? [],
        thgt: p.shgt ?? p.thgt,
        tper: p.sper ?? p.tper,
        tdir: p.sdir ?? p.tdir,
        wavePowerKwPerM: p.wavePowerKwPerM ?? null,
        swellPowerKwPerM: p.swellPowerKwPerM ?? null,
        whgt: p.whgt,
        wdir: p.wdir,
        windSpeed10m: p.windSpeed10m,
        windDirection10m: p.windDirection10m,
        windGusts10m: p.windGusts10m,
      }
    })
  }, [dayPoints, fmtFullUi, spot])

  const best = useMemo(() => {
    if (!spot || !forecast) return null
    return headlineWindow(spot, forecast.points, context?.daylight?.days, timeZone)
  }, [spot, forecast, context, timeZone])

  const headlineTimes = useMemo(() => {
    if (!forecast) return new Set<number>()
    return new Set(
      pointsInHeadlineWindow(forecast.points, context?.daylight?.days, timeZone).map((p) => new Date(p.validTime).getTime()),
    )
  }, [forecast, context, timeZone])

  const bestByLevel = useMemo(() => {
    if (!spot || !forecast) return null
    const windowPoints = pointsInHeadlineWindow(forecast.points, context?.daylight?.days, timeZone)
    return {
      beginner: bestWindowForLevel(spot, windowPoints, 'beginner', windowPoints.length),
      intermediate: bestWindowForLevel(spot, windowPoints, 'intermediate', windowPoints.length),
      advanced: bestWindowForLevel(spot, windowPoints, 'advanced', windowPoints.length),
    }
  }, [spot, forecast, context, timeZone])

  const surfWindows = useMemo(() => {
    if (!spot || !dayPoints.length) return []
    return surfableWindows(spot, dayPoints, dayPoints.length)
  }, [spot, dayPoints])

  const tideEventsForChart = useMemo(() => {
    if (!context?.tide?.events?.length) return []
    const set = new Set(series.map((r) => r.ts))
    return context.tide.events
      .map((e) => ({
        type: e.type,
        ts: new Date(e.time).getTime(),
        label: e.type === 'high' ? 'Pleamar' : 'Bajamar',
      }))
      .filter((e) => set.has(e.ts))
  }, [context, series])

  const bestTimesForChart = useMemo(() => {
    // Top 3 dentro de la misma ventana que el puntaje del encabezado.
    return series
      .filter((r) => headlineTimes.has(r.ts) && typeof r.score === 'number' && Number.isFinite(r.score))
      .sort((a, b) => (b.score as number) - (a.score as number))
      .slice(0, 3)
      .map((r, i) => ({
        rank: i + 1,
        ts: r.ts as number,
        score: r.score as number,
        thgt: r.thgt as number | null | undefined,
        label: r.tLabelFull as string | null | undefined,
      }))
  }, [series, headlineTimes])

  const maxAvailableHours = forecast?.points?.length ?? 0

  if (error) {
    return (
      <div className="rounded-2xl border border-rose-400/20 bg-rose-500/10 p-4 text-rose-100">
        <div className="font-semibold">Error</div>
        <div className="mt-1 text-sm opacity-90">{error}</div>
      </div>
    )
  }

  if (!spot || !forecast) {
    return <div className="glass rounded-2xl p-6 text-slate-200">Cargando…</div>
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2">
        <button
          onClick={() => setTab('timeline')}
          className={
            tab === 'timeline'
              ? 'rounded-xl border border-white/20 bg-white/10 px-4 py-2 text-sm text-white'
              : 'rounded-xl border border-white/10 bg-white/5 px-4 py-2 text-sm text-slate-200 hover:bg-white/10'
          }
        >
          Timeline
        </button>
        <button
          onClick={() => setTab('weekend')}
          className={
            tab === 'weekend'
              ? 'rounded-xl border border-white/20 bg-white/10 px-4 py-2 text-sm text-white'
              : 'rounded-xl border border-white/10 bg-white/5 px-4 py-2 text-sm text-slate-200 hover:bg-white/10'
          }
        >
          Fin de semana
        </button>
        </div>
        <div className="flex flex-wrap items-center gap-3 text-xs text-slate-300">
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

      <div className="glass rounded-2xl p-6">
        <div className="flex items-start justify-between gap-6">
          <div>
            <div className="text-3xl font-semibold tracking-tight">{spot.name}</div>
            <div className="mt-1 text-sm text-slate-300 flex flex-wrap items-center gap-x-2 gap-y-1">
              <span className="text-slate-400">Ubicación (lat, lon)</span>
              <span className="text-slate-500">:</span>
              <span className="rounded-md border border-white/10 bg-white/5 px-2 py-0.5 tabular-nums">
                {spot.lat.toFixed(3)}, {spot.lon.toFixed(3)}
              </span>
              <span className="text-slate-500">·</span>
              <span className="text-slate-400">Actualizado (modelo)</span>
              <span className="text-slate-500">:</span>
              <span className="text-slate-100 tabular-nums">
                {forecast.modelGeneratedAt ? fmtFullUi.format(new Date(forecast.modelGeneratedAt)) : '—'}
              </span>
              <span className="text-slate-500">({timeZone})</span>
            </div>
          </div>
          <div className="text-right">
            <div className="text-xs text-slate-400">
              {HEADLINE_SCORE_LABEL}
              {best?.p?.validTime ? ` · ${fmtFullUi.format(new Date(best.p.validTime))}` : ''}
            </div>
            <div className="mt-1 text-lg font-semibold">{best ? best.s.label : '—'}</div>
            <div className="text-3xl font-bold tabular-nums">{best ? best.s.score : '—'}</div>
          </div>
        </div>

        <div className="mt-6 grid grid-cols-4 gap-3 text-sm">
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400">Altura (m)</div>
            <div className="mt-1 font-semibold tabular-nums">{fmt(best?.p.shgt ?? best?.p.thgt)}</div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400">Periodo (s)</div>
            <div className="mt-1 font-semibold tabular-nums">{fmt(best?.p.sper ?? best?.p.tper)}</div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400">Dirección (°)</div>
            <div className="mt-1 font-semibold tabular-nums">{fmt(best?.p.sdir ?? best?.p.tdir, 0)}</div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400">Energía (kW/m)</div>
            <div className="mt-1 font-semibold tabular-nums">
              {best?.p
                ? fmt((best.p.swellPowerKwPerM ?? best.p.wavePowerKwPerM) ?? null, 1)
                : '—'}
            </div>
          </div>
        </div>

        <div className="mt-3 grid grid-cols-4 gap-3 text-sm">
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400">Mar de viento (m)</div>
            <div className="mt-1 font-semibold tabular-nums">{fmt(best?.p.whgt)}</div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400">Viento 10m (km/h)</div>
            <div className="mt-1 font-semibold tabular-nums">{fmt(best?.p.windSpeed10m)}</div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400">Dirección viento 10m (°)</div>
          <div className="mt-1 font-semibold tabular-nums">
            {degToArrow(best?.p.windDirection10m ?? best?.p.wdir)} {degToCardinal(best?.p.windDirection10m ?? best?.p.wdir)}{' '}
            <span className="text-slate-400">({fmt(best?.p.windDirection10m ?? best?.p.wdir, 0)}°)</span>
          </div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400">Ráfagas 10m (km/h)</div>
            <div className="mt-1 font-semibold tabular-nums">{fmt(best?.p.windGusts10m)}</div>
          </div>
        </div>

        <div className="mt-6 grid grid-cols-3 gap-3">
          <div className="rounded-xl border border-white/10 bg-white/5 px-4 py-3">
            <div className="text-xs text-slate-400">Ideal principiante</div>
            <div className="mt-1 text-sm text-slate-200">
              {bestByLevel?.beginner ? fmtFullUi.format(new Date(bestByLevel.beginner.p.validTime)) : '—'}
            </div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-4 py-3">
            <div className="text-xs text-slate-400">Ideal intermedio</div>
            <div className="mt-1 text-sm text-slate-200">
              {bestByLevel?.intermediate ? fmtFullUi.format(new Date(bestByLevel.intermediate.p.validTime)) : '—'}
            </div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-4 py-3">
            <div className="text-xs text-slate-400">Ideal avanzado</div>
            <div className="mt-1 text-sm text-slate-200">
              {bestByLevel?.advanced ? fmtFullUi.format(new Date(bestByLevel.advanced.p.validTime)) : '—'}
            </div>
          </div>
        </div>
      </div>

      {tab === 'timeline' ? (
        <div className="glass rounded-2xl p-6">
          <div className="flex items-center justify-between">
            <div>
              <div className="text-lg font-semibold tracking-tight">Timeline (altura + periodo)</div>
              <div className="mt-1 text-xs text-slate-400">Mostrando 06:00–20:00 (hora local) · {series.length} puntos</div>
            </div>
            <div className="flex items-center gap-2">
              <div className="hidden text-xs text-slate-400 sm:block">
                Rango{maxAvailableHours ? <span className="text-slate-500"> (máx {maxAvailableHours}h)</span> : null}
              </div>
              {[24, 48, 72, 96, 168].map((h) => (
                <button
                  key={h}
                  type="button"
                  onClick={() => setHours(h)}
                  disabled={maxAvailableHours > 0 && h > maxAvailableHours}
                  className={
                    maxAvailableHours > 0 && h > maxAvailableHours
                      ? 'cursor-not-allowed rounded-xl border border-white/5 bg-white/5 px-3 py-1 text-xs text-slate-500 opacity-60'
                      : hours === h
                        ? 'rounded-xl border border-white/20 bg-white/10 px-3 py-1 text-xs text-white'
                        : 'rounded-xl border border-white/10 bg-white/5 px-3 py-1 text-xs text-slate-200 hover:bg-white/10'
                  }
                >
                  {h}h
                </button>
              ))}
            </div>
          </div>

          {series.length ? (
            <div className="mt-2 text-xs text-slate-400">
              {series[0]?.tLabelFull} → {series[series.length - 1]?.tLabelFull}
            </div>
          ) : null}

          {bestTimesForChart.length ? (
            <div className="mt-3 flex flex-wrap gap-2">
              {bestTimesForChart.map((b) => (
                <div
                  key={`best-chip-${b.rank}-${String(b.ts)}`}
                  className="rounded-xl border border-emerald-400/20 bg-emerald-500/10 px-3 py-1 text-xs text-emerald-100"
                >
                  <span className="font-semibold">36 h · {b.rank}</span>{' '}
                  <span className="tabular-nums">{b.label ?? fmtFullUi.format(new Date(b.ts))}</span>{' '}
                  <span className="text-emerald-200/80">({b.score})</span>
                </div>
              ))}
            </div>
          ) : null}

          {context?.tide?.days?.length ? (
            <div className="mt-4 rounded-2xl border border-white/10 bg-white/5 px-4 py-3">
              <div className="text-sm font-semibold tracking-tight">Mareas (horarios)</div>
              <div className="mt-2 grid grid-cols-1 gap-3 sm:grid-cols-2">
                {context.tide.days.slice(0, 2).map((d) => (
                  <div key={d.date} className="rounded-xl border border-white/10 bg-white/5 px-4 py-3">
                    <div className="text-xs text-slate-400">{d.date}</div>
                    <div className="mt-2 grid grid-cols-2 gap-3 text-xs">
                      <div>
                        <div className="text-slate-400">Pleamar</div>
                        <div className="mt-1 space-y-1">
                          {d.highs.slice(0, 2).map((e) => (
                            <div key={e.time} className="text-slate-200 tabular-nums">
                              ↑ {fmtFullUi.format(new Date(e.time))}
                            </div>
                          ))}
                          {d.highs.length === 0 ? <div className="text-slate-300">—</div> : null}
                        </div>
                      </div>
                      <div>
                        <div className="text-slate-400">Bajamar</div>
                        <div className="mt-1 space-y-1">
                          {d.lows.slice(0, 2).map((e) => (
                            <div key={e.time} className="text-slate-200 tabular-nums">
                              ↓ {fmtFullUi.format(new Date(e.time))}
                            </div>
                          ))}
                          {d.lows.length === 0 ? <div className="text-slate-300">—</div> : null}
                        </div>
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          ) : null}

          <div className="mt-4 h-[360px] w-full">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={series} margin={{ top: 12, right: 22, left: 0, bottom: 14 }}>
                <defs>
                  <linearGradient id="hgt" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="0%" stopColor="rgba(56,189,248,0.55)" />
                    <stop offset="100%" stopColor="rgba(56,189,248,0.05)" />
                  </linearGradient>
                  <linearGradient id="per" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="0%" stopColor="rgba(99,102,241,0.45)" />
                    <stop offset="100%" stopColor="rgba(99,102,241,0.05)" />
                  </linearGradient>
                </defs>
                <CartesianGrid stroke="rgba(255,255,255,0.08)" vertical={false} />
                <XAxis
                  dataKey="ts"
                  type="number"
                  domain={['dataMin', 'dataMax']}
                  scale="time"
                  height={30}
                  tick={{ fill: 'rgba(226,232,240,0.65)', fontSize: 12 }}
                  interval="preserveStartEnd"
                  minTickGap={24}
                  tickCount={6}
                  tickFormatter={(v) => fmtTimeUi.format(new Date(Number(v)))}
                />
                <YAxis
                  yAxisId="h"
                  tick={{ fill: 'rgba(226,232,240,0.65)', fontSize: 12 }}
                  domain={[
                    0,
                    (dataMax: number) => {
                      const m = Number.isFinite(dataMax) ? dataMax : 0
                      // Pequeño margen para que la variación de altura se note más
                      return Math.max(0.5, Math.ceil(m * 1.25 * 10) / 10)
                    },
                  ]}
                />
                <YAxis
                  yAxisId="p"
                  orientation="right"
                  tick={{ fill: 'rgba(226,232,240,0.45)', fontSize: 11 }}
                  domain={[
                    0,
                    (dataMax: number) => {
                      const m = Number.isFinite(dataMax) ? dataMax : 0
                      return Math.max(5, Math.ceil(m * 1.15))
                    },
                  ]}
                />
                <Tooltip
                  content={<SimpleTooltip />}
                  labelFormatter={(v) => (typeof v === 'number' ? fmtFullUi.format(new Date(v)) : String(v))}
                />
                {surfWindows.map((w) => {
                  const x1 = new Date(w.start.validTime).getTime()
                  const x2 = new Date(w.end.validTime).getTime()
                  return (
                    <ReferenceArea
                      key={`${String(x1)}-${String(x2)}`}
                      x1={x1}
                      x2={x2}
                      yAxisId="h"
                      fill="rgba(34,197,94,0.10)"
                      strokeOpacity={0}
                    />
                  )
                })}

                {tideEventsForChart.map((e) => (
                  <ReferenceLine
                    key={`${e.type}-${String(e.ts)}`}
                    x={e.ts}
                    stroke={e.type === 'high' ? 'rgba(59,130,246,0.6)' : 'rgba(168,85,247,0.6)'}
                    strokeDasharray="3 3"
                    label={{ value: e.type === 'high' ? '↑' : '↓', position: 'top', fill: 'rgba(226,232,240,0.8)' }}
                  />
                ))}

                {bestTimesForChart.map((b) => (
                  <ReferenceLine
                    key={`best-${b.rank}-${String(b.ts)}`}
                    x={b.ts}
                    stroke="rgba(34,197,94,0.75)"
                    strokeWidth={2}
                    label={{
                      value: `Top ${b.rank} · ${b.score}`,
                      position: 'insideTop',
                      fill: 'rgba(226,232,240,0.9)',
                    }}
                  />
                ))}

                {bestTimesForChart
                  .filter((b) => typeof b.thgt === 'number' && Number.isFinite(b.thgt))
                  .map((b) => (
                    <ReferenceDot
                      key={`best-dot-${b.rank}-${String(b.ts)}`}
                      x={b.ts}
                      y={b.thgt as number}
                      yAxisId="h"
                      r={5}
                      fill="rgba(34,197,94,0.95)"
                      stroke="rgba(15,23,42,0.9)"
                      strokeWidth={2}
                      label={{
                        value: `${b.rank}`,
                        position: 'top',
                        fill: 'rgba(226,232,240,0.95)',
                      }}
                    />
                  ))}
                <Area yAxisId="h" type="monotone" dataKey="thgt" name="Altura (m)" stroke="rgba(56,189,248,0.9)" fill="url(#hgt)" />
                <Line
                  yAxisId="p"
                  type="monotone"
                  dataKey="tper"
                  name="Periodo (s)"
                  stroke="rgba(99,102,241,0.9)"
                  strokeWidth={2}
                  dot={false}
                  connectNulls={true}
                />
              </AreaChart>
            </ResponsiveContainer>
          </div>

          <WindDirectionStrip series={series} timeZone={timeZone} />
        </div>
      ) : null}

      {tab === 'weekend' ? (
        <div className="space-y-6">
          {weekends?.weekends?.map((w) => (
            <WeekendForecast key={w.start} spot={spot} weekend={w} />
          ))}
          {!weekends ? <div className="glass rounded-2xl p-6 text-slate-200">Cargando fines de semana…</div> : null}
        </div>
      ) : null}

      <div className="glass rounded-2xl p-6">
        <div className="text-lg font-semibold tracking-tight">Chat (MVP)</div>
        <div className="mt-2 text-sm text-slate-300">
          El chatbot Quarkus MCP se conectará aquí. Por ahora, la UI solo muestra forecast + score heurístico.
        </div>
      </div>
    </div>
  )
}

