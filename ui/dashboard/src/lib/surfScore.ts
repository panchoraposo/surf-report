import type { ForecastPoint, SpotSummary } from './types'

export type SkillLevel = 'beginner' | 'intermediate' | 'advanced'

export type ScoredPoint = {
  score: number
  label: string
  idealFor: SkillLevel[]
  reasons: string[]
}

export function scorePoint(spot: SpotSummary, p: ForecastPoint): ScoredPoint | null {
  const thgt = p.shgt ?? p.thgt
  const tper = p.sper ?? p.tper
  const tdir = p.sdir ?? p.tdir
  if (thgt == null || tper == null || tdir == null) return null

  const dirScore = directionScore(tdir, spot.preferredSwellDirDegMin ?? null, spot.preferredSwellDirDegMax ?? null)
  const sizeScore = sizeScoreHeuristic(thgt, tper)
  const windSeaPenalty = p.whgt == null ? 0 : windSeaPenaltyHeuristic(p.whgt)
  const windFromPenalty = windFromPenaltyHeuristic(
    p.windSpeed10m ?? null,
    p.windDirection10m ?? null,
    p.windGusts10m ?? null,
    spot.preferredWindFromDegMin ?? null,
    spot.preferredWindFromDegMax ?? null,
  )
  const windPenalty = clamp(windSeaPenalty + windFromPenalty, 0, 0.85)
  const rainPenalty = rainPenaltyHeuristic(p.precipitationMm ?? null)
  const power = (p.swellPowerKwPerM ?? p.wavePowerKwPerM) ?? wavePowerKwPerM(thgt, tper)
  const goodMinPower = spot.goodMinPowerKwPerM ?? null
  const epicMinPower = spot.epicMinPowerKwPerM ?? null
  const powerPenalty = powerPenaltyHeuristic(power, goodMinPower)

  let raw = (0.55 * dirScore + 0.45 * sizeScore) * 100
  raw -= windPenalty * 100
  raw -= rainPenalty * 100
  raw -= powerPenalty * 100
  const score = Math.round(clamp(raw, 0, 100))

  const windDirScore =
    p.windDirection10m == null || spot.preferredWindFromDegMin == null || spot.preferredWindFromDegMax == null
      ? null
      : directionScore(p.windDirection10m, spot.preferredWindFromDegMin, spot.preferredWindFromDegMax)
  const epicMinH = spot.epicMinHeightM ?? 1.6
  const goodMinH = spot.goodMinHeightM ?? 1.0
  const epicMinP = spot.epicMinPeriodS ?? 13
  const goodMinP = spot.goodMinPeriodS ?? 11
  const epicMaxWind = spot.epicMaxWindKmh ?? 12
  const epicMaxRain = spot.epicMaxRainMmh ?? 0.2

  const epicGate =
    score >= 90 &&
    windPenalty <= 0.18 &&
    (p.precipitationMm == null || p.precipitationMm <= epicMaxRain) &&
    (p.windSpeed10m == null || p.windSpeed10m <= epicMaxWind) &&
    (windDirScore == null || windDirScore >= 0.85) &&
    tper >= epicMinP &&
    thgt >= epicMinH &&
    (epicMinPower == null || (power != null && power >= epicMinPower))
  let label = epicGate ? 'Epic' : score >= 72 ? 'Muy bueno' : score >= 55 ? 'Decente' : score >= 40 ? 'Regular' : 'Malo'

  // Conservative caps by size: if it looks small, don't call it Epic/Muy bueno.
  if (thgt < goodMinH) label = 'Regular'
  else if (tper < goodMinP && (label === 'Epic' || label === 'Muy bueno')) label = 'Decente'
  else if (thgt < epicMinH && label === 'Epic') label = 'Muy bueno'
  if (goodMinPower != null && power != null && power < goodMinPower && (label === 'Epic' || label === 'Muy bueno')) {
    label = 'Decente'
  }
  const idealFor: SkillLevel[] = []
  if (isBeginnerWindow(score, thgt, tper, windPenalty)) idealFor.push('beginner')
  if (isIntermediateWindow(score, thgt, tper, windPenalty)) idealFor.push('intermediate')
  if (isAdvancedWindow(score, thgt, tper, windPenalty)) idealFor.push('advanced')

  const reasons: string[] = []
  const mn = spot.preferredSwellDirDegMin ?? null
  const mx = spot.preferredSwellDirDegMax ?? null
  if (mn != null && mx != null) {
    reasons.push(`Dirección swell ${Math.round(tdir)}° (ideal ${Math.round(mn)}–${Math.round(mx)}°)`)
  } else {
    reasons.push(`Dirección swell ${Math.round(tdir)}°`)
  }
  reasons.push(`Altura ${thgt.toFixed(1)} m · Periodo ${tper.toFixed(0)} s`)
  if (power != null) {
    const ptxt = `${power.toFixed(1)} kW/m`
    if (goodMinPower != null && epicMinPower != null) {
      reasons.push(`Energía swell ${ptxt} (good≥${goodMinPower.toFixed(0)} · epic≥${epicMinPower.toFixed(0)})`)
    } else if (goodMinPower != null) {
      reasons.push(`Energía swell ${ptxt} (good≥${goodMinPower.toFixed(0)})`)
    } else {
      reasons.push(`Energía swell ${ptxt}`)
    }
    if (powerPenalty > 0) {
      reasons.push(`Penalización energía ~${Math.round(powerPenalty * 100)} pts`)
    }
  } else {
    reasons.push('Energía swell — (sin dato)')
  }
  if (p.whgt != null) {
    const pen = Math.round(windSeaPenalty * 100)
    reasons.push(`Mar de viento ${p.whgt.toFixed(1)} m (penaliza ~${pen} pts)`)
  } else {
    reasons.push('Mar de viento — (sin dato)')
  }
  if (p.windSpeed10m != null || p.windDirection10m != null) {
    const sp = p.windSpeed10m != null ? `${Math.round(p.windSpeed10m)} km/h` : '—'
    const di = p.windDirection10m != null ? `${Math.round(p.windDirection10m)}°` : '—'
    const gust = p.windGusts10m != null ? ` · ráf ${Math.round(p.windGusts10m)} km/h` : ''
    reasons.push(`Viento 10m ${sp}${gust} · dir ${di}`)
    if (spot.preferredWindFromDegMin != null && spot.preferredWindFromDegMax != null) {
      reasons.push(`Viento ideal (desde) ${spot.preferredWindFromDegMin}–${spot.preferredWindFromDegMax}°`)
    }
    const pen = Math.round(windFromPenalty * 100)
    reasons.push(`Penalización viento (10m) ~${pen} pts`)
  }
  if (p.precipitationMm != null) {
    const mm = p.precipitationMm
    const pen = Math.round(rainPenalty * 100)
    reasons.push(`Lluvia ${mm.toFixed(1)} mm/h (penaliza ~${pen} pts)`)
  }
  reasons.push(`Penalización total viento ~${Math.round(windPenalty * 100)} pts`)
  reasons.push(`Penalización total lluvia ~${Math.round(rainPenalty * 100)} pts`)
  reasons.push(`Penalización total energía ~${Math.round(powerPenalty * 100)} pts`)
  if (spot.id === 'punta_de_lobos' || spot.id === 'infiernillo' || spot.id === 'la_puntilla') {
    const pThr = goodMinPower != null && epicMinPower != null ? ` · energía good≥${goodMinPower.toFixed(0)}/epic≥${epicMinPower.toFixed(0)} kW/m` : ''
    reasons.push(`Umbrales spot: good≥${goodMinH.toFixed(1)}m/${goodMinP.toFixed(0)}s · epic≥${epicMinH.toFixed(1)}m/${epicMinP.toFixed(0)}s${pThr} · viento≤${epicMaxWind}km/h · lluvia≤${epicMaxRain}mm/h`)
  }

  return { score, label, idealFor, reasons }
}

function wavePowerKwPerM(hsMeters: number, periodSeconds: number) {
  if (!Number.isFinite(hsMeters) || !Number.isFinite(periodSeconds)) return null
  if (hsMeters <= 0 || periodSeconds <= 0) return null
  // P = (ρ g^2 / 64π) * Hs^2 * T  [W/m]  -> kW/m
  const rho = 1025
  const g = 9.81
  const k = (rho * g * g) / (64 * Math.PI)
  return (k * hsMeters * hsMeters * periodSeconds) / 1000
}

function powerPenaltyHeuristic(powerKwPerM: number | null, goodMinPowerKwPerM: number | null) {
  if (powerKwPerM == null || goodMinPowerKwPerM == null) return 0
  // If energy is below the spot's "good" floor, subtract up to ~15 pts.
  const deficit = clamp((goodMinPowerKwPerM - powerKwPerM) / goodMinPowerKwPerM, 0, 1)
  return deficit * 0.15
}

export const HEADLINE_WINDOW_HOURS = 36
export const HEADLINE_SCORE_LABEL = 'Máximo con luz (próx. 36 h)'

export type DaylightDay = { date: string; sunrise: string; sunset: string }

export function pointsInHeadlineWindow(
  points: ForecastPoint[],
  daylightDays: DaylightDay[] | undefined,
  timeZone: string,
  now = Date.now(),
): ForecastPoint[] {
  const until = now + HEADLINE_WINDOW_HOURS * 3_600_000
  const byDate = new Map<string, { sunrise: number; sunset: number }>()
  for (const day of daylightDays ?? []) {
    const sunrise = Date.parse(day.sunrise)
    const sunset = Date.parse(day.sunset)
    if (Number.isFinite(sunrise) && Number.isFinite(sunset)) {
      byDate.set(day.date, { sunrise: sunrise + 20 * 60_000, sunset: sunset - 20 * 60_000 })
    }
  }

  return points.filter((point) => {
    const ts = new Date(point.validTime).getTime()
    if (!Number.isFinite(ts) || ts > until || ts < now - 3_600_000) return false
    return isDaylight(ts, byDate, timeZone)
  })
}

export function headlineWindow(
  spot: SpotSummary,
  points: ForecastPoint[],
  daylightDays: DaylightDay[] | undefined,
  timeZone: string,
  now = Date.now(),
) {
  const slice = pointsInHeadlineWindow(points, daylightDays, timeZone, now)
  return bestWindow(spot, slice, Math.max(slice.length, 1))
}

function isDaylight(ts: number, byDate: Map<string, { sunrise: number; sunset: number }>, timeZone: string) {
  const day = byDate.get(dateKeyInTimeZone(ts, timeZone))
  if (day) return ts >= day.sunrise && ts <= day.sunset
  const hour = hourInTimeZone(ts, timeZone)
  return hour >= 7 && hour <= 19
}

function hourInTimeZone(ts: number, timeZone: string) {
  const hour = new Intl.DateTimeFormat('en-US', { timeZone, hour: '2-digit', hour12: false }).format(new Date(ts))
  const parsed = Number.parseInt(hour, 10)
  return Number.isFinite(parsed) ? parsed : new Date(ts).getHours()
}

function dateKeyInTimeZone(ts: number, timeZone: string) {
  return new Intl.DateTimeFormat('en-CA', { timeZone, year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date(ts))
}

export function isSurfable(score: number) {
  return score >= 60
}

export function surfableWindows(spot: SpotSummary, points: ForecastPoint[], take = 96) {
  const windows: { start: ForecastPoint; end: ForecastPoint; bestScore: number }[] = []
  const slice = points.slice(0, take)
  let cur: { start: ForecastPoint; end: ForecastPoint; bestScore: number } | null = null

  for (const p of slice) {
    const s = scorePoint(spot, p)
    if (!s) continue
    if (isSurfable(s.score)) {
      if (!cur) cur = { start: p, end: p, bestScore: s.score }
      cur.end = p
      cur.bestScore = Math.max(cur.bestScore, s.score)
    } else if (cur) {
      windows.push(cur)
      cur = null
    }
  }
  if (cur) windows.push(cur)
  return windows
}

export function bestWindow(spot: SpotSummary, points: ForecastPoint[], take = 24) {
  const scored = points
    .slice(0, take)
    .map((p) => ({ p, s: scorePoint(spot, p) }))
    .filter((x): x is { p: ForecastPoint; s: ScoredPoint } => x.s != null)
    .sort((a, b) => b.s.score - a.s.score)

  return scored[0] ?? null
}

export function bestWindowForLevel(spot: SpotSummary, points: ForecastPoint[], level: SkillLevel, take = 36) {
  const scored = points
    .slice(0, take)
    .map((p) => ({ p, s: scorePoint(spot, p) }))
    .filter((x): x is { p: ForecastPoint; s: ScoredPoint } => x.s != null && x.s.idealFor.includes(level))
    .sort((a, b) => b.s.score - a.s.score)

  return scored[0] ?? null
}

function isBeginnerWindow(score: number, thgt: number, tper: number, windPenalty: number) {
  return score >= 45 && thgt >= 0.6 && thgt <= 1.4 && tper >= 8 && tper <= 13 && windPenalty <= 0.2
}

function isIntermediateWindow(score: number, thgt: number, tper: number, windPenalty: number) {
  return score >= 55 && thgt >= 1.0 && thgt <= 2.6 && tper >= 10 && tper <= 15 && windPenalty <= 0.25
}

function isAdvancedWindow(score: number, thgt: number, tper: number, windPenalty: number) {
  return score >= 70 && thgt >= 1.6 && tper >= 12 && windPenalty <= 0.3
}

function directionScore(tdir: number, min: number | null, max: number | null) {
  if (min == null || max == null) return 0.6
  const a = normalizeDeg(tdir)
  if (inWindow(a, min, max)) return 1
  const dist = angularDistanceToWindow(a, min, max)
  return clamp(1 - dist / 60, 0, 1)
}

function sizeScoreHeuristic(thgt: number, tper: number) {
  const h = clamp((thgt - 0.8) / (3.5 - 0.8), 0, 1)
  const p = clamp((tper - 9) / (17 - 9), 0, 1)
  return 0.6 * p + 0.4 * h
}

function windSeaPenaltyHeuristic(whgt: number) {
  return clamp((whgt - 0.3) / (1.2 - 0.3), 0, 1) * 0.5
}

function windFromPenaltyHeuristic(
  windSpeed10m: number | null,
  windDirection10m: number | null,
  windGusts10m: number | null,
  preferredMin: number | null,
  preferredMax: number | null,
) {
  if (windSpeed10m == null && windDirection10m == null && windGusts10m == null) return 0

  const sp = windSpeed10m ?? 0
  const intensity = clamp((sp - 4) / 18, 0, 1) // calm -> ~0, 22km/h -> 1

  const dirScore =
    windDirection10m == null || preferredMin == null || preferredMax == null ? 0.6 : directionScore(windDirection10m, preferredMin, preferredMax)
  const dirPenalty = (1 - dirScore) * intensity

  const speedPenalty = clamp((sp - 10) / 18, 0, 1) * 0.35
  const gustBase = windGusts10m == null ? 0 : Math.max(0, windGusts10m - Math.max(sp, 0))
  const gustPenalty = clamp((gustBase - 8) / 12, 0, 1) * 0.15

  return clamp(dirPenalty * 0.6 + speedPenalty + gustPenalty, 0, 0.65)
}

function rainPenaltyHeuristic(precipMm: number | null) {
  if (precipMm == null) return 0
  // Light rain affects quality/comfort and often correlates with unstable conditions.
  // 0..2 mm/h -> up to 0.10 penalty, heavier rain -> up to 0.20
  const light = clamp(precipMm / 2.0, 0, 1) * 0.10
  const heavy = clamp((precipMm - 2.0) / 4.0, 0, 1) * 0.10
  return clamp(light + heavy, 0, 0.20)
}

function normalizeDeg(d: number) {
  const x = d % 360
  return x < 0 ? x + 360 : x
}

function inWindow(angle: number, min: number, max: number) {
  const a = normalizeDeg(angle)
  const mn = ((min % 360) + 360) % 360
  const mx = ((max % 360) + 360) % 360
  if (mn <= mx) return a >= mn && a <= mx
  return a >= mn || a <= mx
}

function angularDistanceToWindow(angle: number, min: number, max: number) {
  const a = normalizeDeg(angle)
  if (inWindow(a, min, max)) return 0
  return Math.min(angularDistance(a, min), angularDistance(a, max))
}

function angularDistance(a: number, b: number) {
  const d = Math.abs(normalizeDeg(a) - normalizeDeg(b))
  return Math.min(d, 360 - d)
}

function clamp(v: number, min: number, max: number) {
  return Math.max(min, Math.min(max, v))
}

