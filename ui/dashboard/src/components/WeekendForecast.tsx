import type { WeekendDto } from '../lib/types'
import { bestWindowForLevel } from '../lib/surfScore'
import type { SpotSummary } from '../lib/types'

function fmtTime(iso: string) {
  return new Date(iso).toLocaleString()
}

export function WeekendForecast(props: { spot: SpotSummary; weekend: WeekendDto }) {
  const { spot, weekend } = props

  const bestBeginner = bestWindowForLevel(spot, weekend.points, 'beginner', weekend.points.length)
  const bestIntermediate = bestWindowForLevel(spot, weekend.points, 'intermediate', weekend.points.length)
  const bestAdvanced = bestWindowForLevel(spot, weekend.points, 'advanced', weekend.points.length)

  const days = weekend.tide.days
  const highs = weekend.tide.events.filter((e) => e.type === 'high')
  const lows = weekend.tide.events.filter((e) => e.type === 'low')

  return (
    <div className="glass rounded-2xl p-6 space-y-5">
      <div className="flex items-start justify-between gap-4">
        <div>
          <div className="text-lg font-semibold tracking-tight">Fin de semana</div>
          <div className="mt-1 text-sm text-slate-300">
            {fmtTime(weekend.start)} → {fmtTime(weekend.end)}
          </div>
        </div>
        <div className="text-right text-xs text-slate-400">
          <div>Mareas (modelo global)</div>
          <div className="mt-1">Pleamar/Bajamar estimadas</div>
        </div>
      </div>

      {days && days.length > 0 ? (
        <div className="grid grid-cols-2 gap-3 text-sm">
          {days.slice(0, 2).map((d) => (
            <div key={d.date} className="rounded-xl border border-white/10 bg-white/5 px-4 py-3">
              <div className="text-xs text-slate-400">{d.date}</div>
              <div className="mt-3 grid grid-cols-2 gap-3">
                <div>
                  <div className="text-xs text-slate-400">Pleamar</div>
                  <div className="mt-2 space-y-1">
                    {d.highs.slice(0, 2).map((e) => (
                      <div key={e.time} className="flex items-center justify-between gap-3">
                        <div className="text-slate-200">{fmtTime(e.time)}</div>
                        <div className="tabular-nums text-slate-300">{e.seaLevelHeightMsl.toFixed(2)} m</div>
                      </div>
                    ))}
                    {d.highs.length === 0 ? <div className="text-slate-300">—</div> : null}
                  </div>
                </div>
                <div>
                  <div className="text-xs text-slate-400">Bajamar</div>
                  <div className="mt-2 space-y-1">
                    {d.lows.slice(0, 2).map((e) => (
                      <div key={e.time} className="flex items-center justify-between gap-3">
                        <div className="text-slate-200">{fmtTime(e.time)}</div>
                        <div className="tabular-nums text-slate-300">{e.seaLevelHeightMsl.toFixed(2)} m</div>
                      </div>
                    ))}
                    {d.lows.length === 0 ? <div className="text-slate-300">—</div> : null}
                  </div>
                </div>
              </div>
            </div>
          ))}
        </div>
      ) : (
        <div className="grid grid-cols-2 gap-3 text-sm">
          <div className="rounded-xl border border-white/10 bg-white/5 px-4 py-3">
            <div className="text-xs text-slate-400">Pleamar (altas)</div>
            <div className="mt-2 space-y-1">
              {highs.slice(0, 4).map((e) => (
                <div key={e.time} className="flex items-center justify-between gap-3">
                  <div className="text-slate-200">{fmtTime(e.time)}</div>
                  <div className="tabular-nums text-slate-300">{e.seaLevelHeightMsl.toFixed(2)} m</div>
                </div>
              ))}
              {highs.length === 0 ? <div className="text-slate-300">—</div> : null}
            </div>
          </div>
          <div className="rounded-xl border border-white/10 bg-white/5 px-4 py-3">
            <div className="text-xs text-slate-400">Bajamar (bajas)</div>
            <div className="mt-2 space-y-1">
              {lows.slice(0, 4).map((e) => (
                <div key={e.time} className="flex items-center justify-between gap-3">
                  <div className="text-slate-200">{fmtTime(e.time)}</div>
                  <div className="tabular-nums text-slate-300">{e.seaLevelHeightMsl.toFixed(2)} m</div>
                </div>
              ))}
              {lows.length === 0 ? <div className="text-slate-300">—</div> : null}
            </div>
          </div>
        </div>
      )}

      <div className="grid grid-cols-3 gap-3 text-sm">
        <div className="rounded-xl border border-white/10 bg-white/5 px-4 py-3">
          <div className="text-xs text-slate-400">Ideal principiante</div>
          <div className="mt-1 text-slate-200">{bestBeginner ? fmtTime(bestBeginner.p.validTime) : '—'}</div>
        </div>
        <div className="rounded-xl border border-white/10 bg-white/5 px-4 py-3">
          <div className="text-xs text-slate-400">Ideal intermedio</div>
          <div className="mt-1 text-slate-200">{bestIntermediate ? fmtTime(bestIntermediate.p.validTime) : '—'}</div>
        </div>
        <div className="rounded-xl border border-white/10 bg-white/5 px-4 py-3">
          <div className="text-xs text-slate-400">Ideal avanzado</div>
          <div className="mt-1 text-slate-200">{bestAdvanced ? fmtTime(bestAdvanced.p.validTime) : '—'}</div>
        </div>
      </div>

      <div className="space-y-2">
        <div className="text-sm font-semibold tracking-tight">Recomendaciones</div>
        <div className="space-y-2">
          {weekend.recommendations.map((r) => (
            <div key={r.title} className="rounded-xl border border-white/10 bg-white/5 px-4 py-3">
              <div className="text-sm font-semibold">{r.title}</div>
              {r.windowStart && r.windowEnd ? (
                <div className="mt-1 text-xs text-slate-300">
                  Ventana: {fmtTime(r.windowStart)} → {fmtTime(r.windowEnd)}
                </div>
              ) : null}
              <div className="mt-2 text-sm text-slate-200">{r.message}</div>
            </div>
          ))}
        </div>
      </div>
    </div>
  )
}

