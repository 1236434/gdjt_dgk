import { request } from '@/utils/request'

/**
 * 学期维度的前端公共逻辑。
 *
 * 学期清单以学期字典（`/semesters`）为准：字典里带着展示名、起止日期和「当前学期」标记，
 * 比只看课程表里出现过的学期编码更完整（新学期一门课都没开时也能选到）。
 * 字典接口不可用时退回 `/courses/terms`，保证老后端也能正常渲染下拉。
 *
 * 三个请求都不重，但每个页面都各请求一遍没必要，这里做一层进程内缓存，
 * 管理员新建 / 切换学期后调用 clearTermCache() 重新拉。
 */

let cache = null

export function clearTermCache() {
  cache = null
}

/**
 * 返回 { semesters, terms, currentTerm, labelOf }：
 *   - semesters: [{ term, label, startDate, endDate, current }]
 *   - terms: string[]，只给需要纯编码的下拉用
 *   - currentTerm: 当前学期编码，取选课策略下发的值（后端唯一真源）
 *   - labelOf(term): 取展示名，字典里没有就按编码格式化
 *
 * 任何一个请求失败都降级成空数组，页面仍可用（下拉为空时按后端默认学期查询）。
 */
export function loadTerms(force = false) {
  if (!force && cache) {
    return cache
  }
  cache = Promise.all([
    request('/semesters').catch(() => []),
    request('/enrollments/policy').catch(() => null),
    request('/courses/terms').catch(() => [])
  ]).then(([semesterList, policy, fallbackTerms]) => {
    const semesters = Array.isArray(semesterList) ? semesterList.filter((item) => item && item.term) : []
    const terms = semesters.length
      ? semesters.map((item) => item.term)
      : (Array.isArray(fallbackTerms) ? fallbackTerms.filter(Boolean) : [])
    const currentTerm =
      policy?.currentTerm ||
      semesters.find((item) => item.current)?.term ||
      terms[0] ||
      ''
    const labels = new Map(semesters.map((item) => [item.term, item.label]))
    return {
      semesters,
      terms,
      currentTerm,
      labelOf: (term) => labels.get(term) || formatTerm(term)
    }
  })
  return cache
}

/**
 * 学期展示文案：2025-2026-1 → 2025-2026 学年第 1 学期
 */
export function formatTerm(term) {
  if (!term) {
    return '未标注学期'
  }
  const match = /^(\d{4}-\d{4})-([1-3])$/.exec(term)
  if (!match) {
    return term
  }
  return `${match[1]} 学年第 ${match[2]} 学期`
}
