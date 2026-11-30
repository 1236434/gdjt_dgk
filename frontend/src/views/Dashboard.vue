<template>
  <div class="dashboard">
    <div class="page-head">
      <div>
        <h2>{{ isAdmin ? '全局数据看板' : '我的教学看板' }}</h2>
        <p class="sub">
          {{ isAdmin ? '课程、选课、成绩的整体运行情况' : '仅统计我授课课程的数据' }}
          <template v-if="updatedAt"> · 更新于 {{ updatedAt }}</template>
        </p>
      </div>
      <div class="head-actions">
        <el-select v-model="term" placeholder="学期" size="default" class="term-select" @change="load">
          <el-option v-for="item in terms" :key="item" :label="labelOf(item)" :value="item" />
        </el-select>
        <el-button :loading="loading" @click="load">刷新数据</el-button>
      </div>
    </div>

    <div v-loading="loading" class="stat-grid">
      <el-card v-for="card in cards" :key="card.label" shadow="never" class="stat-card">
        <div class="stat-label">{{ card.label }}</div>
        <div class="stat-value">
          {{ card.value }}<span class="unit">{{ card.unit }}</span>
        </div>
        <div class="stat-extra">{{ card.extra }}</div>
      </el-card>
    </div>

    <div class="panels">
      <el-card shadow="never">
        <template #header>
          <div class="card-header">
            <span>院系分布</span>
            <span class="hint">按课程数排序</span>
          </div>
        </template>
        <div v-if="overview.departments.length" class="dept-list">
          <div v-for="dept in overview.departments" :key="dept.department" class="dept-row">
            <div class="dept-head">
              <span class="dept-name">{{ dept.department || '未填写院系' }}</span>
              <span class="muted">
                {{ dept.courseCount }} 门 · {{ dept.enrollmentCount }} 人次 · {{ formatPercent(dept.utilization) }}
              </span>
            </div>
            <div class="bar">
              <div class="bar-inner" :style="{ width: barWidth(dept.utilization) }"></div>
            </div>
          </div>
        </div>
        <el-empty v-else description="暂无课程数据" :image-size="80" />
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="card-header">
            <span>热门课程 TOP {{ overview.topCourses.length }}</span>
            <span class="hint">按已选人数排序</span>
          </div>
        </template>
        <el-table :data="overview.topCourses" size="small" style="width: 100%">
          <el-table-column type="index" label="#" width="46" />
          <el-table-column prop="name" label="课程" min-width="130">
            <template #default="{ row }">
              <div>{{ row.name }}</div>
              <div class="muted small">{{ row.courseCode }} · {{ row.teacher }}</div>
            </template>
          </el-table-column>
          <el-table-column label="选课 / 容量" width="110">
            <template #default="{ row }">{{ row.selectedCount }} / {{ row.capacity }}</template>
          </el-table-column>
          <el-table-column label="利用率" width="150">
            <template #default="{ row }">
              <el-progress :percentage="Math.min(100, row.utilization)" :stroke-width="8" />
            </template>
          </el-table-column>
          <template #empty>
            <el-empty description="暂无课程" :image-size="80" />
          </template>
        </el-table>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { request } from '@/utils/request'
import { formatTerm, loadTerms } from '@/utils/term'
import { useAppStore } from '@/stores/app'

const store = useAppStore()
const isAdmin = computed(() => store.user?.role === 'admin')
const loading = ref(false)
const updatedAt = ref('')
const terms = ref([])
/** 学期展示名：优先用学期字典里教务起的名字，字典里没有才按编码生成 */
const labelOf = ref(formatTerm)
const term = ref('')

const overview = ref({
  courseCount: 0,
  openCourseCount: 0,
  studentCount: 0,
  teacherCount: 0,
  enrollmentCount: 0,
  enrolledStudentCount: 0,
  totalCapacity: 0,
  usedCapacity: 0,
  gradeCount: 0,
  passedGradeCount: 0,
  capacityUtilization: 0,
  gradePassRate: 0,
  departments: [],
  topCourses: []
})

const cards = computed(() => {
  const data = overview.value
  if (isAdmin.value) {
    return [
      { label: '课程总数', value: data.courseCount, unit: '门', extra: `开放选课 ${data.openCourseCount} 门` },
      { label: '学生 / 教师', value: data.studentCount, unit: '人', extra: `教师 ${data.teacherCount} 人` },
      {
        label: '选课人次',
        value: data.enrollmentCount,
        unit: '人次',
        extra: `覆盖 ${data.enrolledStudentCount} 名学生`
      },
      {
        label: '容量利用率',
        value: formatPercent(data.capacityUtilization),
        unit: '',
        extra: `${data.usedCapacity} / ${data.totalCapacity} 个名额`
      },
      {
        label: '成绩及格率',
        value: formatPercent(data.gradePassRate),
        unit: '',
        extra: `${data.passedGradeCount} / ${data.gradeCount} 条成绩`
      }
    ]
  }
  return [
    { label: '我的课程', value: data.courseCount, unit: '门', extra: `开放选课 ${data.openCourseCount} 门` },
    {
      label: '选课学生',
      value: data.enrolledStudentCount,
      unit: '人',
      extra: `共 ${data.enrollmentCount} 人次`
    },
    {
      label: '容量利用率',
      value: formatPercent(data.capacityUtilization),
      unit: '',
      extra: `${data.usedCapacity} / ${data.totalCapacity} 个名额`
    },
    {
      label: '成绩及格率',
      value: formatPercent(data.gradePassRate),
      unit: '',
      extra: `${data.passedGradeCount} / ${data.gradeCount} 条成绩`
    },
    { label: '成绩记录', value: data.gradeCount, unit: '条', extra: '按当前及格线统计' }
  ]
})

function formatPercent(value) {
  const number = Number(value)
  return Number.isFinite(number) ? `${number.toFixed(1)}%` : '0.0%'
}

function barWidth(value) {
  const number = Number(value)
  if (!Number.isFinite(number) || number <= 0) return '2%'
  return `${Math.min(100, number)}%`
}

async function load() {
  loading.value = true
  try {
    const suffix = term.value ? `?term=${encodeURIComponent(term.value)}` : ''
    const data = await request(`/admin/stats/overview${suffix}`)
    overview.value = { ...overview.value, ...data }
    updatedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  } catch (error) {
    ElMessage.error(error.message || '看板加载失败')
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  const { terms: termList, currentTerm, labelOf: toLabel } = await loadTerms()
  terms.value = termList
  labelOf.value = toLabel || formatTerm
  term.value = currentTerm
  load()
})
</script>

<style scoped>
.dashboard {
  max-width: 1240px;
  margin: 24px auto;
  padding: 0 16px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.page-head h2 {
  margin: 0;
  font-size: 20px;
}

.sub {
  margin: 6px 0 0;
  font-size: 12px;
  color: #909399;
}

.head-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.term-select {
  width: 190px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(190px, 1fr));
  gap: 16px;
}

.stat-card {
  border-radius: 8px;
}

.stat-label {
  font-size: 13px;
  color: #909399;
}

.stat-value {
  margin-top: 10px;
  font-size: 28px;
  font-weight: 700;
  color: #303133;
  line-height: 1.1;
}

.unit {
  margin-left: 4px;
  font-size: 13px;
  font-weight: 400;
  color: #909399;
}

.stat-extra {
  margin-top: 8px;
  font-size: 12px;
  color: #909399;
}

.panels {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.2fr);
  gap: 16px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.hint {
  font-size: 12px;
  color: #909399;
}

.muted {
  color: #909399;
}

.small {
  font-size: 12px;
}

.dept-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.dept-head {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  margin-bottom: 6px;
  gap: 8px;
}

.dept-name {
  font-weight: 600;
  color: #303133;
}

.bar {
  height: 8px;
  border-radius: 4px;
  background: #ecf5ff;
  overflow: hidden;
}

.bar-inner {
  height: 100%;
  border-radius: 4px;
  background: linear-gradient(90deg, #79bbff, #409eff);
  transition: width 0.4s ease;
}

@media (max-width: 900px) {
  .panels {
    grid-template-columns: 1fr;
  }
}
</style>
