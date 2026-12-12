import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// base 使用相对路径，既能部署在 https://<user>.github.io/<repo>/，
// 也能部署在用户主页仓库根路径下，无需改配置。
export default defineConfig({
  base: './',
  plugins: [vue()],
  build: {
    outDir: 'dist',
    emptyOutDir: true,
  },
})
