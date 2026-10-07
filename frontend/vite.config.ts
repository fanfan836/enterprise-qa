import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

/** 设为 1 时监听 0.0.0.0，供同一局域网内另一台设备演示（毕设内网模拟） */
const lanDemo = process.env.EQA_LAN_DEMO === '1'
const devHost = lanDemo ? '0.0.0.0' : '127.0.0.1'

export default defineConfig({
  plugins: [vue()],
  server: {
    host: devHost,
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
    },
  },
  preview: {
    host: devHost,
    port: 5173,
  },
})
