import { computed, ref } from 'vue'
import { fetchMe, login as apiLogin, logout as apiLogout, type AuthUser, type UserRole } from '../api/auth'

const user = ref<AuthUser | null>(null)
const loaded = ref(false)

export function useAuthStore() {
  const isAuthenticated = computed(() => user.value != null)
  const role = computed<UserRole | null>(() => user.value?.role ?? null)
  const isAdmin = computed(() => user.value?.role === 'ADMIN')

  async function refresh() {
    try {
      user.value = await fetchMe()
    } catch {
      user.value = null
    } finally {
      loaded.value = true
    }
    return user.value
  }

  async function login(username: string, password: string) {
    user.value = await apiLogin(username, password)
    loaded.value = true
    return user.value
  }

  async function logout() {
    try {
      await apiLogout()
    } finally {
      user.value = null
      loaded.value = true
    }
  }

  return {
    user,
    loaded,
    isAuthenticated,
    role,
    isAdmin,
    refresh,
    login,
    logout,
  }
}
