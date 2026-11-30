import { describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

vi.mock('@/utils/request', () => ({
  request: vi.fn(),
  download: vi.fn()
}))

import { download, request } from '@/utils/request'
import MyGrades from '@/views/MyGrades.vue'

const POLICY = { currentTerm: '2025-2026-1', passingScore: 60, maxCredits: 30 }
const SEMESTERS = [
  { term: '2025-2026-1', label: '2025-2026 学年第 1 学期', current: true }
]

/** 同一门课两条成绩：往期 50 分挂科、本学期 90 分重修通过 */
const GRADES = [
  {
    id: 2,
    courseId: 12,
    courseCode: 'CS101',
    courseName: '数据结构',
    credit: 3,
    term: '2025-2026-1',
    score: 90,
    passed: true,
    attemptNo: 2,
    retake: true,
    createdAt: '2026-11-30 10:00:00'
  },
  {
    id: 1,
    courseId: 8,
    courseCode: 'CS101',
    courseName: '数据结构',
    credit: 3,
    term: '2024-2025-1',
    score: 50,
    passed: false,
    attemptNo: 1,
    retake: false,
    createdAt: '2025-06-30 10:00:00'
  }
]

const SUMMARY = {
  courseCount: 1,
  passedCourses: 1,
  earnedCredits: 3,
  weightedAverage: 90,
  attempts: 2,
  retakeCourses: 1
}

function mockApi(overrides = {}) {
  vi.mocked(request).mockImplementation((url) => {
    if (url.startsWith('/grades/my/summary')) return Promise.resolve(overrides.summary ?? SUMMARY)
    if (url.startsWith('/grades/my')) return Promise.resolve(overrides.grades ?? GRADES)
    if (url === '/enrollments/policy') return Promise.resolve(POLICY)
    if (url === '/semesters') return Promise.resolve(SEMESTERS)
    if (url === '/courses/terms') return Promise.resolve(['2025-2026-1'])
    return Promise.resolve([])
  })
}

describe('MyGrades', () => {
  it('统计数字来自后端汇总，而不是前端自己累加', async () => {
    mockApi()
    const wrapper = mount(MyGrades)
    await flushPromises()

    const header = wrapper.text()
    // 2 条成绩 / 1 门课 / 已修 3 学分：如果前端自己累加明细，学分会被算成 6
    expect(header).toContain('2 条成绩')
    expect(header).toContain('1 门课')
    expect(header).toContain('已修 3 学分')
    expect(header).toContain('重修 1 门')
    expect(header).not.toContain('已修 6 学分')
  })

  it('重修课程显示第几次修读', async () => {
    mockApi()
    const wrapper = mount(MyGrades)
    await flushPromises()

    expect(wrapper.text()).toContain('第 2 次')
  })

  it('没有重修时不出「重修 0 门」这类噪音', async () => {
    mockApi({
      summary: { ...SUMMARY, retakeCourses: 0, attempts: 1, courseCount: 1 },
      grades: [GRADES[0]]
    })
    const wrapper = mount(MyGrades)
    await flushPromises()

    expect(wrapper.text()).not.toContain('重修 0 门')
  })

  it('点击导出时请求当前接口，不带学期参数（导出始终是全部学期）', async () => {
    mockApi()
    const wrapper = mount(MyGrades)
    await flushPromises()

    const exportButton = wrapper.findAll('button').find((btn) => btn.text().includes('导出成绩单'))
    expect(exportButton).toBeTruthy()
    await exportButton.trigger('click')
    await flushPromises()

    expect(vi.mocked(download)).toHaveBeenCalledWith('/grades/my/export', 'my-grades.csv')
  })
})
