<template>
  <div class="profile-page">
    <el-card class="summary-card">
      <div class="summary">
        <div class="avatar">{{ avatarText }}</div>
        <div class="summary-main">
          <div class="name-row">
            <span class="name">{{ profile.name || profile.username }}</span>
            <el-tag size="small" :type="roleTagType">{{ roleLabel }}</el-tag>
          </div>
          <div class="meta">账号：{{ profile.username }}</div>
          <div class="meta">院系：{{ profile.department || '未填写' }}</div>
          <div class="meta">创建时间：{{ profile.createdAt || '—' }}</div>
        </div>
      </div>
    </el-card>

    <div class="forms">
      <el-card>
        <template #header>基本资料</template>
        <el-form ref="profileFormRef" :model="profileForm" :rules="profileRules" label-width="90px">
          <el-form-item label="姓名" prop="name">
            <el-input v-model="profileForm.name" maxlength="64" placeholder="请输入姓名" />
          </el-form-item>
          <el-form-item label="院系" prop="department">
            <el-input v-model="profileForm.department" maxlength="100" placeholder="如 计算机学院" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="savingProfile" @click="saveProfile">保存资料</el-button>
          </el-form-item>
        </el-form>
      </el-card>

      <el-card>
        <template #header>修改密码</template>
        <el-form ref="passwordFormRef" :model="passwordForm" :rules="passwordRules" label-width="90px">
          <el-form-item label="原密码" prop="oldPassword">
            <el-input v-model="passwordForm.oldPassword" type="password" show-password />
          </el-form-item>
          <el-form-item label="新密码" prop="newPassword">
            <el-input v-model="passwordForm.newPassword" type="password" show-password placeholder="8~32 位，含字母和数字" />
          </el-form-item>
          <el-form-item label="确认新密码" prop="confirmPassword">
            <el-input v-model="passwordForm.confirmPassword" type="password" show-password />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="savingPassword" @click="savePassword">修改密码</el-button>
            <span class="tip">修改成功后需要重新登录</span>
          </el-form-item>
        </el-form>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { request } from '@/utils/request'
import { PASSWORD_MESSAGE, PASSWORD_PATTERN } from '@/utils/password'
import { useAppStore } from '@/stores/app'

const router = useRouter()
const store = useAppStore()

const ROLE_LABELS = { student: '学生', teacher: '教师', admin: '管理员' }
const ROLE_TAG_TYPES = { student: 'info', teacher: 'warning', admin: 'danger' }

const profile = ref({})
const profileFormRef = ref()
const passwordFormRef = ref()
const savingProfile = ref(false)
const savingPassword = ref(false)

const profileForm = reactive({ name: '', department: '' })
const passwordForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const roleLabel = computed(() => ROLE_LABELS[profile.value.role] || '访客')
const roleTagType = computed(() => ROLE_TAG_TYPES[profile.value.role] || 'info')
const avatarText = computed(() => (profile.value.name || profile.value.username || '?').slice(0, 1))

const profileRules = {
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }]
}

const passwordRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { pattern: PASSWORD_PATTERN, message: PASSWORD_MESSAGE, trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== passwordForm.newPassword) {
          callback(new Error('两次输入的新密码不一致'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}

async function loadProfile() {
  try {
    const data = await request('/auth/profile')
    profile.value = data
    profileForm.name = data.name || ''
    profileForm.department = data.department || ''
  } catch (error) {
    ElMessage.error(error.message || '资料加载失败')
  }
}

async function saveProfile() {
  const valid = await profileFormRef.value.validate().catch(() => false)
  if (!valid) return

  savingProfile.value = true
  try {
    await request('/auth/profile', {
      method: 'PUT',
      body: JSON.stringify({
        name: profileForm.name.trim(),
        department: profileForm.department.trim()
      })
    })
    ElMessage.success('资料已保存')
    await loadProfile()
    // 顶部显示的是本地缓存的姓名，保存后同步一次
    if (store.user) {
      store.user = { ...store.user, name: profileForm.name.trim() }
      localStorage.setItem('course_user', JSON.stringify(store.user))
    }
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  } finally {
    savingProfile.value = false
  }
}

async function savePassword() {
  const valid = await passwordFormRef.value.validate().catch(() => false)
  if (!valid) return

  savingPassword.value = true
  try {
    await request('/auth/password', {
      method: 'PUT',
      body: JSON.stringify({
        oldPassword: passwordForm.oldPassword,
        newPassword: passwordForm.newPassword
      })
    })
    ElMessage.success('密码已修改，请重新登录')
    store.logout()
    router.replace('/login')
  } catch (error) {
    ElMessage.error(error.message || '修改失败')
  } finally {
    savingPassword.value = false
  }
}

onMounted(loadProfile)
</script>

<style scoped>
.profile-page {
  max-width: 960px;
  margin: 24px auto;
  padding: 0 16px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.summary {
  display: flex;
  align-items: center;
  gap: 20px;
}

.avatar {
  width: 64px;
  height: 64px;
  border-radius: 50%;
  background: linear-gradient(135deg, #79bbff, #409eff);
  color: #fff;
  font-size: 26px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.name-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.name {
  font-size: 18px;
  font-weight: 700;
}

.meta {
  margin-top: 6px;
  font-size: 13px;
  color: #909399;
}

.forms {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(320px, 1fr));
  gap: 16px;
}

.tip {
  margin-left: 12px;
  font-size: 12px;
  color: #909399;
}
</style>
