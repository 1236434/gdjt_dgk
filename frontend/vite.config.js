import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import ElementPlus from 'unplugin-element-plus/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'

export default defineConfig({
  plugins: [
    vue(),
    // 自动导入 ElMessage / ElMessageBox 等函数式 API（纯 JS 项目，不生成 d.ts）
    AutoImport({ resolvers: [ElementPlusResolver()], dts: false }),
    // 按需注册模板里用到的 el-* 组件（directives: true 同时处理 v-loading 这类指令）
    Components({ resolvers: [ElementPlusResolver()], directives: true, dts: false }),
    // 为「手动 import { ElMessage } from 'element-plus'」补上对应组件样式，
    // 否则按需模式下这些弹层会完全没样式
    ElementPlus({})
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  }
})
