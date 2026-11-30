<template>
  <div class="user-page">
    <el-card class="search-card">
      <div class="search-bar">
        <el-input
          v-model="keyword"
          placeholder="账号 / 姓名"
          clearable
          class="search-input"
          @keyup.enter="search"
        />
        <el-select v-model="roleFilter" placeholder="全部角色" clearable class="search-select">
          <el-option v-for="item in roleOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select v-model="statusFilter" placeholder="全部状态" clearable class="search-select">
          <el-option label="启用" :value="1" />
          <el-option label="禁用" :value="0" />
        </el-select>
        <el-button type="primary" :loading="loading" @click="search">查询</el-button>
        <el-button type="success" @click="openCreate">新增用户</el-button>
      </div>
      <div class="rule-hint">
        账号不提供删除：学生有选课与成绩、教师有授课课程，删除会让历史数据失去主体。
        离校 / 离职请用「禁用」，禁用后无法登录，已登录的 token 也会立即失效。
      </div>
    </el-card>

    <el-card>
      <template #header>
        <div class="card-header">
          <span>账号列表</span>
          <span class="hint">共 {{ total }} 个</span>
        </div>
      </template>

      <el-table v-loading="loading" :data="users" border style="width: 100%">
        <el-table-column prop="username" label="账号" width="140" />
        <el-table-column prop="name" label="姓名" width="130" />
        <el-table-column label="角色" width="100">
          <template #default="{ row }">
            <el-tag :type="roleTagType(row.role)" size="small">{{ roleLabel(row.role) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="院系" min-width="140">
          <template #default="{ row }">{{ row.department || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" width="170" />
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link @click="openEdit(row)">编辑</el-button>
            <el-button type="primary" link @click="openReset(row)">重置密码</el-button>
            <el-button
              :type="row.status === 1 ? 'danger' : 'success'"
              link
              :disabled="row.id === currentUserId"
              @click="toggleStatus(row)"
            >
              {{ row.status === 1 ? '禁用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="没有符合条件的账号" />
        </template>
      </el-table>

      <div v-if="total > 0" class="pager">
        <el-pagination
          :current-page="pageNum"
          :page-size="pageSize"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          background
          layout="sizes, prev, pager, next, jumper"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </el-card>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑用户' : '新增用户'"
      width="480px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="账号" prop="username">
          <el-input
            v-model="form.username"
            :disabled="Boolean(editingId)"
            placeholder="字母 / 数字 / 下划线，3~64 位"
            maxlength="64"
          />
          <div v-if="editingId" class="field-tip">账号是登录凭据，创建后不可修改</div>
        </el-form-item>
        <el-form-item label="姓名" prop="name">
          <el-input v-model="form.name" placeholder="请输入姓名" maxlength="64" />
        </el-form-item>
        <el-form-item label="角色" prop="role">
          <el-select v-model="form.role" class="full-width">
            <el-option v-for="item in roleOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="院系" prop="department">
          <el-input v-model="form.department" placeholder="如 计算机学院" maxlength="100" />
        </el-form-item>
        <el-form-item v-if="!editingId" label="初始密码" prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="8~32 位，含字母和数字" maxlength="32" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="resetVisible" title="重置密码" width="420px" destroy-on-close>
      <el-form ref="resetFormRef" :model="resetForm" :rules="resetRules" label-width="80px">
        <el-form-item label="账号">
          <span>{{ resetTarget?.username }}（{{ resetTarget?.name }}）</span>
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="resetForm.newPassword" type="password" show-password placeholder="8~32 位，含字母和数字" />
          <div class="field-tip">重置后该用户的登录锁定也会一并解除</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resetVisible = false">取消</el-button>
        <el-button type="primary" :loading="resetting" @click="submitReset">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { request } from '@/utils/request'
import { PASSWORD_MESSAGE, PASSWORD_PATTERN } from '@/utils/password'
import { useAppStore } from '@/stores/app'

const roleOptions = [
  { value: 'student', label: '学生' },
  { value: 'teacher', label: '教师' },
  { value: 'admin', label: '管理员' }
]
const ROLE_LABELS = { student: '学生', teacher: '教师', admin: '管理员' }
const ROLE_TAG_TYPES = { student: 'info', teacher: 'warning', admin: 'danger' }

const store = useAppStore()
const currentUserId = computed(() => store.user?.userId)

const keyword = ref('')
const roleFilter = ref('')
const statusFilter = ref('')
const users = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const loading = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref(null)
const formRef = ref()
const form = reactive({
  username: '',
  name: '',
  role: 'student',
  department: '',
  password: ''
})

const resetVisible = ref(false)
const resetting = ref(false)
const resetFormRef = ref()
const resetTarget = ref(null)
const resetForm = reactive({ newPassword: '' })

const rules = {
  username: [
    { required: true, message: '请输入账号', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{3,64}$/, message: '账号只能包含字母、数字、下划线，长度 3~64', trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { pattern: PASSWORD_PATTERN, message: PASSWORD_MESSAGE, trigger: 'blur' }
  ]
}

const resetRules = {
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { pattern: PASSWORD_PATTERN, message: PASSWORD_MESSAGE, trigger: 'blur' }
  ]
}

function roleLabel(role) {
  return ROLE_LABELS[role] || role
}

function roleTagType(role) {
  return ROLE_TAG_TYPES[role] || 'info'
}

async function loadUsers() {
  loading.value = true
  try {
    const params = new URLSearchParams({
      pageNum: String(pageNum.value),
      pageSize: String(pageSize.value)
    })
    if (keyword.value.trim()) params.set('keyword', keyword.value.trim())
    if (roleFilter.value) params.set('role', roleFilter.value)
    if (statusFilter.value === 0 || statusFilter.value === 1) {
      params.set('status', String(statusFilter.value))
    }

    const data = await request(`/admin/users?${params.toString()}`)
    users.value = Array.isArray(data?.records) ? data.records : []
    total.value = Number(data?.total ?? 0)

    const maxPage = Math.max(1, Math.ceil(total.value / pageSize.value))
    if (pageNum.value > maxPage) {
      pageNum.value = maxPage
      await loadUsers()
    }
  } catch (error) {
    ElMessage.error(error.message || '用户加载失败')
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  loadUsers()
}

function handlePageChange(page) {
  if (page === pageNum.value) return
  pageNum.value = page
  loadUsers()
}

function handleSizeChange(size) {
  pageSize.value = size
  pageNum.value = 1
  loadUsers()
}

function openCreate() {
  editingId.value = null
  Object.assign(form, { username: '', name: '', role: 'student', department: '', password: '' })
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    username: row.username,
    name: row.name,
    role: row.role,
    department: row.department || '',
    password: ''
  })
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  const payload = {
    username: form.username.trim(),
    name: form.name.trim(),
    role: form.role,
    department: form.department.trim(),
    password: form.password || null
  }

  saving.value = true
  try {
    if (editingId.value) {
      await request(`/admin/users/${editingId.value}`, {
        method: 'PUT',
        body: JSON.stringify(payload)
      })
      ElMessage.success('用户已更新')
    } else {
      await request('/admin/users', {
        method: 'POST',
        body: JSON.stringify(payload)
      })
      ElMessage.success('用户已创建')
    }
    dialogVisible.value = false
    await loadUsers()
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  } finally {
    saving.value = false
  }
}

function openReset(row) {
  resetTarget.value = row
  resetForm.newPassword = ''
  resetVisible.value = true
  resetFormRef.value?.clearValidate()
}

async function submitReset() {
  const valid = await resetFormRef.value.validate().catch(() => false)
  if (!valid) return

  resetting.value = true
  try {
    await request(`/admin/users/${resetTarget.value.id}/password`, {
      method: 'PATCH',
      body: JSON.stringify({ newPassword: resetForm.newPassword })
    })
    ElMessage.success('密码已重置')
    resetVisible.value = false
  } catch (error) {
    ElMessage.error(error.message || '重置失败')
  } finally {
    resetting.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  try {
    await ElMessageBox.confirm(
      next === 0
        ? `禁用「${row.name}」后，该账号将无法登录，已登录会话立即失效。确认禁用吗？`
        : `确认启用「${row.name}」的账号吗？`,
      next === 0 ? '禁用账号' : '启用账号',
      { type: 'warning' }
    )
  } catch (_) {
    return
  }
  try {
    await request(`/admin/users/${row.id}/status?status=${next}`, { method: 'PATCH' })
    ElMessage.success(next === 0 ? '账号已禁用' : '账号已启用')
    await loadUsers()
  } catch (error) {
    ElMessage.error(error.message || '操作失败')
  }
}

onMounted(loadUsers)
</script>

<style scoped>
.user-page {
  max-width: 1240px;
  margin: 24px auto;
  padding: 0 16px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.search-bar {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.search-input {
  width: 220px;
  max-width: 100%;
}

.search-select {
  width: 150px;
}

.rule-hint {
  margin-top: 12px;
  font-size: 12px;
  line-height: 1.6;
  color: #909399;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.hint {
  font-size: 12px;
  color: #909399;
}

.field-tip {
  width: 100%;
  margin-top: 4px;
  font-size: 12px;
  color: #909399;
}

.full-width {
  width: 100%;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
  overflow-x: auto;
}

@media (max-width: 768px) {
  .pager {
    justify-content: center;
  }
}
</style>
