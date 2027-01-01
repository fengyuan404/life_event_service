// Node 25 内置了实验性的 globalThis.localStorage 占位对象，会遮蔽 jsdom 提供的实现，
// 表现为 localStorage.getItem is not a function。
// 这里在两种实现之间做选择：jsdom 能用就用 jsdom，不能用就退化为内存实现。
const fallback = (() => {
  const data = new Map()
  return {
    getItem: (key) => (data.has(key) ? data.get(key) : null),
    setItem: (key, value) => data.set(key, String(value)),
    removeItem: (key) => data.delete(key),
    clear: () => data.clear(),
    key: (index) => Array.from(data.keys())[index] ?? null,
    get length() {
      return data.size
    }
  }
})()

const candidate = typeof window !== 'undefined' ? window.localStorage : undefined
const usable = candidate && typeof candidate.getItem === 'function' ? candidate : fallback

for (const target of [globalThis, typeof window !== 'undefined' ? window : undefined]) {
  if (!target) continue
  Object.defineProperty(target, 'localStorage', {
    value: usable,
    configurable: true,
    writable: true
  })
}
