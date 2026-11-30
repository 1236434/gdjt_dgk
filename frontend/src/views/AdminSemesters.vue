<template>
  <div class="semester-page">
    <el-card class="intro-card">
      <div class="intro">
        <div>
          <div class="intro-title">学期管理</div>
          <div class="intro-text">
            学期是选课、课表、学分统计和看板的口径。当前学期决定学生能选哪些课，
            切换后立即生效，不需要重启服务。
          </div>
        </div>
        <div class="intro-current">
          <div class="intro-label">当前学期</div>
          <div class="intro-value">{{ currentLabel }}</div>
        </div>
      </div>
    </el-card>

    <el-card>
      <template #header>
        <div class="card-header">
          <span>学期列表</span>
          <div class="header-actions">
            <span class="hint">共 {{ semesters.length }} 个学期</span>
            <el-button type="success" @click="openCreate">新增学期</el-button>
          </div>
        </div>
      </template>

      <el-table v-loading="loading" :data="semesters" border style="width: 100%">
        <el-table-column label="学期" width="200">
          <template #default="{ row }">
            <div class="term-code">{{ row.term }}</div>
            <div class="sub">{{ row.label }}</div>
          </template>
        </el-table-column>
        <el-table-column label="起止日期" width="240">
          <template #default="{ row }">
            <span v-if="row.startDate || row.endDate">
              {{ row.startDate || '未填' }} ~ {{ row.endDate || '未填' }}
            </span>
            <span v-else class="sub">未填写</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag v-if="row.current" type="success" size="small">当前学期</el-tag>
            <el-tag v-else type="info" size="small">历史 / 未来</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" min-width="240">
          <template #default="{ row }">
            <el-button v-if="!row.current" link type="primary" :loading="busyTerm === row.term"
                       @click="setCurrent(row)">
              设为当前
            </el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" :disabled="row.current" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!loading && semesters.length === 0" description="还没有学期，先新增一个" />
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑学期' : '新增学期'" width="460px" @closed="resetForm">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="学期编码" prop="term">
          <el-input v-model="form.term" :disabled="editing" placeholder="如 2026-2027-1" maxlength="20" />
          <div class="form-hint">格式为「起始学年-结束学年-学期序号」，如 2026-2027-1；创建后不可修改</div>
        </el-form-item>
        <el-form-item label="显示名称" prop="name">
          <el-input v-model="form.name" placeholder="留空按编码自动生成" maxlength="64" />
        </el-form-item>
        <el-form-item label="开始日期" prop="startDate">
          <el-date-picker v-model="form.startDate" type="date" value-format="YYYY-MM-DD"
                          placeholder="选填" style="width: 100%" />
        </el-form-item>
        <el-form-item label="结束日期" prop="endDate">
          <el-date-picker v-model="form.endDate" type="date" value-format="YYYY-MM-DD"
                          placeholder="选填" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { request } from '@/utils/request'
import { clearTermCache, formatTerm } from '@/utils/term'

/** 与后端 TermFormat 保持一致的格式校验 */
const TERM_PATTERN = /^\d{4}-\d{4}-[1-3]$/

const semesters = ref([])
const loading = ref(false)
const saving = ref(false)
const busyTerm = ref('')
const dialogVisible = ref(false)
const editing = ref(false)
const formRef = ref(null)
const form = ref({ term: '', name: '', startDate: '', endDate: '' })

const currentLabel = computed(() => {
  const found = semesters.value.find((item) => item.current)
  return found ? found.label : '未设置'
})

const rules = {
  term: [
    { required: true, message: '请填写学期编码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value && !TERM_PATTERN.test(value.trim())) {
          callback(new Error('格式应为 2026-2027-1'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}

async function loadSemesters() {
  loading.value = true
  try {
    const data = await request('/semesters')
    semesters.value = Array.isArray(data) ? data : []
  } catch (error) {
    ElMessage.error(error.message || '学期列表加载失败')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editing.value = false
  form.value = { term: '', name: '', startDate: '', endDate: '' }
  dialogVisible.value = true
}

function openEdit(row) {
  editing.value = true
  form.value = {
    term: row.term,
    name: row.label === formatTerm(row.term) ? '' : row.label,
    startDate: row.startDate || '',
    endDate: row.endDate || ''
  }
  dialogVisible.value = true
}

function resetForm() {
  formRef.value?.clearValidate()
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    const payload = {
      name: form.value.name?.trim() || '',
      startDate: form.value.startDate || null,
      endDate: form.value.endDate || null
    }
    if (editing.value) {
      await request(`/admin/semesters/${encodeURIComponent(form.value.term)}`, {
        method: 'PUT',
        body: JSON.stringify(payload)
      })
      ElMessage.success('学期已更新')
    } else {
      await request('/admin/semesters', {
        method: 'POST',
        body: JSON.stringify({ ...payload, term: form.value.term.trim() })
      })
      ElMessage.success('学期已新增')
    }
    clearTermCache()
    dialogVisible.value = false
    await loadSemesters()
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function setCurrent(row) {
  try {
    await ElMessageBox.confirm(
      `切换后学生只能选「${row.label}」的课程，课表、学分和看板也会跟着变。确定切换吗？`,
      '切换当前学期',
      { type: 'warning', confirmButtonText: '确定切换', cancelButtonText: '取消' }
    )
  } catch (_) {
    return
  }
  busyTerm.value = row.term
  try {
    await request(`/admin/semesters/${encodeURIComponent(row.term)}/current`, { method: 'PATCH' })
    ElMessage.success(`当前学期已切换为 ${row.label}`)
    clearTermCache()
    await loadSemesters()
  } catch (error) {
    ElMessage.error(error.message || '切换失败')
  } finally {
    busyTerm.value = ''
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `删除学期「${row.label}」？只有该学期下没有任何课程和成绩时才能删除。`,
      '删除学期',
      { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' }
    )
  } catch (_) {
    return
  }
  try {
    await request(`/admin/semesters/${encodeURIComponent(row.term)}`, { method: 'DELETE' })
    ElMessage.success('学期已删除')
    clearTermCache()
    await loadSemesters()
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}

onMounted(loadSemesters)
</script>

<style scoped>
.semester-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 16px;
}

.intro-card :deep(.el-card__body) {
  padding: 16px 20px;
}

.intro {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
}

.intro-title {
  font-size: 16px;
  font-weight: 600;
  margin-bottom: 6px;
}

.intro-text {
  font-size: 13px;
  line-height: 1.6;
  color: #909399;
  max-width: 620px;
}

.intro-current {
  text-align: right;
  white-space: nowrap;
}

.intro-label {
  font-size: 12px;
  color: #909399;
}

.intro-value {
  font-size: 16px;
  font-weight: 600;
  color: #409eff;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.hint {
  font-size: 12px;
  color: #909399;
}

.sub {
  font-size: 12px;
  color: #909399;
}

.term-code {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 13px;
}

.form-hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.4;
  color: #909399;
}

@media (max-width: 768px) {
  .intro {
    flex-direction: column;
    align-items: flex-start;
  }

  .intro-current {
    text-align: left;
  }
}
</style>
