export interface HealthResponse {
  status: string
  service: string
  timestamp: string
}

export async function fetchBackendHealth(): Promise<HealthResponse> {
  const response = await fetch('/api/health', {
    method: 'GET',
    headers: { Accept: 'application/json' },
  })

  if (!response.ok) {
    throw new Error(`后端返回 HTTP ${response.status}`)
  }

  return (await response.json()) as HealthResponse
}
