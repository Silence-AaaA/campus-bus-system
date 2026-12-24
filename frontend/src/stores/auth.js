import { defineStore } from 'pinia'
import { loginApi } from '@/api/auth'
import { getMeApi } from '@/api/common'
import { clearTripSession } from '@/utils/tripSession'

const TOKEN_KEY = 'campus_bus_token'
const USER_KEY = 'campus_bus_user'

function loadStoredUser() {
  try {
    const raw = localStorage.getItem(USER_KEY)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: loadStoredUser()
  }),
  getters: {
    isAuthenticated: (state) => Boolean(state.token),
    role: (state) => state.user?.role || '',
    homePath: (state) => {
      if (state.user?.role === 'ADMIN') return '/admin/overview'
      if (state.user?.role === 'PASSENGER') return '/passenger/schedules'
      return '/login'
    }
  },
  actions: {
    async login(payload) {
      const data = await loginApi(payload)
      clearTripSession()
      this.token = data.token
      this.user = data.user
      localStorage.setItem(TOKEN_KEY, data.token)
      localStorage.setItem(USER_KEY, JSON.stringify(data.user))
      return data
    },
    async fetchMe() {
      const profile = await getMeApi()
      this.user = profile
      localStorage.setItem(USER_KEY, JSON.stringify(profile))
      return profile
    },
    setUser(profile) {
      this.user = profile
      localStorage.setItem(USER_KEY, JSON.stringify(profile))
    },
    logout() {
      clearTripSession()
      this.token = ''
      this.user = null
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_KEY)
    }
  }
})
