import { apiFetch, parseApiError } from './http'

export type UserRole = 'ADMIN' | 'EMPLOYEE'

export interface AuthUser {
  username: string
  displayName: string
  role: UserRole
}

export async function login(username: string, password: string): Promise<AuthUser> {
  const response = await apiFetch('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify({ username, password }),
  })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as AuthUser
}

export async function logout(): Promise<void> {
  const response = await apiFetch('/api/auth/logout', { method: 'POST' })
  if (!response.ok && response.status !== 401) {
    await parseApiError(response)
  }
}

export async function fetchMe(): Promise<AuthUser | null> {
  const response = await apiFetch('/api/auth/me')
  if (response.status === 401) {
    return null
  }
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as AuthUser
}
