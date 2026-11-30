<template>
  <div class="course-page">
    <el-card class="search-card">
      <div class="search-bar">
        <el-input
          v-model="keyword"
          placeholder="课程名称 / 课程编号 / 教师"
          clearable
          class="search-input"
          @keyup.enter="search"
        />
        <el-input v-model="department" placeholder="开课院系" clearable class="search-input" />
        <el-select v-model="term" placeholder="学期" class="search-input" @change="search">
          <el-option v-for="item in terms" :key="item" :label="labelOf(item)" :value="item" />
        </el-select>
        <el-button type="primary" :loading="loading" @click="search">查询课程</el-button>
      </div>
    </el-card>

    <el-card>
      <template #header>
        <div class="card-header">
          <span>可选课程</span>
          <span class="hint">
            {{ labelOf(term || policy.currentTerm) }} · 共 {{ total }} 门 · 先修课需成绩 ≥ {{ policy.passingScore }} 分
            <template v-if="!policy.enrollOpen"> · <span class="warn">当前不在选课开放时间</span></template>
          </span>
        </div>
      </template>
      <el-table v-loading="loading" :data="courses" border style="width: 100%">
        <el-table-column prop="courseCode" label="课程编号" width="120" />
        <el-table-column prop="name" label="课程名称" min-width="140" />
        <el-table-column prop="teacher" label="教师" width="100" />
        <el-table-column prop="department" label="开课院系" width="130" />
        <el-table-column label="上课时间" min-width="240">
          <template #default="{ row }">
            <template v-if="row.schedules && row.schedules.length">
              <div v-for="(line, index) in formatSchedules(row.schedules)" :key="index" class="schedule-line">
                {{ line }}
              </div>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="credit" label="学分" width="80" />
        <el-table-column label="先修课程（按成绩）" min-width="170">
          <template #default="{ row }">
            <template v-if="row.prerequisites && row.prerequisites.length">
              <el-tag
                v-for="item in row.prerequisites"
                :key="item.id"
                size="small"
                :type="passedCourseIds.has(item.id) ? 'success' : 'info'"
                class="prereq-tag"
              >
                {{ item.name }}{{ passedCourseIds.has(item.id) ? ' · 已修' : ' · 未修' }}
              </el-tag>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="容量 / 已选" width="120">
          <template #default="{ row }">{{ row.selectedCount }} / {{ row.capacity }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '开放' : '关闭' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="!selectedIds.has(row.id)"
              type="primary"
              link
              :disabled="row.status !== 1 || row.selectedCount >= row.capacity || !policy.enrollOpen"
              @click="enroll(row)"
            >
              选课
            </el-button>
            <el-tag v-else type="warning" size="small">已选</el-tag>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="没有符合条件的课程" />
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

    <el-card>
      <template #header>
        <div class="card-header">
          <span>我的已选课程</span>
          <span class="hint">
            共 {{ myCourses.length }} 门 · {{ myCredits }} / {{ policy.maxCredits }} 学分
            <template v-if="!policy.cancelAllowed">
              · <span class="warn">已过退课截止时间</span>
            </template>
          </span>
        </div>
      </template>
      <el-table :data="myCourses" border style="width: 100%">
        <el-table-column prop="courseCode" label="课程编号" width="120" />
        <el-table-column label="课程名称" min-width="160">
          <template #default="{ row }">
            {{ row.name }}
            <el-tag v-if="row.retake" type="warning" size="small" class="retake-tag">重修</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="teacher" label="教师" width="100" />
        <el-table-column label="上课时间" min-width="240">
          <template #default="{ row }">
            <template v-if="row.schedules && row.schedules.length">
              <div v-for="(line, index) in formatSchedules(row.schedules)" :key="index" class="schedule-line">
                {{ line }}
              </div>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="credit" label="学分" width="80" />
        <el-table-column label="先修课程" min-width="140">
          <template #default="{ row }">
            <template v-if="row.prerequisites && row.prerequisites.length">
              <el-tag
                v-for="item in row.prerequisites"
                :key="item.id"
                size="small"
                type="info"
                class="prereq-tag"
              >
                {{ item.name }}
              </el-tag>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-tooltip
              :disabled="policy.cancelAllowed"
              content="已过退课截止时间，如需退课请联系教务"
              placement="top"
            >
              <span>
                <el-button type="danger" link :disabled="!policy.cancelAllowed" @click="cancel(row)">
                  退课
                </el-button>
              </span>
            </el-tooltip>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="还没有选课" />
        </template>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { request } from '@/utils/request'
import { formatSchedules } from '@/utils/format'
import { formatTerm, loadTerms } from '@/utils/term'

const keyword = ref('')
const department = ref('')
const terms = ref([])
/** 学期展示名：优先用学期字典里教务起的名字，字典里没有才按编码生成 */
const labelOf = ref(formatTerm)
const term = ref('')
const courses = ref([])
const myCourses = ref([])
const loading = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)

const selectedIds = computed(() => new Set(myCourses.value.map((course) => course.id)))

// 已修课程：成绩达到及格线的课程 ID。先修课校验以此为准，选过课但没成绩不算已修
const myGrades = ref([])
const passedCourseIds = computed(
  () => new Set(myGrades.value.filter((grade) => grade.passed).map((grade) => grade.courseId))
)

// 选课规则：学分上限、先修课及格线与退课截止时间，由后端下发，前端只负责提前提示
const policy = ref({
  currentTerm: '',
  maxCredits: 30,
  passingScore: 60,
  enrollStart: null,
  enrollEnd: null,
  enrollOpen: true,
  cancelDeadline: null,
  cancelAllowed: true
})
const myCredits = computed(() =>
  myCourses.value.reduce((sum, course) => sum + Number(course.credit || 0), 0)
)

async function loadPolicy() {
  try {
    policy.value = await request('/enrollments/policy')
  } catch (_) {
    // 拿不到规则不影响选课主流程，后端仍会做最终校验
  }
}

async function loadCourses() {
  loading.value = true
  try {
    const params = new URLSearchParams({
      pageNum: String(pageNum.value),
      pageSize: String(pageSize.value)
    })
    if (keyword.value.trim()) params.set('keyword', keyword.value.trim())
    if (department.value.trim()) params.set('department', department.value.trim())
    if (term.value) params.set('term', term.value)

    const data = await request(`/courses?${params.toString()}`)
    courses.value = Array.isArray(data?.records) ? data.records : []
    total.value = Number(data?.total ?? 0)

    // 页码越界兜底：筛选后数据变少时当前页可能已不存在，回退到最后一页
    const maxPage = Math.max(1, Math.ceil(total.value / pageSize.value))
    if (pageNum.value > maxPage) {
      pageNum.value = maxPage
      await loadCourses()
    }
  } catch (error) {
    ElMessage.error(error.message || '课程加载失败')
  } finally {
    loading.value = false
  }
}

/** 查询条件变化后必须回到第 1 页，否则会停在旧页码上看到空列表 */
function search() {
  pageNum.value = 1
  loadCourses()
}

function handlePageChange(page) {
  if (page === pageNum.value) return
  pageNum.value = page
  loadCourses()
}

function handleSizeChange(size) {
  pageSize.value = size
  pageNum.value = 1
  loadCourses()
}

async function loadMyCourses() {
  try {
    const suffix = term.value ? `?term=${encodeURIComponent(term.value)}` : ''
    myCourses.value = await request(`/enrollments/my${suffix}`)
  } catch (error) {
    ElMessage.error(error.message || '已选课程加载失败')
  }
}

/** 先修课标注用：拿到自己所有成绩，及格课程 ID 集合即「已修」 */
async function loadMyGrades() {
  try {
    myGrades.value = await request('/grades/my')
  } catch (_) {
    // 成绩拉不到时先修课统一显示未修，不影响选课主流程
  }
}

async function enroll(course) {
  try {
    await request('/enrollments', {
      method: 'POST',
      body: JSON.stringify({ courseId: course.id })
    })
    ElMessage.success(`已选择「${course.name}」`)
    await Promise.all([loadCourses(), loadMyCourses()])
  } catch (error) {
    ElMessage.error(error.message || '选课失败')
  }
}

async function cancel(course) {
  try {
    await ElMessageBox.confirm(`确认退选「${course.name}」吗？`, '提示', { type: 'warning' })
    await request(`/enrollments?courseId=${course.id}`, { method: 'DELETE' })
    ElMessage.success('退课成功')
    await Promise.all([loadCourses(), loadMyCourses()])
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(error.message || '退课失败')
    }
  }
}

onMounted(async () => {
  const { terms: termList, currentTerm, labelOf: toLabel } = await loadTerms()
  terms.value = termList
  labelOf.value = toLabel || formatTerm
  term.value = currentTerm
  loadPolicy()
  loadCourses()
  loadMyCourses()
  loadMyGrades()
})
</script>

<style scoped>
.course-page {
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
  width: 260px;
  max-width: 100%;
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

.muted {
  color: #c0c4cc;
}

.warn {
  color: #e6a23c;
}

.prereq-tag {
  margin: 2px 4px 2px 0;
}

.retake-tag {
  margin-left: 6px;
}

.schedule-line {
  font-size: 12px;
  line-height: 1.6;
  color: #606266;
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
