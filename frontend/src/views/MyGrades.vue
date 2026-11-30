<template>
  <div class="grade-page">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>我的成绩</span>
          <div class="header-right">
            <el-select v-model="term" placeholder="全部学期" clearable size="small" class="term-select"
                       @change="loadGrades">
              <el-option v-for="item in terms" :key="item" :label="labelOf(item)" :value="item" />
            </el-select>
            <span class="hint">
              {{ summary.attempts }} 条成绩 · {{ summary.courseCount }} 门课
              · 及格 {{ summary.passedCourses }} 门 · 已修 {{ earnedCreditsText }} 学分
              <template v-if="summary.retakeCourses > 0">
                · 重修 {{ summary.retakeCourses }} 门
              </template>
              · 及格线 {{ policy.passingScore }} 分
            </span>
            <el-button size="small" :loading="exporting" @click="exportGrades">
              导出成绩单
            </el-button>
          </div>
        </div>
      </template>

      <el-table v-loading="loading" :data="grades" border style="width: 100%">
        <el-table-column prop="courseCode" label="课程编号" width="130" />
        <el-table-column prop="courseName" label="课程名称" min-width="160" />
        <el-table-column prop="credit" label="学分" width="80" />
        <el-table-column label="学期" width="150">
          <template #default="{ row }">{{ row.term || '—' }}</template>
        </el-table-column>
        <el-table-column label="成绩" width="100">
          <template #default="{ row }">
            <span :class="row.passed ? 'score-pass' : 'score-fail'">{{ formatScore(row.score) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结果" width="100">
          <template #default="{ row }">
            <el-tag :type="row.passed ? 'success' : 'danger'" size="small">
              {{ row.passed ? '及格' : '不及格' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="修读次数" width="110">
          <template #default="{ row }">
            <el-tag v-if="row.retake" type="warning" size="small">第 {{ row.attemptNo }} 次</el-tag>
            <span v-else class="hint">第 1 次</span>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="录入时间" width="180" />
        <template #empty>
          <el-empty description="还没有成绩记录，成绩由教务录入后会显示在这里" />
        </template>
      </el-table>

      <div class="footnote">
        先修课是否「已修」按成绩判定：先修课有 {{ policy.passingScore }} 分及以上的成绩才能选后续课程。
        已修学分与及格门数按<b>课程编号去重</b>统计（重修只算一次，取最高分），
        上方「条数」则是每次考试都算一条。
        「导出成绩单」导的是全部学期的完整记录，不受上方学期筛选影响。
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { download, request } from '@/utils/request'
import { formatTerm, loadTerms } from '@/utils/term'

const grades = ref([])
const loading = ref(false)
const exporting = ref(false)
const terms = ref([])
const term = ref('')
const labelOf = ref(formatTerm)
const policy = ref({ passingScore: 60 })

/**
 * 汇总由后端算：重修会让同一门课出现多条成绩，
 * 前端自己累加会把「已修学分」算重（修两次 4 学分课 → 8 学分）。
 */
const summary = ref({
  courseCount: 0,
  passedCourses: 0,
  earnedCredits: 0,
  weightedAverage: null,
  attempts: 0,
  retakeCourses: 0
})

const earnedCreditsText = computed(() => {
  const value = Number(summary.value.earnedCredits || 0)
  return Number.isFinite(value) ? String(Number(value.toFixed(2))) : '0'
})

function formatScore(score) {
  const value = Number(score)
  return Number.isFinite(value) ? value.toFixed(1) : '—'
}

async function loadPolicy() {
  try {
    policy.value = await request('/enrollments/policy')
  } catch (_) {
    // 拿不到及格线时仍展示成绩，具体判定由后端返回的 passed 决定
  }
}

async function loadGrades() {
  loading.value = true
  try {
    // 不选学期表示看全部：学生查历史成绩（重修、往届）是常态，默认不筛选
    const suffix = term.value ? `?term=${encodeURIComponent(term.value)}` : ''
    const [list, stats] = await Promise.all([
      request(`/grades/my${suffix}`),
      request(`/grades/my/summary${suffix}`)
    ])
    grades.value = Array.isArray(list) ? list : []
    if (stats) summary.value = stats
  } catch (error) {
    ElMessage.error(error.message || '成绩加载失败')
  } finally {
    loading.value = false
  }
}

async function exportGrades() {
  exporting.value = true
  try {
    await download('/grades/my/export', 'my-grades.csv')
  } catch (error) {
    ElMessage.error(error.message || '导出失败')
  } finally {
    exporting.value = false
  }
}

onMounted(async () => {
  loadPolicy()
  const { terms: termList, labelOf: toLabel } = await loadTerms()
  terms.value = termList
  labelOf.value = toLabel || formatTerm
  loadGrades()
})
</script>

<style scoped>
.grade-page {
  max-width: 1200px;
  margin: 24px auto;
  padding: 0 16px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.term-select {
  width: 200px;
}

.hint {
  font-size: 12px;
  color: #909399;
}

.score-pass {
  color: #67c23a;
  font-weight: 600;
}

.score-fail {
  color: #f56c6c;
  font-weight: 600;
}

.footnote {
  margin-top: 12px;
  font-size: 12px;
  line-height: 1.6;
  color: #909399;
}
</style>
