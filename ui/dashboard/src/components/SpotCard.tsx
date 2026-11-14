import { Link } from 'react-router-dom'
import type { SpotContextResponse, SpotForecastResponse, SpotSummary } from '../lib/types'
import { HEADLINE_SCORE_LABEL, bestWindowForLevel, headlineWindow, pointsInHeadlineWindow } from '../lib/surfScore'
import { Compass, Timer, Waves, Zap } from 'lucide-react'

function fmt(n: number | null | undefined, digits = 1) {
  if (n == null) return '—'
  return n.toFixed(digits)
}

function degToCardinal(deg: number | null | undefined) {
  if (deg == null || Number.isNaN(deg)) return '—'
  const dirs = ['N', 'NNE', 'NE', 'ENE', 'E', 'ESE', 'SE', 'SSE', 'S', 'SSW', 'SW', 'WSW', 'W', 'WNW', 'NW', 'NNW']
  const idx = Math.round(((deg % 360) / 22.5)) % 16
  return dirs[(idx + 16) % 16]
}

function degToArrow(deg: number | null | undefined) {
  if (deg == null || Number.isNaN(deg)) return '—'
  const arrows = ['↑', '↗', '→', '↘', '↓', '↙', '←', '↖']
  const idx = Math.round(((deg % 360) / 45)) % 8
  return arrows[(idx + 8) % 8]
}

export function SpotCard(props: {
  spot: SpotSummary
  forecast: SpotForecastResponse | null
  context?: SpotContextResponse | null
}) {
  const { spot, forecast, context } = props
  const forecastReady = forecast != null
  const timeZone = context?.timezone ?? 'America/Santiago'
  const windowPoints = forecast
    ? pointsInHeadlineWindow(forecast.points, context?.daylight?.days, timeZone)
    : []
  const best = forecast ? headlineWindow(spot, forecast.points, context?.daylight?.days, timeZone) : null
  const bestBeginner = forecast ? bestWindowForLevel(spot, windowPoints, 'beginner', windowPoints.length) : null
  const bestIntermediate = forecast ? bestWindowForLevel(spot, windowPoints, 'intermediate', windowPoints.length) : null
  const bestAdvanced = forecast ? bestWindowForLevel(spot, windowPoints, 'advanced', windowPoints.length) : null
  const p = best?.p ?? forecast?.points?.[0] ?? null
  const score = best?.s ?? null
  const power = (p?.swellPowerKwPerM ?? p?.wavePowerKwPerM) ?? null

  return (
    <Link to={`/spots/${spot.id}`} className="group block">
      <div className="glass rounded-2xl p-5 hover:border-white/20 transition-colors">
        <div className="flex items-start justify-between gap-4">
          <div>
            <div className="text-lg font-semibold tracking-tight">{spot.name}</div>
            <div className="text-xs text-slate-400">{spot.id}</div>
          </div>
          <div className="text-right">
            <div className="text-[11px] text-slate-400">{HEADLINE_SCORE_LABEL}</div>
            <div className="text-2xl font-bold tabular-nums">{score ? score.score : '—'}</div>
            <div className="text-xs text-slate-400">{score ? score.label : forecastReady ? 'Sin datos' : 'Cargando…'}</div>
          </div>
        </div>

        <div className="mt-4 grid grid-cols-4 gap-3 text-sm">
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400 flex items-center gap-2">
              <Waves className="h-4 w-4" />
              Altura
            </div>
            <div className="mt-1 font-semibold tabular-nums">{fmt(p?.shgt ?? p?.thgt)} m</div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400 flex items-center gap-2">
              <Timer className="h-4 w-4" />
              Periodo
            </div>
            <div className="mt-1 font-semibold tabular-nums">{fmt(p?.sper ?? p?.tper)} s</div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400 flex items-center gap-2">
              <Compass className="h-4 w-4" />
              Dirección
            </div>
            <div className="mt-1 font-semibold tabular-nums">{fmt(p?.sdir ?? p?.tdir, 0)}°</div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-xs text-slate-400 flex items-center gap-2">
              <Zap className="h-4 w-4" />
              Energía
            </div>
            <div className="mt-1 font-semibold tabular-nums">{power == null ? '—' : `${fmt(power, 1)} kW/m`}</div>
          </div>
        </div>

        <div className="mt-4 text-xs text-slate-400">
          Hora de ese puntaje:{' '}
          <span className="text-slate-200">
            {best ? new Date(best.p.validTime).toLocaleString() : '—'}
          </span>
        </div>

        <div className="mt-2 text-xs text-slate-400">
          Viento (mar de viento):{' '}
          <span className="text-slate-200">
            10m {fmt(p?.windSpeed10m)} km/h · {degToArrow(p?.windDirection10m ?? p?.wdir)} {degToCardinal(p?.windDirection10m ?? p?.wdir)} · sea{' '}
            {fmt(p?.whgt)} m
          </span>
        </div>

        <div className="mt-3 grid grid-cols-3 gap-2 text-xs">
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-slate-400">Principiante</div>
            <div className="mt-1 text-slate-200">
              {bestBeginner ? new Date(bestBeginner.p.validTime).toLocaleString() : '—'}
            </div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-slate-400">Intermedio</div>
            <div className="mt-1 text-slate-200">
              {bestIntermediate ? new Date(bestIntermediate.p.validTime).toLocaleString() : '—'}
            </div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-3 py-2">
            <div className="text-slate-400">Avanzado</div>
            <div className="mt-1 text-slate-200">
              {bestAdvanced ? new Date(bestAdvanced.p.validTime).toLocaleString() : '—'}
            </div>
          </div>
        </div>

        <div className="mt-3 h-px bg-gradient-to-r from-transparent via-white/10 to-transparent" />
        <div className="mt-3 text-sm text-slate-300 group-hover:text-white transition-colors">Ver detalle →</div>
      </div>
    </Link>
  )
}

