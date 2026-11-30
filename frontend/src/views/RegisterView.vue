<template>
  <div class="register-page">
    <el-card class="register-card">
      <template #header>
        <div class="register-title">学生注册</div>
      </template>

      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px" @keyup.enter="submit">
        <el-form-item label="学号" prop="username">
          <el-input v-model="form.username" placeholder="字母 / 数字 / 下划线，3~64 位" autocomplete="username" />
        </el-form-item>
        <el-form-item label="姓名" prop="name">
          <el-input v-model="form.name" placeholder="真实姓名，教务会核对" />
        </el-form-item>
        <el-form-item label="院系" prop="department">
          <el-input v-model="form.department" placeholder="选填，如 计算机学院" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="8~32 位，需包含字母和数字"
            autocomplete="new-password"
            show-password
          />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirm">
          <el-input
            v-model="form.confirm"
            type="password"
            placeholder="再输入一次密码"
            autocomplete="new-password"
            show-password
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" class="register-button" @click="submit">注册</el-button>
        </el-form-item>
      </el-form>

      <div class="footer">
        <span>已有账号？</span>
        <el-link type="primary" :underline="false" @click="goLogin">返回登录</el-link>
      </div>
      <p class="hint">教师与管理员账号不能自助注册，需由教务创建</p>
    </el-card>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { request } from '@/utils/request'
import { PASSWORD_MESSAGE, PASSWORD_PATTERN } from '@/utils/password'

const router = useRouter()
const formRef = ref()
const loading = ref(false)
const form = ref({ username: '', name: '', department: '', password: '', confirm: '' })

const rules = {
  username: [
    { required: true, message: '请输入学号', trigger: 'blur' },
    {
      pattern: /^[A-Za-z0-9_]{3,64}$/,
      message: '学号只能包含字母、数字、下划线，长度 3~64 位',
      trigger: 'blur'
    }
  ],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { pattern: PASSWORD_PATTERN, message: PASSWORD_MESSAGE, trigger: 'blur' }
  ],
  confirm: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.value.password) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    const result = await request('/auth/register', {
      method: 'POST',
      body: JSON.stringify({
        username: form.value.username,
        password: form.value.password,
        name: form.value.name,
        // 空院系交给后端落默认值，这里传空串等价于不填
        department: form.value.department || null
      })
    })
    await ElMessageBox.alert(result?.message || '注册成功', '提示', { confirmButtonText: '去登录' })
    router.replace('/login')
  } catch (error) {
    ElMessage.error(error.message || '注册失败')
  } finally {
    loading.value = false
  }
}

function goLogin() {
  router.replace('/login')
}
</script>

<style scoped>
.register-page {
  min-height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
}

.register-card {
  width: 460px;
  max-width: 100%;
}

.register-title {
  font-size: 18px;
  font-weight: 700;
  text-align: center;
}

.register-button {
  width: 100%;
}

.footer {
  text-align: center;
  font-size: 13px;
  color: #606266;
}

.hint {
  margin: 8px 0 0;
  text-align: center;
  font-size: 12px;
  color: #909399;
}
</style>
