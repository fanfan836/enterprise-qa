export async function apiFetch(input: string, init: RequestInit = {}): Promise<Response> {
  const headers = new Headers(init.headers ?? {})
  if (init.body && !(init.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }
  return fetch(input, {
    ...init,
    headers,
    credentials: 'include',
  })
}

export interface ApiErrorBody {
  status: number
  error: string
  message: string
}

export async function parseApiError(response: Response): Promise<never> {
  let message = `请求失败（HTTP ${response.status}）`
  try {
    const body = (await response.json()) as ApiErrorBody
    if (body.message) {
      message = body.message
    }
  } catch {
    // ignore
  }
  const error = new Error(message) as Error & { status?: number }
  error.status = response.status
  throw error
}
