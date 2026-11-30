import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { ElLoading, ElMessage } from 'element-plus'

import App from './App.vue'
import router from './router'
import './styles/index.css'

const app = createApp(App)

app.use(createPinia())
app.use(router)
// Element Plus 已改为按需引入：模板里的组件由 unplugin-vue-components 自动注册，
// v-loading 属于指令、不走组件解析器，这里显式注册一次。
app.use(ElLoading)

// 组件渲染 / 生命周期里的未捕获异常：至少给用户一个可读提示，而不是白屏
app.config.errorHandler = (error) => {
  console.error('[app error]', error)
  ElMessage.error('页面出现异常，请刷新后重试')
}

app.mount('#app')
