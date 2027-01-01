import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  },
  test: {
    // jsdom 提供 localStorage / window，路由与 store 才能跑在 Node 里
    environment: 'jsdom',
    include: ['src/**/*.spec.js'],
    setupFiles: ['src/test/setup.js'],
    reporters: 'default'
  }
})
