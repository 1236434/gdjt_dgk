import { defineStore } from 'pinia'

function readUser() {
  try {
    return JSON.parse(localStorage.getItem('course_user') || 'null')
  } catch (_) {
    return null
  }
}

export const useAppStore = defineStore('app', {
  state: () => ({
    token: localStorage.getItem('course_token') || '',
    user: readUser()
  }),
  getters: {
    isLoggedIn: (state) => Boolean(state.token)
  },
  actions: {
    setLogin(payload) {
      this.token = payload.token
      this.user = {
        userId: payload.userId,
        username: payload.username,
        name: payload.name,
        role: payload.role
      }
      localStorage.setItem('course_token', payload.token)
      localStorage.setItem('course_user', JSON.stringify(this.user))
    },
    logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem('course_token')
      localStorage.removeItem('course_user')
    }
  }
})
