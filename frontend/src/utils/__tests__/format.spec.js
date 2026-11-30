import { describe, expect, it } from 'vitest'
import { WEEKDAY_LABELS, formatSchedule, formatSchedules } from '@/utils/format'

describe('formatSchedule', () => {
  it('把一条安排格式化成可读文案', () => {
    const text = formatSchedule({
      dayOfWeek: 2,
      startSection: 3,
      endSection: 4,
      startWeek: 1,
      endWeek: 16,
      location: '教205'
    })
    expect(text).toBe('周二 3-4节 · 第1-16周 · 教205')
  })

  it('缺少安排时返回空串而不是 undefined', () => {
    expect(formatSchedule(null)).toBe('')
    expect(formatSchedule(undefined)).toBe('')
  })

  it('星期索引越界时退化为原始数字，不显示 undefined', () => {
    const text = formatSchedule({ dayOfWeek: 9, startSection: 1, endSection: 2 })
    expect(text.startsWith('周9')).toBe(true)
  })
})

describe('formatSchedules', () => {
  it('非数组输入返回空数组', () => {
    expect(formatSchedules(null)).toEqual([])
    expect(formatSchedules(undefined)).toEqual([])
    expect(formatSchedules([])).toEqual([])
  })

  it('按顺序格式化整组安排', () => {
    const lines = formatSchedules([
      { dayOfWeek: 1, startSection: 1, endSection: 2, startWeek: 1, endWeek: 8, location: 'A101' },
      { dayOfWeek: 3, startSection: 5, endSection: 6, startWeek: 9, endWeek: 16, location: 'B202' }
    ])
    expect(lines).toHaveLength(2)
    expect(lines[0]).toContain('周一')
    expect(lines[1]).toContain('周三')
  })

  it('星期表固定为 7 天且首项占位', () => {
    expect(WEEKDAY_LABELS).toHaveLength(8)
    expect(WEEKDAY_LABELS[0]).toBe('')
    expect(WEEKDAY_LABELS[7]).toBe('日')
  })
})
