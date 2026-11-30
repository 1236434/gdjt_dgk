<template>
  <div class="login-page">
    <el-card class="login-card">
      <template #header>
        <div class="login-title">线上选课系统</div>
      </template>

      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px" @keyup.enter="submit">
        <el-form-item label="账号" prop="username">
          <el-input v-model="form.username" placeholder="请输入账号" autocomplete="username" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            autocomplete="current-password"
            show-password
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" class="login-button" @click="submit">登录</el-button>
        </el-form-item>
      </el-form>
      <div class="register-entry">
        <span>还没有账号？</span>
        <el-link type="primary" :underline="false" @click="router.push('/register')">学生注册</el-link>
      </div>
      <p class="hint">测试账号：student1（学生）· teacher1（教师）· admin（管理员），密码均为 123456</p>
    </el-card>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { request } from '@/utils/request'
import { useAppStore } from '@/stores/app'

const route = useRoute()
const router = useRouter()
const store = useAppStore()
const formRef = ref()
const loading = ref(false)
const form = ref({ username: '', password: '' })

const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    const data = await request('/auth/login', {
      method: 'POST',
      body: JSON.stringify(form.value)
    })
    store.setLogin(data)
    ElMessage.success('登录成功')
    router.push(route.query.redirect || '/')
  } catch (error) {
    ElMessage.error(error.message || '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
}

.login-card {
  width: 420px;
  max-width: 100%;
}

.login-title {
  font-size: 18px;
  font-weight: 700;
  text-align: center;
}

.login-button {
  width: 100%;
}

.register-entry {
  text-align: center;
  font-size: 13px;
  color: #606266;
  margin-bottom: 8px;
}

.hint {
  margin: 0;
  text-align: center;
  font-size: 12px;
  color: #909399;
}
</style>
