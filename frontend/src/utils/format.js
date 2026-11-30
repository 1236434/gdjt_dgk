/** 星期标签，索引 1-7 对应周一至周日 */
export const WEEKDAY_LABELS = ['', '一', '二', '三', '四', '五', '六', '日']

/**
 * 把一条课程时间安排格式化成一行可读文本。
 *
 * @param {object} schedule { dayOfWeek, startSection, endSection, startWeek, endWeek, location }
 */
export function formatSchedule(schedule) {
  if (!schedule) return ''
  const weekday = WEEKDAY_LABELS[schedule.dayOfWeek] || schedule.dayOfWeek
  return `周${weekday} ${schedule.startSection}-${schedule.endSection}节 · 第${schedule.startWeek}-${schedule.endWeek}周 · ${schedule.location}`
}

/**
 * 把一门课的整组时间安排格式化成多行文本数组。
 */
export function formatSchedules(schedules) {
  if (!Array.isArray(schedules) || schedules.length === 0) return []
  return schedules.map(formatSchedule)
}
