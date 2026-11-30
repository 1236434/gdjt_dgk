<template>
  <div class="admin-page">
    <el-card>
      <div class="toolbar">
        <el-input
          v-model="keyword"
          placeholder="课程名称 / 课程编号 / 教师"
          clearable
          class="toolbar-input"
          @keyup.enter="search"
        />
        <el-input
          v-model="department"
          placeholder="开课院系"
          clearable
          class="toolbar-input"
          @keyup.enter="search"
        />
        <el-select v-model="term" placeholder="全部学期" clearable class="toolbar-select" @change="search">
          <el-option v-for="item in semesters" :key="item.term" :label="item.label" :value="item.term" />
        </el-select>
        <el-button type="primary" :loading="loading" @click="search">查询</el-button>
        <div class="toolbar-spacer" />
        <el-button v-if="isAdmin" type="success" @click="openCreate">新增课程</el-button>
      </div>
    </el-card>

    <el-card>
      <template #header>
        <div class="card-header">
          <span>{{ isAdmin ? '课程管理' : '我授课的课程' }}</span>
          <span class="hint">共 {{ total }} 门</span>
        </div>
      </template>

      <el-table v-loading="loading" :data="courses" border style="width: 100%">
        <el-table-column prop="courseCode" label="课程编号" width="120" />
        <el-table-column label="学期" width="160">
          <template #default="{ row }">{{ formatTerm(row.term) }}</template>
        </el-table-column>
        <el-table-column prop="name" label="课程名称" min-width="130" />
        <el-table-column prop="teacher" label="教师" width="100" />
        <el-table-column prop="department" label="开课院系" width="120" />
        <el-table-column prop="credit" label="学分" width="70" />
        <el-table-column label="容量 / 已选" width="110">
          <template #default="{ row }">{{ row.selectedCount }} / {{ row.capacity }}</template>
        </el-table-column>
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
        <el-table-column label="先修课程" min-width="150">
          <template #default="{ row }">
            <template v-if="row.prerequisites && row.prerequisites.length">
              <el-tag v-for="item in row.prerequisites" :key="item.id" size="small" type="info" class="prereq-tag">
                {{ item.name }}
              </el-tag>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '开放' : '关闭' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" :width="isAdmin ? 300 : 110" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEnrollments(row)">选课名单</el-button>
            <template v-if="isAdmin">
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button link :type="row.status === 1 ? 'warning' : 'success'" @click="toggleStatus(row)">
                {{ row.status === 1 ? '关闭' : '开放' }}
              </el-button>
              <el-button link type="danger" @click="removeCourse(row)">删除</el-button>
            </template>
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

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑课程' : '新增课程'"
      width="760px"
      top="6vh"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="课程编号" prop="courseCode">
              <el-input v-model="form.courseCode" maxlength="32" placeholder="如 CS101" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="开课学期" prop="term">
              <!-- 只允许从学期字典里选：手打会打出 2025-2026-01 这类幽灵学期，列表排序和筛选都会跟着乱 -->
              <el-select v-model="form.term" filterable placeholder="选择开课学期" class="term-select">
                <el-option v-for="item in semesters" :key="item.term" :label="item.label" :value="item.term" />
              </el-select>
              <div v-if="isAdmin" class="form-hint">找不到目标学期？先到「学期管理」新增</div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="课程名称" prop="name">
              <el-input v-model="form.name" maxlength="100" placeholder="如 数据结构" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="授课教师" prop="teacher">
              <el-select
                v-model="form.teacherId"
                filterable
                clearable
                placeholder="选择教师账号（也可直接填姓名）"
                class="teacher-select"
                @change="handleTeacherChange"
              >
                <el-option
                  v-for="teacher in teacherOptions"
                  :key="teacher.id"
                  :label="`${teacher.name}（${teacher.username}）`"
                  :value="teacher.id"
                />
              </el-select>
              <el-input
                v-if="!form.teacherId"
                v-model="form.teacher"
                maxlength="64"
                placeholder="未开通账号的教师请直接填姓名"
                class="teacher-input"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="开课院系" prop="department">
              <el-input v-model="form.department" maxlength="100" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="学分">
              <el-input-number v-model="form.credit" :min="0.5" :max="20" :step="0.5" :precision="1" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="容量">
              <el-input-number v-model="form.capacity" :min="1" :max="10000" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="选课状态">
              <el-select v-model="form.status">
                <el-option label="开放" :value="1" />
                <el-option label="关闭" :value="0" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-divider content-position="left">上课时间</el-divider>

        <div v-for="(schedule, index) in form.schedules" :key="index" class="schedule-row">
          <el-select v-model="schedule.dayOfWeek" class="schedule-day">
            <el-option v-for="day in weekdayOptions" :key="day.value" :label="day.label" :value="day.value" />
          </el-select>
          <span class="schedule-text">第</span>
          <el-input-number v-model="schedule.startSection" :min="1" :max="20" controls-position="right" class="schedule-number" />
          <span class="schedule-text">-</span>
          <el-input-number v-model="schedule.endSection" :min="1" :max="20" controls-position="right" class="schedule-number" />
          <span class="schedule-text">节</span>
          <span class="schedule-text">第</span>
          <el-input-number v-model="schedule.startWeek" :min="1" :max="30" controls-position="right" class="schedule-number" />
          <span class="schedule-text">-</span>
          <el-input-number v-model="schedule.endWeek" :min="1" :max="30" controls-position="right" class="schedule-number" />
          <span class="schedule-text">周</span>
          <el-input v-model="schedule.location" placeholder="上课地点" maxlength="100" class="schedule-location" />
          <el-button link type="danger" @click="removeSchedule(index)">删除</el-button>
        </div>

        <el-button link type="primary" @click="addSchedule">+ 添加时间安排</el-button>

        <el-divider content-position="left">先修课程</el-divider>
        <div class="prereq-hint">选课时按成绩表判定：先修课成绩达到及格线才算已修，成绩在「成绩管理」中录入。</div>
        <el-select
          v-model="form.prerequisiteIds"
          multiple
          filterable
          remote
          reserve-keyword
          clearable
          :remote-method="searchPrerequisite"
          :loading="prereqLoading"
          placeholder="搜索课程编号或名称，留空表示没有先修要求"
          class="prereq-select"
        >
          <el-option
            v-for="item in prereqOptions"
            :key="item.id"
            :label="`${item.courseCode} ${item.name}`"
            :value="item.id"
          />
        </el-select>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="enrollDialogVisible"
      :title="`选课名单 · ${currentCourse?.name || ''}`"
      width="680px"
    >
      <div class="enroll-summary">
        <span>
          已选 {{ enrollments.length }} 人
          <span v-if="currentCourse"> / 容量 {{ currentCourse.capacity }}</span>
        </span>
        <el-button link type="primary" :disabled="enrollments.length === 0" @click="exportEnrollments">
          导出名单 CSV
        </el-button>
      </div>
      <el-table v-loading="enrollLoading" :data="enrollments" border max-height="420">
        <el-table-column prop="username" label="学号" width="150" />
        <el-table-column prop="name" label="姓名" width="120" />
        <el-table-column prop="department" label="院系" min-width="140" />
        <el-table-column prop="createdAt" label="选课时间" width="180" />
        <template #empty>
          <el-empty description="还没有学生选这门课" />
        </template>
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { request } from '@/utils/request'
import { formatSchedules } from '@/utils/format'
import { clearTermCache, formatTerm, loadTerms } from '@/utils/term'
import { useAppStore } from '@/stores/app'

const weekdayOptions = [
  { value: 1, label: '周一' },
  { value: 2, label: '周二' },
  { value: 3, label: '周三' },
  { value: 4, label: '周四' },
  { value: 5, label: '周五' },
  { value: 6, label: '周六' },
  { value: 7, label: '周日' }
]

const store = useAppStore()
// 新建课程时默认落在当前学期
const currentTerm = ref('')
const isAdmin = computed(() => store.user?.role === 'admin')

const keyword = ref('')
const department = ref('')
const terms = ref([])
/** 学期字典（带展示名与起止日期），下拉直接用，避免各处 formatTerm 写法不一致 */
const semesters = ref([])
const term = ref('')
const courses = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const loading = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref(null)
const formRef = ref()

const form = reactive({
  courseCode: '',
  term: '',
  name: '',
  teacher: '',
  teacherId: null,
  department: '',
  credit: 2,
  capacity: 30,
  status: 1,
  schedules: [],
  prerequisiteIds: []
})

// 授课教师账号下拉：绑定账号后课程归属按 teacher_id 判定，比按姓名可靠
const teacherOptions = ref([])
// 先修课程候选：远程搜索，避免一次性把全部课程塞进下拉
const prereqOptions = ref([])
const prereqLoading = ref(false)

const rules = {
  courseCode: [{ required: true, message: '请输入课程编号', trigger: 'blur' }],
  term: [{ required: true, message: '请选择开课学期', trigger: 'change' }],
  name: [{ required: true, message: '请输入课程名称', trigger: 'blur' }],
  teacher: [
    {
      validator: (rule, value, callback) => {
        if (form.teacherId || (value && value.trim())) {
          callback()
          return
        }
        callback(new Error('请选择教师账号或填写授课教师姓名'))
      },
      trigger: 'blur'
    }
  ],
  department: [{ required: true, message: '请输入开课院系', trigger: 'blur' }]
}

const enrollDialogVisible = ref(false)
const enrollLoading = ref(false)
const enrollments = ref([])
const currentCourse = ref(null)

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

    const data = await request(`/admin/courses?${params.toString()}`)
    courses.value = Array.isArray(data?.records) ? data.records : []
    total.value = Number(data?.total ?? 0)

    // 删除最后一页的唯一一条记录后，当前页会变空，需要回退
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

async function loadTeachers() {
  try {
    teacherOptions.value = await request('/admin/teachers')
  } catch (error) {
    // 教师列表拉不到不阻塞课程列表，只是下拉为空、需要手填姓名
    ElMessage.warning(error.message || '教师列表加载失败')
  }
}

function handleTeacherChange(teacherId) {
  const teacher = teacherOptions.value.find((item) => item.id === teacherId)
  // 选中账号后姓名以账号为准；清空则保留原姓名，避免表单突然变空
  if (teacher) form.teacher = teacher.name
}

/**
 * 先修课程远程搜索：只在需要时按关键字查，避免课程量大时下拉过长。
 */
async function searchPrerequisite(keyword) {
  const text = (keyword || '').trim()
  if (!text) return
  prereqLoading.value = true
  try {
    const params = new URLSearchParams({ pageNum: '1', pageSize: '20', keyword: text })
    const data = await request(`/admin/courses?${params.toString()}`)
    const records = Array.isArray(data?.records) ? data.records : []
    const existing = new Map(prereqOptions.value.map((item) => [item.id, item]))
    records
      .filter((course) => course.id !== editingId.value)
      .forEach((course) => {
        existing.set(course.id, { id: course.id, courseCode: course.courseCode, name: course.name })
      })
    prereqOptions.value = [...existing.values()]
  } catch (error) {
    ElMessage.error(error.message || '先修课程搜索失败')
  } finally {
    prereqLoading.value = false
  }
}

/**
 * 导出选课名单为 CSV（带 BOM，Excel 打开不乱码）。
 */
function exportEnrollments() {
  if (!currentCourse.value || enrollments.value.length === 0) return
  const header = ['学号', '姓名', '院系', '选课时间']
  const lines = enrollments.value.map((item) =>
    [item.username, item.name, item.department || '', item.createdAt || '']
      .map((cell) => `"${String(cell).replace(/"/g, '""')}"`)
      .join(',')
  )
  const csv = `\uFEFF${[header.join(','), ...lines].join('\r\n')}`
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${currentCourse.value.courseCode}_${currentCourse.value.name}_选课名单.csv`
  link.click()
  URL.revokeObjectURL(url)
}

function newSchedule() {
  return { dayOfWeek: 1, startSection: 1, endSection: 2, startWeek: 1, endWeek: 16, location: '' }
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    courseCode: '',
    term: currentTerm.value,
    name: '',
    teacher: '',
    teacherId: null,
    department: '',
    credit: 2,
    capacity: 30,
    status: 1,
    schedules: [newSchedule()],
    prerequisiteIds: []
  })
  prereqOptions.value = []
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    courseCode: row.courseCode || '',
    term: row.term || currentTerm.value,
    name: row.name || '',
    teacher: row.teacher || '',
    teacherId: row.teacherId ?? null,
    department: row.department || '',
    credit: Number(row.credit ?? 2),
    capacity: row.capacity ?? 30,
    status: row.status ?? 1,
    schedules: (row.schedules || []).map((schedule) => ({ ...schedule })),
    prerequisiteIds: (row.prerequisites || []).map((item) => item.id)
  })
  if (form.schedules.length === 0) {
    form.schedules.push(newSchedule())
  }
  // 已选先修课要先放进候选项，否则下拉里显示不出名字
  prereqOptions.value = (row.prerequisites || []).map((item) => ({ ...item }))
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function addSchedule() {
  if (form.schedules.length >= 10) {
    ElMessage.warning('最多只能配置 10 条上课时间')
    return
  }
  form.schedules.push(newSchedule())
}

function removeSchedule(index) {
  if (form.schedules.length <= 1) {
    ElMessage.warning('至少需要保留一条上课时间')
    return
  }
  form.schedules.splice(index, 1)
}

/** 后端也会校验，这里先在前端拦一次，减少一次往返 */
function validateSchedules() {
  for (let i = 0; i < form.schedules.length; i += 1) {
    const schedule = form.schedules[i]
    const prefix = `第 ${i + 1} 条时间安排：`
    if (!schedule.location || !schedule.location.trim()) return `${prefix}请填写上课地点`
    if (schedule.endSection < schedule.startSection) return `${prefix}结束节次不能小于开始节次`
    if (schedule.endWeek < schedule.startWeek) return `${prefix}结束周次不能小于开始周次`
  }
  return ''
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  const scheduleError = validateSchedules()
  if (scheduleError) {
    ElMessage.warning(scheduleError)
    return
  }

  const payload = {
    courseCode: form.courseCode.trim(),
    term: form.term,
    name: form.name.trim(),
    teacher: form.teacher.trim(),
    teacherId: form.teacherId || null,
    department: form.department.trim(),
    credit: Number(form.credit),
    capacity: Number(form.capacity),
    status: Number(form.status),
    prerequisiteIds: form.prerequisiteIds || [],
    schedules: form.schedules.map((schedule) => ({
      dayOfWeek: schedule.dayOfWeek,
      startSection: schedule.startSection,
      endSection: schedule.endSection,
      startWeek: schedule.startWeek,
      endWeek: schedule.endWeek,
      location: schedule.location.trim()
    }))
  }

  saving.value = true
  try {
    if (editingId.value) {
      await request(`/admin/courses/${editingId.value}`, {
        method: 'PUT',
        body: JSON.stringify(payload)
      })
      ElMessage.success('课程已更新')
    } else {
      await request('/admin/courses', {
        method: 'POST',
        body: JSON.stringify(payload)
      })
      ElMessage.success('课程已创建')
    }
    // 可能新建了库里原本没有的学期，清缓存让学期下拉重新拉一次
    clearTermCache()
    dialogVisible.value = false
    await loadCourses()
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  try {
    await request(`/admin/courses/${row.id}/status?status=${next}`, { method: 'PATCH' })
    ElMessage.success(next === 1 ? '已开放选课' : '已关闭选课')
    await loadCourses()
  } catch (error) {
    ElMessage.error(error.message || '操作失败')
  }
}

async function removeCourse(row) {
  try {
    await ElMessageBox.confirm(
      `确认删除课程「${row.name}」吗？删除后该课程对学生不可见，已选该课的学生会被自动退课（记录保留可查）。`,
      '删除课程',
      { type: 'warning' }
    )
  } catch (_) {
    return
  }
  try {
    await request(`/admin/courses/${row.id}`, { method: 'DELETE' })
    ElMessage.success('课程已删除')
    await loadCourses()
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}

async function openEnrollments(row) {
  currentCourse.value = row
  enrollments.value = []
  enrollDialogVisible.value = true
  enrollLoading.value = true
  try {
    enrollments.value = await request(`/admin/courses/${row.id}/enrollments`)
  } catch (error) {
    ElMessage.error(error.message || '名单加载失败')
  } finally {
    enrollLoading.value = false
  }
}

onMounted(async () => {
  const { semesters: semesterList, terms: termList, currentTerm: current } = await loadTerms()
  semesters.value = semesterList.length
    ? semesterList
    : termList.map((item) => ({ term: item, label: formatTerm(item) }))
  terms.value = termList
  currentTerm.value = current
  loadCourses()
  // 教师没有新增/编辑权限，也不展示教师下拉，省一次请求
  if (isAdmin.value) loadTeachers()
})
</script>

<style scoped>
.admin-page {
  max-width: 1240px;
  margin: 24px auto;
  padding: 0 16px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.toolbar-select {
  width: 180px;
}

.term-select {
  width: 100%;
}

/* 表单里的补充说明：比 tooltip 更容易被看到，又不占用表单项的布局 */
.form-hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.4;
  color: #909399;
}

.toolbar-input {
  width: 240px;
  max-width: 100%;
}

.toolbar-spacer {
  flex: 1;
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

.schedule-line {
  font-size: 12px;
  line-height: 1.6;
  color: #606266;
}

.schedule-row {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}

.schedule-day {
  width: 100px;
}

.schedule-number {
  width: 90px;
}

.schedule-text {
  font-size: 13px;
  color: #606266;
}

.schedule-location {
  width: 160px;
}

.enroll-summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  font-size: 13px;
  color: #606266;
}

.prereq-tag {
  margin: 2px 4px 2px 0;
}

.teacher-select,
.teacher-input,
.prereq-select {
  width: 100%;
}

.prereq-hint {
  margin: -4px 0 8px;
  font-size: 12px;
  line-height: 1.6;
  color: #909399;
}

.teacher-input {
  margin-top: 8px;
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
