export type SpotSummary = {
  id: string
  name: string
  lat: number
  lon: number
  preferredSwellDirDegMin?: number | null
  preferredSwellDirDegMax?: number | null
  preferredWindFromDegMin?: number | null
  preferredWindFromDegMax?: number | null
  goodMinHeightM?: number | null
  epicMinHeightM?: number | null
  goodMinPeriodS?: number | null
  epicMinPeriodS?: number | null
  goodMinPowerKwPerM?: number | null
  epicMinPowerKwPerM?: number | null
  epicMaxWindKmh?: number | null
  epicMaxRainMmh?: number | null
  preferredTide?: string | null
  tideNotes?: string | null
  windNotes?: string | null
}

export type ForecastPoint = {
  validTime: string
  thgt: number | null
  tper: number | null
  tdir: number | null
  shgt: number | null
  sper: number | null
  sdir: number | null
  whgt: number | null
  wper: number | null
  wdir: number | null
  windSpeed10m?: number | null
  windDirection10m?: number | null
  windGusts10m?: number | null
  precipitationMm?: number | null
  wavePowerKwPerM?: number | null
  swellPowerKwPerM?: number | null
}

export type SpotForecastResponse = {
  spotId: string
  spotName: string
  modelGeneratedAt: string | null
  points: ForecastPoint[]
}

export type TidePoint = {
  time: string
  seaLevelHeightMsl: number
}

export type TideEvent = {
  type: 'high' | 'low'
  time: string
  seaLevelHeightMsl: number
}

export type WeekendRecommendation = {
  title: string
  windowStart: string | null
  windowEnd: string | null
  message: string
}

export type WeekendDto = {
  start: string
  end: string
  tide: {
    series: TidePoint[]
    events: TideEvent[]
    days?: {
      date: string
      highs: TideEvent[]
      lows: TideEvent[]
    }[]
  }
  points: ForecastPoint[]
  recommendations: WeekendRecommendation[]
}

export type WeekendForecastResponse = {
  spotId: string
  spotName: string
  timezone: string
  weekends: WeekendDto[]
}

export type SpotContextResponse = {
  spotId: string
  timezone: string
  tide: {
    events: TideEvent[]
    days: {
      date: string
      highs: TideEvent[]
      lows: TideEvent[]
    }[]
  }
  daylight: {
    days: {
      date: string
      sunrise: string
      sunset: string
    }[]
  }
}

