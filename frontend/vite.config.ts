import { fileURLToPath, URL } from 'node:url'
import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vitest/config'

// Single config for dev/build (Vite) and unit tests (Vitest).
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    port: 5173,
    proxy: {
      // Dev convenience only; in production nginx fronts the API (see docker/nginx.conf).
      // Backend is published on host port 8024 by docker-compose.
      '/api': {
        target: 'http://localhost:8024',
        changeOrigin: true
      }
    }
  },
  test: {
    environment: 'jsdom',
    include: ['src/**/*.spec.ts']
  }
})
