import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '../stores/auth'

const STORAGE_KEY = 'life-event-auth'

describe('auth store（黑盒：输入 → 状态 + localStorage）', () => {
  beforeEach(() => {
    localStorage.clear()
    setActivePinia(createPinia())
  })

  it('初始状态未登录', () => {
    const auth = useAuthStore()
    expect(auth.loggedIn).toBe(false)
    expect(auth.token).toBe('')
    expect(auth.role).toBe('')
  })

  it('setAuth 后进入登录态，并写入 localStorage', () => {
    const auth = useAuthStore()
    auth.setAuth({ token: 'tk-1', staffId: 7, staffName: '张三', role: 'finance' })

    expect(auth.loggedIn).toBe(true)
    expect(auth.role).toBe('finance')
    expect(auth.staffId).toBe(7)

    expect(JSON.parse(localStorage.getItem(STORAGE_KEY))).toMatchObject({
      token: 'tk-1',
      staffId: 7,
      staffName: '张三',
      role: 'finance'
    })
  })

  it('clear 后恢复未登录并清除 localStorage', () => {
    const auth = useAuthStore()
    auth.setAuth({ token: 'tk-2', staffId: 8, staffName: '李四', role: 'admin' })
    auth.clear()

    expect(auth.loggedIn).toBe(false)
    expect(auth.token).toBe('')
    expect(localStorage.getItem(STORAGE_KEY)).toBeNull()
  })

  it('页面刷新（重建 store）后仍能从 localStorage 恢复登录态', () => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({
      token: 'tk-3', staffId: 9, staffName: '王五', role: 'receptionist'
    }))
    setActivePinia(createPinia())

    const auth = useAuthStore()
    expect(auth.loggedIn).toBe(true)
    expect(auth.staffName).toBe('王五')
  })
})
