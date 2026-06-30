type FetchJsonInit = RequestInit & {
  timeoutMs?: number
}

export async function fetchJson<T>(url: string, init?: FetchJsonInit): Promise<T> {
  const timeoutMs = init?.timeoutMs ?? 12_000
  const { timeoutMs: _t, ...rest } = init ?? {}

  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), timeoutMs)
  try {
    const res = await fetch(url, {
      ...rest,
      cache: 'no-store',
      signal: controller.signal,
    })
    if (!res.ok) {
      const text = await res.text().catch(() => '')
      throw new Error(`HTTP ${res.status}: ${text || res.statusText}`)
    }
    return (await res.json()) as T
  } catch (e: unknown) {
    if (e instanceof DOMException && e.name === 'AbortError') {
      throw new Error(`Request timed out after ${timeoutMs}ms: ${url}`)
    }
    if (e instanceof TypeError) {
      throw new Error(`Network error calling ${url}. Is the API running / reachable?`)
    }
    throw e
  } finally {
    clearTimeout(timer)
  }
}

