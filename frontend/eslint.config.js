import globals from 'globals'
import pluginVue from 'eslint-plugin-vue'

/**
 * ESLint 9 扁平配置。
 *
 * 只启用「正确性」相关规则：未定义变量、未使用变量、Vue 模板里的常见错误（key 缺失、
 * v-for 用法等）。刻意不引入格式化类规则（缩进、引号、换行）——仓库已有统一风格，
 * 交给编辑器处理即可，避免 lint 变成大面积无意义改动。
 */
export default [
  {
    ignores: ['dist/**', 'node_modules/**', 'auto-imports.d.ts', 'components.d.ts', 'coverage/**']
  },
  ...pluginVue.configs['flat/essential'],
  {
    files: ['**/*.{js,mjs,vue}'],
    languageOptions: {
      ecmaVersion: 2022,
      sourceType: 'module',
      globals: {
        ...globals.browser,
        ...globals.node
      }
    },
    rules: {
      // 未定义变量是真 bug，直接报错
      'no-undef': 'error',
      // 未使用的变量多为重构残留，降级为警告并允许 _ 前缀占位
      // caughtErrors 覆盖 `catch (_) {}` 这种「明确忽略异常」的写法
      'no-unused-vars': ['warn', {
        argsIgnorePattern: '^_',
        varsIgnorePattern: '^_',
        caughtErrorsIgnorePattern: '^_'
      }],
      // 单文件组件名（Dashboard / HomeView）不强制多单词
      'vue/multi-word-component-names': 'off',
      // Element Plus 组件由 unplugin-vue-components 在构建时自动注册，静态分析看不到
      'vue/no-undef-components': 'off',
      'vue/no-unused-components': 'warn',
      'vue/require-v-for-key': 'error',
      'vue/no-use-v-if-with-v-for': 'error',
      'vue/no-parsing-error': 'error'
    }
  }
]
