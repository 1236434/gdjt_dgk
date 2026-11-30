<template>
  <div class="timetable-page">
    <el-card class="credits-card">
      <div class="credits">
        <span class="credits-label">本学期已选总学分</span>
        <span class="credits-value">{{ credits }}</span>
        <span class="credits-unit">分</span>
        <el-select v-model="term" class="term-select" size="small" @change="loadData">
          <el-option v-for="item in terms" :key="item" :label="labelOf(item)" :value="item" />
        </el-select>
      </div>
    </el-card>

    <el-card v-loading="loading" element-loading-text="课表加载中..." class="grid-card">
      <template #header>
        <div class="card-header">
          <span>我的课表</span>
          <div class="header-right">
            <span class="hint">同一门课一周多次上课会分别显示</span>
            <el-button size="small" :loading="exporting" @click="exportCalendar">导出日历</el-button>
          </div>
        </div>
      </template>

      <div class="grid-scroll">
        <div
          class="timetable-grid"
          :style="{
            gridTemplateColumns: `64px repeat(7, minmax(118px, 1fr))`,
            gridTemplateRows: `44px repeat(${sections.length}, 58px)`
          }"
        >
          <div class="grid-cell header-cell corner">节次</div>
          <div
            v-for="day in weekdays"
            :key="day.value"
            class="grid-cell header-cell"
          >
            {{ day.label }}
          </div>

          <template v-for="section in sections" :key="section">
            <div class="grid-cell section-cell">{{ section }}</div>
            <div
              v-for="day in weekdays"
              :key="`cell-${section}-${day.value}`"
              class="grid-cell background-cell"
              :style="{ gridColumn: day.value + 1, gridRow: section + 1 }"
            />
          </template>

          <div
            v-for="(item, index) in courses"
            :key="`course-${index}`"
            class="course-block"
            :style="{
              gridColumn: item.dayOfWeek + 1,
              gridRow: `${item.startSection + 1} / span ${item.endSection - item.startSection + 1}`,
              '--course-color': courseColor(item.courseName)
            }"
            :title="`${item.courseName}｜${item.location}｜第${item.startSection}-${item.endSection}节`"
          >
            <div class="course-name">{{ item.courseName }}</div>
            <div class="course-meta">{{ item.location }}</div>
            <div class="course-meta">第{{ item.startSection }}-{{ item.endSection }}节</div>
            <div class="course-meta">第{{ item.startWeek }}-{{ item.endWeek }}周</div>
          </div>
        </div>
      </div>

      <el-empty
        v-if="!loading && courses.length === 0"
        description="本学期暂无课程安排"
      />
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { download, request } from '@/utils/request'
import { formatTerm, loadTerms } from '@/utils/term'

const weekdays = [
  { value: 1, label: '周一' },
  { value: 2, label: '周二' },
  { value: 3, label: '周三' },
  { value: 4, label: '周四' },
  { value: 5, label: '周五' },
  { value: 6, label: '周六' },
  { value: 7, label: '周日' }
]

const courses = ref([])
const credits = ref(0)
const terms = ref([])
/** 学期展示名：优先用学期字典里教务起的名字，字典里没有才按编码生成 */
const labelOf = ref(formatTerm)
const term = ref('')
const loading = ref(false)
const exporting = ref(false)

const sections = computed(() => {
  const maxSection = courses.value.reduce(
    (max, item) => Math.max(max, item.endSection),
    12
  )
  return Array.from({ length: maxSection }, (_, index) => index + 1)
})

function normalizeCourses(data) {
  if (!Array.isArray(data)) return []
  return data
    .map((item) => ({
      courseName: item.courseName || '未命名课程',
      dayOfWeek: Number(item.dayOfWeek),
      startSection: Number(item.startSection),
      endSection: Number(item.endSection),
      location: item.location || '',
      startWeek: Number(item.startWeek) || 1,
      endWeek: Number(item.endWeek) || 1
    }))
    .filter(
      (item) =>
        item.dayOfWeek >= 1 &&
        item.dayOfWeek <= 7 &&
        item.startSection >= 1 &&
        item.endSection >= item.startSection &&
        item.startWeek >= 1 &&
        item.endWeek >= item.startWeek
    )
}

function normalizeCredits(data) {
  if (typeof data === 'number') return data
  if (data && typeof data === 'object') {
    return Number(data.credits ?? data.totalCredits ?? 0) || 0
  }
  return 0
}

function courseColor(name) {
  const palette = ['#409eff', '#67c23a', '#e6a23c', '#f56c6c', '#909399', '#8e71c7', '#00b4b8']
  let hash = 0
  for (const char of String(name)) {
    hash = (hash * 31 + char.charCodeAt(0)) >>> 0
  }
  return palette[hash % palette.length]
}

async function loadData() {
  loading.value = true
  try {
    const suffix = term.value ? `?term=${encodeURIComponent(term.value)}` : ''
    const [timetableResult, creditsResult] = await Promise.allSettled([
      request(`/timetable/my${suffix}`),
      request(`/credits/my${suffix}`)
    ])

    if (timetableResult.status === 'fulfilled') {
      courses.value = normalizeCourses(timetableResult.value)
    } else {
      ElMessage.error(`课表加载失败：${timetableResult.reason?.message || '未知错误'}`)
    }

    if (creditsResult.status === 'fulfilled') {
      credits.value = normalizeCredits(creditsResult.value)
    } else {
      ElMessage.error(`学分加载失败：${creditsResult.reason?.message || '未知错误'}`)
    }
  } finally {
    loading.value = false
  }
}

async function exportCalendar() {
  exporting.value = true
  try {
    const suffix = term.value ? `?term=${encodeURIComponent(term.value)}` : ''
    await download(`/timetable/export${suffix}`, `timetable-${term.value || 'current'}.ics`)
    ElMessage.success('已导出 .ics，可导入手机或电脑日历')
  } catch (error) {
    ElMessage.error(error.message || '导出失败')
  } finally {
    exporting.value = false
  }
}

onMounted(async () => {
  const { terms: termList, currentTerm, labelOf: toLabel } = await loadTerms()
  terms.value = termList
  labelOf.value = toLabel || formatTerm
  term.value = currentTerm
  loadData()
})
</script>

<style scoped>
.timetable-page {
  max-width: 1240px;
  margin: 24px auto;
  padding: 0 16px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.credits-card :deep(.el-card__body) {
  padding: 16px 20px;
}

.credits {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.term-select {
  margin-left: auto;
  width: 200px;
}

.credits-label {
  font-size: 14px;
  color: #606266;
}

.credits-value {
  font-size: 28px;
  font-weight: 700;
  color: #409eff;
}

.credits-unit {
  font-size: 14px;
  color: #606266;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.hint {
  font-size: 12px;
  color: #909399;
}

.grid-scroll {
  overflow-x: auto;
}

.timetable-grid {
  display: grid;
  min-width: 920px;
  border-right: 1px solid #ebeef5;
  border-bottom: 1px solid #ebeef5;
  background: #fff;
}

.grid-cell {
  display: flex;
  align-items: center;
  justify-content: center;
  border-top: 1px solid #ebeef5;
  border-left: 1px solid #ebeef5;
}

.header-cell {
  background: #f5f7fa;
  font-size: 13px;
  font-weight: 600;
  color: #606266;
}

.section-cell {
  font-size: 13px;
  color: #909399;
}

.background-cell {
  min-height: 58px;
}

.course-block {
  position: relative;
  z-index: 2;
  margin: 3px;
  padding: 6px 8px;
  border-radius: 6px;
  border-left: 4px solid var(--course-color);
  background: #f5f7fa;
  background: color-mix(in srgb, var(--course-color) 12%, white);
  overflow: hidden;
  font-size: 12px;
  line-height: 1.5;
}

.course-name {
  font-weight: 600;
  color: #303133;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.course-meta {
  color: #606266;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
</style>
