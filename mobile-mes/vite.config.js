import { defineConfig } from 'vite'
import uni from '@dcloudio/vite-plugin-uni'
// https://vitejs.dev/config/
export default defineConfig({
  plugins: [
    uni(),
  ],
  server: {
    // H5 调试用：/attendance 代理到本地若依后端（ruoyi-admin 默认 8080）
    proxy: {
      '/mes': 'http://localhost:8080',
      '/auth': 'http://localhost:8080',
      '/system': 'http://localhost:8080',
      '/attendance': 'http://localhost:8080',
    },
  },
})
