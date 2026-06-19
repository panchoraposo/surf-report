import { Outlet, Link, useLocation } from 'react-router-dom'
import { Waves } from 'lucide-react'

export function AppLayout() {
  const loc = useLocation()
  const isHome = loc.pathname === '/'

  return (
    <div className="min-h-full bg-aurora">
      <header className="mx-auto max-w-6xl px-6 pt-8">
        <div className="glass rounded-2xl px-6 py-4 flex items-center justify-between">
          <Link to="/" className="flex items-center gap-3">
            <div className="h-10 w-10 rounded-xl bg-sky-500/20 border border-sky-300/20 flex items-center justify-center">
              <Waves className="h-5 w-5 text-sky-200" />
            </div>
            <div className="leading-tight">
              <div className="text-sm text-slate-300">Surf Report</div>
              <div className="text-lg font-semibold tracking-tight">Chile Dashboard</div>
            </div>
          </Link>
          <div className="hidden md:flex items-center gap-2 text-sm text-slate-300">
            <span className="rounded-full border border-white/10 bg-white/5 px-3 py-1">OpenShift GitOps</span>
            <span className="rounded-full border border-white/10 bg-white/5 px-3 py-1">Kafka</span>
            <span className="rounded-full border border-white/10 bg-white/5 px-3 py-1">Quarkus</span>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-6 py-10">
        {!isHome && (
          <div className="mb-6">
            <Link to="/" className="text-sm text-slate-300 hover:text-white">
              ← Volver al dashboard
            </Link>
          </div>
        )}
        <Outlet />
      </main>

      <footer className="mx-auto max-w-6xl px-6 pb-10 text-xs text-slate-400">
        Datos: WW3 (PacIOOS/ERDDAP). Puntajes: heurística (MVP).
      </footer>
    </div>
  )
}

