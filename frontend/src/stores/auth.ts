import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import * as authApi from '../api/auth'
import { tokenStorage } from '../api/tokens'

/** Auth session state (login, profile, sign-out). Tokens live in tokenStorage. */
export const useAuthStore = defineStore('auth', () => {
  const user = ref<authApi.MeResponse | null>(null)

  const isAuthenticated = computed(() => tokenStorage.getAccessToken() !== null)
  const isAdmin = computed(() => user.value?.roles.includes('ADMIN') ?? false)

  async function login(username: string, password: string): Promise<void> {
    const tokens = await authApi.login(username, password)
    tokenStorage.save(tokens.accessToken, tokens.refreshToken)
    user.value = await authApi.me()
  }

  /** Re-hydrate the profile from an existing token (e.g. after a page reload). */
  async function restore(): Promise<void> {
    if (user.value || !isAuthenticated.value) return
    user.value = await authApi.me()
  }

  function logout(): void {
    tokenStorage.clear()
    user.value = null
  }

  return { user, isAuthenticated, isAdmin, login, restore, logout }
})
