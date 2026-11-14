import { fetchJson } from './http'
import type { SpotContextResponse, SpotForecastResponse, SpotSummary, WeekendForecastResponse } from './types'

export const API_BASE = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8090'

export function listSpots(): Promise<SpotSummary[]> {
  return fetchJson<SpotSummary[]>(`${API_BASE}/api/spots`)
}

export function getSpotForecast(spotId: string, hours = 72): Promise<SpotForecastResponse> {
  const h = Math.max(1, Math.min(hours, 240))
  return fetchJson<SpotForecastResponse>(`${API_BASE}/api/spots/${encodeURIComponent(spotId)}/forecast?hours=${h}`)
}

export function getSpotWeekends(spotId: string, count = 4): Promise<WeekendForecastResponse> {
  const n = Math.max(1, Math.min(count, 8))
  return fetchJson<WeekendForecastResponse>(`${API_BASE}/api/spots/${encodeURIComponent(spotId)}/weekends?count=${n}`)
}

export function getSpotContext(spotId: string, hours = 96): Promise<SpotContextResponse> {
  const h = Math.max(1, Math.min(hours, 240))
  return fetchJson<SpotContextResponse>(`${API_BASE}/api/spots/${encodeURIComponent(spotId)}/context?hours=${h}`)
}

