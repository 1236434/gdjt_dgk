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
  },
  // 单元测试配置（vitest 直接复用上面的 plugins 与 @ 别名，
  // 所以模板里的 el-* 组件在测试中会被同样地按需解析，不用额外配置）
  test: {
    environment: 'jsdom',
    include: ['src/**/*.spec.js'],
    setupFiles: ['./src/test/setup.js'],
    // 组件里的样式不影响断言，跳过 CSS 处理可以显著提速
    css: false,
    restoreMocks: true,
    server: {
      deps: {
        // 按需引入插件会给 element-plus 的导入追加 .css 文件，
        // 只有让 vitest 也走 vite 的转换管线（inline）才能正确处理这些 css 导入
        inline: [/element-plus/]
      }
    }
  }
})
