import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import router, { menuRoutes } from '../router'
import { useAuthStore } from '../stores/auth'

const ROLES = ['admin', 'receptionist', 'finance']

describe('菜单与路由守卫（黑盒：角色 → 可见菜单 / 可跳转页面）', () => {
  beforeEach(async () => {
    localStorage.clear()
    setActivePinia(createPinia())
    await router.replace('/login')
    await router.isReady()
  })

  it('每个菜单项都声明了合法角色，且都有图标与标签', () => {
    for (const route of menuRoutes) {
      expect(route.roles.length).toBeGreaterThan(0)
      for (const role of route.roles) {
        expect(ROLES).toContain(role)
      }
      expect(route.label).toBeTruthy()
      expect(route.icon).toBeTruthy()
    }
  })

  it('统计看板对三种角色都可见（与后端放行 /api/dashboard 保持一致）', () => {
    const dashboard = menuRoutes.find((route) => route.path === '/dashboard')
    expect(dashboard.roles).toEqual(expect.arrayContaining(ROLES))
  })

  it('财务只看得到缴费、租赁、看板，看不到家属/逝者/祭扫', () => {
    const financeMenus = menuRoutes
      .filter((route) => route.roles.includes('finance'))
      .map((route) => route.path)

    expect(financeMenus).toEqual(expect.arrayContaining(['/dashboard', '/rents', '/payments']))
    expect(financeMenus).not.toContain('/families')
    expect(financeMenus).not.toContain('/deceased')
    expect(financeMenus).not.toContain('/sacrifice-books')
  })

  it('未登录访问业务页被重定向到登录页', async () => {
    await router.push('/families')
    expect(router.currentRoute.value.path).toBe('/login')
  })

  it('已登录后再访问登录页会回到看板', async () => {
    const auth = useAuthStore()
    auth.setAuth({ token: 'tk', staffId: 1, staffName: '管理员', role: 'admin' })

    // 先离开 /login（Vue Router 对「导航到当前地址」会直接判定为重复导航、不触发守卫）
    await router.push('/dashboard')
    expect(router.currentRoute.value.path).toBe('/dashboard')

    await router.push('/login')
    expect(router.currentRoute.value.path).toBe('/dashboard')
  })

  it('角色无权访问的页面被重定向到看板', async () => {
    const auth = useAuthStore()
    auth.setAuth({ token: 'tk', staffId: 2, staffName: '财务', role: 'finance' })

    await router.push('/families')
    expect(router.currentRoute.value.path).toBe('/dashboard')
  })

  it('有权访问的页面正常进入', async () => {
    const auth = useAuthStore()
    auth.setAuth({ token: 'tk', staffId: 3, staffName: '财务', role: 'finance' })

    await router.push('/payments')
    expect(router.currentRoute.value.path).toBe('/payments')
  })
})
