import { defineStore } from 'pinia'

const STORAGE_KEY = 'life-event-auth'

// 在 state 工厂里读取，而不是模块顶层读取：
// 1) 避免模块加载期产生副作用（SSR / 测试环境下更可控）；
// 2) localStorage 里是脏数据时不会让整个应用白屏，退化为未登录。
function savedAuth() {
  try {
    return JSON.parse(localStorage.getItem(STORAGE_KEY) || '{}') || {}
  } catch {
    localStorage.removeItem(STORAGE_KEY)
    return {}
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => {
    const saved = savedAuth()
    return {
      token: saved.token || '',
      staffId: saved.staffId || null,
      staffName: saved.staffName || '',
      role: saved.role || ''
    }
  },
  getters: {
    loggedIn: (state) => Boolean(state.token)
  },
  actions: {
    setAuth(payload) {
      this.token = payload.token
      this.staffId = payload.staffId
      this.staffName = payload.staffName
      this.role = payload.role
      localStorage.setItem(STORAGE_KEY, JSON.stringify(payload))
    },
    clear() {
      this.token = ''
      this.staffId = null
      this.staffName = ''
      this.role = ''
      localStorage.removeItem(STORAGE_KEY)
    }
  }
})
