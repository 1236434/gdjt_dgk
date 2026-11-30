<template>
  <div class="audit-page">
    <el-card class="search-card">
      <div class="search-bar">
        <el-input
          v-model="keyword"
          placeholder="操作人 / 描述关键字"
          clearable
          class="search-input"
          @keyup.enter="search"
        />
        <el-select v-model="actionFilter" placeholder="全部操作" clearable class="search-select">
          <el-option v-for="(label, code) in actionOptions" :key="code" :label="label" :value="code" />
        </el-select>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          range-separator="至"
          class="search-date"
        />
        <el-button type="primary" :loading="loading" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>
      <div class="rule-hint">
        审计记录只读、不可编辑或删除。操作人姓名是写入当时的快照，账号后续改名或删除都不影响这里的追溯。
      </div>
    </el-card>

    <el-card>
      <template #header>
        <div class="card-header">
          <span>操作记录</span>
          <span class="hint">共 {{ total }} 条</span>
        </div>
      </template>

      <el-table v-loading="loading" :data="logs" border style="width: 100%">
        <el-table-column prop="createdAt" label="时间" width="170" />
        <el-table-column label="操作人" width="150">
          <template #default="{ row }">
            <div>{{ row.operatorName || '—' }}</div>
            <div class="sub">{{ row.operatorRole ? roleLabel(row.operatorRole) : '' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130">
          <template #default="{ row }">
            <el-tag :type="actionTagType(row.action)" size="small">{{ row.actionLabel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="detail" label="描述" min-width="320" show-overflow-tooltip />
        <el-table-column label="IP" width="140">
          <template #default="{ row }">{{ row.ip || '—' }}</template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!loading && logs.length === 0" description="没有符合条件的记录" />

      <div class="pager">
        <el-pagination
          :current-page="pageNum"
          :page-size="pageSize"
          :page-sizes="[20, 50, 100]"
          :total="total"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { request } from '@/utils/request'

const ROLE_LABELS = { student: '学生', teacher: '教师', admin: '管理员' }

const keyword = ref('')
const actionFilter = ref('')
const dateRange = ref([])
const logs = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(20)
const loading = ref(false)
const actionOptions = ref({})

function roleLabel(role) {
  return ROLE_LABELS[role] || role
}

/** 按操作类型分组上色，扫一眼就能看出是成绩、账号还是课程变更 */
function actionTagType(action) {
  if (!action) return 'info'
  if (action.startsWith('GRADE')) return 'warning'
  if (action.startsWith('USER') || action === 'PASSWORD_CHANGE') return 'danger'
  if (action.startsWith('COURSE')) return 'success'
  return 'info'
}

async function loadActions() {
  try {
    const data = await request('/admin/audit-logs/actions')
    actionOptions.value = data || {}
  } catch {
    // 下拉拿不到不影响主列表，静默降级为「全部操作」
    actionOptions.value = {}
  }
}

async function loadLogs() {
  loading.value = true
  try {
    const params = new URLSearchParams()
    if (keyword.value.trim()) params.set('keyword', keyword.value.trim())
    if (actionFilter.value) params.set('action', actionFilter.value)
    if (Array.isArray(dateRange.value) && dateRange.value.length === 2) {
      params.set('from', dateRange.value[0])
      params.set('to', dateRange.value[1])
    }
    params.set('pageNum', String(pageNum.value))
    params.set('pageSize', String(pageSize.value))

    const data = await request(`/admin/audit-logs?${params.toString()}`)
    logs.value = Array.isArray(data?.records) ? data.records : []
    total.value = Number(data?.total ?? 0)

    const maxPage = Math.max(1, Math.ceil(total.value / pageSize.value))
    if (pageNum.value > maxPage) {
      pageNum.value = maxPage
      await loadLogs()
    }
  } catch (error) {
    ElMessage.error(error.message || '审计记录加载失败')
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  loadLogs()
}

function reset() {
  keyword.value = ''
  actionFilter.value = ''
  dateRange.value = []
  pageNum.value = 1
  loadLogs()
}

function handlePageChange(page) {
  if (page === pageNum.value) return
  pageNum.value = page
  loadLogs()
}

function handleSizeChange(size) {
  pageSize.value = size
  pageNum.value = 1
  loadLogs()
}

onMounted(async () => {
  await loadActions()
  await loadLogs()
})
</script>

<style scoped>
.audit-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.search-card :deep(.el-card__body) {
  padding-bottom: 12px;
}

.search-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
}

.search-input {
  width: 220px;
}

.search-select {
  width: 160px;
}

.search-date {
  width: 260px;
}

.rule-hint {
  margin-top: 12px;
  font-size: 12px;
  line-height: 1.6;
  color: #909399;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.hint {
  font-size: 12px;
  color: #909399;
}

.sub {
  font-size: 12px;
  color: #909399;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
  overflow-x: auto;
}

@media (max-width: 768px) {
  .search-input,
  .search-select,
  .search-date {
    width: 100%;
  }

  .pager {
    justify-content: center;
  }
}
</style>
