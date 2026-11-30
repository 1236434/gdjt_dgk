<template>
  <div class="grade-page">
    <el-card class="search-card">
      <div class="search-bar">
        <el-input
          v-model="studentKeyword"
          placeholder="学号 / 学生姓名"
          clearable
          class="search-input"
          @keyup.enter="search"
        />
        <el-input
          v-model="courseKeyword"
          placeholder="课程名称 / 课程编号"
          clearable
          class="search-input"
          @keyup.enter="search"
        />
        <el-select v-model="term" placeholder="全部学期" clearable class="search-input" @change="search">
          <el-option v-for="item in terms" :key="item" :label="labelOf(item)" :value="item" />
        </el-select>
        <el-button type="primary" :loading="loading" @click="search">查询成绩</el-button>
        <el-button type="success" @click="openCreate">录入成绩</el-button>
        <el-button :loading="exporting" @click="exportGrades">导出 CSV</el-button>
        <el-button @click="openImport">批量导入</el-button>
        <el-button link type="primary" @click="downloadTemplate('csv')">下载模板</el-button>
      </div>
      <div class="rule-hint">
        先修课按成绩判定：先修课最高分达到 <strong>{{ policy.passingScore }}</strong> 分即视为「已修」，
        删除成绩后该课程会重新变为未修。
        <template v-if="isTeacher">教师只能查看和录入自己授课课程的成绩。</template>
        <template v-else>管理员可管理全部课程成绩。</template>
      </div>
    </el-card>

    <el-card>
      <template #header>
        <div class="card-header">
          <span>{{ isTeacher ? '我的课程成绩' : '成绩记录' }}</span>
          <span class="hint">共 {{ total }} 条</span>
        </div>
      </template>

      <el-table v-loading="loading" :data="grades" border style="width: 100%">
        <el-table-column label="学生" min-width="150">
          <template #default="{ row }">
            <div>{{ row.studentName }}</div>
            <div class="sub-text">{{ row.studentUsername }}</div>
          </template>
        </el-table-column>
        <el-table-column label="课程" min-width="170">
          <template #default="{ row }">
            <div>{{ row.courseName }}</div>
            <div class="sub-text">{{ row.courseCode }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="credit" label="学分" width="80" />
        <el-table-column label="学期" width="140">
          <template #default="{ row }">{{ row.term || '—' }}</template>
        </el-table-column>
        <el-table-column label="成绩" width="100">
          <template #default="{ row }">
            <span :class="row.passed ? 'score-pass' : 'score-fail'">{{ formatScore(row.score) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结果" width="90">
          <template #default="{ row }">
            <el-tag :type="row.passed ? 'success' : 'danger'" size="small">
              {{ row.passed ? '及格' : '不及格' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="录入时间" width="170" />
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link @click="openEdit(row)">编辑</el-button>
            <el-button type="danger" link @click="removeGrade(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="还没有成绩记录，点击右上角「录入成绩」添加" />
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
      :title="editingId ? '编辑成绩' : '录入成绩'"
      width="520px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="学生" prop="studentId">
          <el-select
            v-model="form.studentId"
            filterable
            remote
            clearable
            placeholder="输入学号或姓名搜索"
            :remote-method="searchStudents"
            :loading="studentLoading"
            class="full-width"
          >
            <el-option
              v-for="item in studentOptions"
              :key="item.id"
              :label="`${item.name}（${item.username}）`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="课程" prop="courseId">
          <el-select
            v-model="form.courseId"
            filterable
            remote
            clearable
            placeholder="输入课程名称或编号搜索"
            :remote-method="searchCourses"
            :loading="courseLoading"
            class="full-width"
          >
            <el-option
              v-for="item in courseOptions"
              :key="item.id"
              :label="`${item.courseCode} ${item.name}`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="学期" prop="term">
          <el-select v-model="form.term" filterable allow-create default-first-option clearable
                     placeholder="留空则跟随课程学期" class="term-select">
            <el-option v-for="item in terms" :key="item" :label="labelOf(item)" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item label="成绩" prop="score">
          <el-input-number
            v-model="form.score"
            :min="0"
            :max="100"
            :step="1"
            :precision="1"
            controls-position="right"
            class="full-width"
          />
          <div class="score-tip">
            百分制，{{ policy.passingScore }} 分及以上视为及格；同一学生同一课程同一学期只能录入一条，
            重修请换学期。
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="importVisible"
      title="批量导入成绩"
      width="640px"
      destroy-on-close
      @closed="resetImport"
    >
      <div class="import-tip">
        首行表头固定为 <code>学号,课程编号,学期,成绩</code>；已存在的「学生 + 课程 + 学期」会更新成绩，
        不存在的新增。单次最多 1000 行、2MB。支持 CSV（UTF-8 / GBK）与 Excel（.xlsx / .xls），
        模板：
        <el-link type="primary" :underline="false" @click="downloadTemplate('csv')">CSV</el-link>
        <span class="tip-divider">/</span>
        <el-link type="primary" :underline="false" @click="downloadTemplate('xlsx')">Excel</el-link>
      </div>
      <el-upload
        drag
        :auto-upload="false"
        :limit="1"
        accept=".csv,.xlsx,.xls"
        :file-list="fileList"
        :on-change="handleFileChange"
        :on-remove="handleFileRemove"
        :on-exceed="handleExceed"
      >
        <div class="upload-inner">把成绩表拖到这里，或<em>点击选择文件</em></div>
      </el-upload>

      <div v-if="importResult" class="import-result">
        <el-alert
          :type="importResult.failed > 0 ? 'warning' : 'success'"
          :closable="false"
          :title="`共 ${importResult.total} 行：新增 ${importResult.created}、更新 ${importResult.updated}、失败 ${importResult.failed}`"
        />
        <el-table
          v-if="importResult.errors && importResult.errors.length"
          :data="importResult.errors"
          size="small"
          max-height="220"
          class="error-table"
        >
          <el-table-column prop="line" label="行号" width="70" />
          <el-table-column prop="message" label="失败原因" />
        </el-table>
      </div>

      <template #footer>
        <el-button @click="importVisible = false">关闭</el-button>
        <el-button type="primary" :loading="importing" :disabled="!importFile" @click="submitImport">
          {{ importResult ? '重新导入' : '开始导入' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { download, request } from '@/utils/request'
import { formatTerm, loadTerms } from '@/utils/term'
import { useAppStore } from '@/stores/app'

const studentKeyword = ref('')
const courseKeyword = ref('')
const grades = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const loading = ref(false)

// 及格线由后端下发，前端只用于提示，判定仍以接口返回的 passed 为准
const policy = ref({ passingScore: 60 })

const store = useAppStore()
const isTeacher = computed(() => store.user?.role === 'teacher')

const exporting = ref(false)
const importVisible = ref(false)
const importing = ref(false)
const importFile = ref(null)
const fileList = ref([])
const importResult = ref(null)

const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref(null)
const formRef = ref()

const form = reactive({
  studentId: null,
  courseId: null,
  term: '',
  score: null
})

const studentOptions = ref([])
const studentLoading = ref(false)
const courseOptions = ref([])
const courseLoading = ref(false)

const rules = {
  studentId: [{ required: true, message: '请选择学生', trigger: 'change' }],
  courseId: [{ required: true, message: '请选择课程', trigger: 'change' }],
  term: [{ max: 32, message: '学期不能超过 32 个字符', trigger: 'blur' }],
  score: [{ required: true, message: '请填写成绩', trigger: 'change' }]
}

function formatScore(score) {
  const value = Number(score)
  return Number.isFinite(value) ? value.toFixed(1) : '—'
}

const terms = ref([])
/** 学期展示名：优先用学期字典里教务起的名字，字典里没有才按编码生成 */
const labelOf = ref(formatTerm)
const term = ref('')

function buildQuery() {
  const params = new URLSearchParams()
  if (studentKeyword.value.trim()) params.set('studentKeyword', studentKeyword.value.trim())
  if (courseKeyword.value.trim()) params.set('courseKeyword', courseKeyword.value.trim())
  if (term.value) params.set('term', term.value)
  const query = params.toString()
  return query ? `?${query}` : ''
}

async function exportGrades() {
  exporting.value = true
  try {
    await download(`/admin/grades/export${buildQuery()}`, 'grades.csv')
    ElMessage.success('导出成功')
  } catch (error) {
    ElMessage.error(error.message || '导出失败')
  } finally {
    exporting.value = false
  }
}

async function downloadTemplate(format = 'csv') {
  const isExcel = format === 'xlsx'
  const path = isExcel ? '/admin/grades/template?format=xlsx' : '/admin/grades/template'
  const name = isExcel ? 'grade-import-template.xlsx' : 'grade-import-template.csv'
  try {
    await download(path, name)
  } catch (error) {
    ElMessage.error(error.message || '模板下载失败')
  }
}

function openImport() {
  importVisible.value = true
  importResult.value = null
  importFile.value = null
  fileList.value = []
}

function resetImport() {
  importFile.value = null
  fileList.value = []
  importResult.value = null
}

const IMPORT_EXTENSIONS = ['.csv', '.xlsx', '.xls']

function handleFileChange(file) {
  const name = (file.name || '').toLowerCase()
  if (!IMPORT_EXTENSIONS.some((ext) => name.endsWith(ext))) {
    ElMessage.warning('只支持 .csv / .xlsx / .xls 文件，请另存为这三种格式之一')
    fileList.value = []
    importFile.value = null
    return
  }
  if (file.size > 2 * 1024 * 1024) {
    ElMessage.warning('文件不能超过 2MB')
    fileList.value = []
    importFile.value = null
    return
  }
  importFile.value = file.raw
  fileList.value = [file]
  importResult.value = null
}

function handleFileRemove() {
  importFile.value = null
  fileList.value = []
}

function handleExceed() {
  ElMessage.warning('一次只能导入一个文件，请先移除已选文件')
}

async function submitImport() {
  if (!importFile.value) return
  const formData = new FormData()
  formData.append('file', importFile.value)
  importing.value = true
  try {
    importResult.value = await request('/admin/grades/import', {
      method: 'POST',
      body: formData
    })
    ElMessage.success('导入完成，请核对下方结果')
    await loadGrades()
  } catch (error) {
    ElMessage.error(error.message || '导入失败')
  } finally {
    importing.value = false
  }
}

async function loadPolicy() {
  try {
    policy.value = await request('/enrollments/policy')
  } catch (_) {
    // 拿不到及格线不影响主流程，后端仍会按配置判定
  }
}

async function loadGrades() {
  loading.value = true
  try {
    const params = new URLSearchParams({
      pageNum: String(pageNum.value),
      pageSize: String(pageSize.value)
    })
    if (studentKeyword.value.trim()) params.set('studentKeyword', studentKeyword.value.trim())
    if (courseKeyword.value.trim()) params.set('courseKeyword', courseKeyword.value.trim())

    const data = await request(`/admin/grades?${params.toString()}`)
    grades.value = Array.isArray(data?.records) ? data.records : []
    total.value = Number(data?.total ?? 0)

    // 删除最后一页的最后一条后当前页会越界，回退一页
    const maxPage = Math.max(1, Math.ceil(total.value / pageSize.value))
    if (pageNum.value > maxPage) {
      pageNum.value = maxPage
      await loadGrades()
    }
  } catch (error) {
    ElMessage.error(error.message || '成绩加载失败')
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  loadGrades()
}

function handlePageChange(page) {
  if (page === pageNum.value) return
  pageNum.value = page
  loadGrades()
}

function handleSizeChange(size) {
  pageSize.value = size
  pageNum.value = 1
  loadGrades()
}

async function searchStudents(keyword) {
  studentLoading.value = true
  try {
    const params = new URLSearchParams()
    if ((keyword || '').trim()) params.set('keyword', keyword.trim())
    const list = await request(`/admin/grades/students?${params.toString()}`)
    const merged = new Map(studentOptions.value.map((item) => [item.id, item]))
    list.forEach((item) => merged.set(item.id, item))
    studentOptions.value = [...merged.values()]
  } catch (error) {
    ElMessage.error(error.message || '学生搜索失败')
  } finally {
    studentLoading.value = false
  }
}

async function searchCourses(keyword) {
  courseLoading.value = true
  try {
    const params = new URLSearchParams({ pageNum: '1', pageSize: '20' })
    if ((keyword || '').trim()) params.set('keyword', keyword.trim())
    const data = await request(`/admin/courses?${params.toString()}`)
    const records = Array.isArray(data?.records) ? data.records : []
    const merged = new Map(courseOptions.value.map((item) => [item.id, item]))
    records.forEach((course) =>
      merged.set(course.id, { id: course.id, courseCode: course.courseCode, name: course.name })
    )
    courseOptions.value = [...merged.values()]
  } catch (error) {
    ElMessage.error(error.message || '课程搜索失败')
  } finally {
    courseLoading.value = false
  }
}

function openCreate() {
  editingId.value = null
  // 学期留空时后端会跟随课程学期，这里不再强制选择
  Object.assign(form, { studentId: null, courseId: null, term: '', score: null })
  studentOptions.value = []
  courseOptions.value = []
  dialogVisible.value = true
  formRef.value?.clearValidate()
  // 先给一批默认候选，用户不搜索也能直接选
  searchStudents('')
  searchCourses('')
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    studentId: row.studentId,
    courseId: row.courseId,
    term: row.term || '',
    score: Number(row.score)
  })
  // 下拉里必须先有当前值，否则会显示成 ID
  studentOptions.value = [{ id: row.studentId, username: row.studentUsername, name: row.studentName }]
  courseOptions.value = [{ id: row.courseId, courseCode: row.courseCode, name: row.courseName }]
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  const payload = {
    studentId: form.studentId,
    courseId: form.courseId,
    term: form.term.trim(),
    score: Number(form.score)
  }

  saving.value = true
  try {
    if (editingId.value) {
      await request(`/admin/grades/${editingId.value}`, {
        method: 'PUT',
        body: JSON.stringify(payload)
      })
      ElMessage.success('成绩已更新')
    } else {
      await request('/admin/grades', {
        method: 'POST',
        body: JSON.stringify(payload)
      })
      ElMessage.success('成绩已录入')
    }
    dialogVisible.value = false
    await loadGrades()
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function removeGrade(row) {
  try {
    await ElMessageBox.confirm(
      `确认删除「${row.studentName}」的「${row.courseName}」成绩吗？删除后这门课不再算已修，`
        + '该学生选后续课程时会重新被先修课校验拦截。',
      '删除成绩',
      { type: 'warning' }
    )
  } catch (_) {
    return
  }
  try {
    await request(`/admin/grades/${row.id}`, { method: 'DELETE' })
    ElMessage.success('成绩已删除')
    await loadGrades()
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}

onMounted(async () => {
  const { terms: termList, labelOf: toLabel } = await loadTerms()
  labelOf.value = toLabel || formatTerm
  terms.value = termList
  loadGrades()
  loadPolicy()
})
</script>

<style scoped>
.grade-page {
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

.term-select {
  width: 100%;
}

.search-input {
  width: 240px;
  max-width: 100%;
}

.rule-hint {
  margin-top: 12px;
  font-size: 12px;
  color: #909399;
  line-height: 1.6;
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

.sub-text {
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

.score-tip {
  width: 100%;
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: #909399;
}

.tip-divider {
  margin: 0 4px;
  color: var(--el-text-color-placeholder);
}

.import-tip {
  margin-bottom: 12px;
  font-size: 12px;
  line-height: 1.7;
  color: #909399;
}

.import-tip code {
  padding: 1px 4px;
  border-radius: 3px;
  background: #f5f7fa;
  color: #606266;
}

.upload-inner {
  padding: 14px;
  font-size: 13px;
  color: #606266;
}

.upload-inner em {
  color: #409eff;
  font-style: normal;
}

.import-result {
  margin-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.error-table {
  border: 1px solid #ebeef5;
  border-radius: 4px;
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
