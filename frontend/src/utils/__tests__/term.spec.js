import { beforeEach, describe, expect, it, vi } from 'vitest'

// 学期工具自己不碰网络，全部数据都来自 request，这里整体替换掉
vi.mock('@/utils/request', () => ({
  request: vi.fn(),
  download: vi.fn()
}))

import { request } from '@/utils/request'
import { clearTermCache, formatTerm, loadTerms } from '@/utils/term'

describe('formatTerm', () => {
  it('把学期编码转成可读文案', () => {
    expect(formatTerm('2025-2026-1')).toBe('2025-2026 学年第 1 学期')
    expect(formatTerm('2026-2027-2')).toBe('2026-2027 学年第 2 学期')
  })

  it('空值统一显示「未标注学期」', () => {
    expect(formatTerm('')).toBe('未标注学期')
    expect(formatTerm(null)).toBe('未标注学期')
    expect(formatTerm(undefined)).toBe('未标注学期')
  })

  it('不认识的编码原样返回，不猜格式', () => {
    expect(formatTerm('2025-2026-4')).toBe('2025-2026-4')
    expect(formatTerm('随便写的')).toBe('随便写的')
  })
})

describe('loadTerms', () => {
  beforeEach(() => {
    clearTermCache()
    vi.mocked(request).mockReset()
  })

  it('以学期字典为准，展示名取字典里的名字', async () => {
    vi.mocked(request).mockImplementation((url) => {
      if (url === '/semesters') {
        return Promise.resolve([
          { term: '2026-2027-1', label: '2026-2027 学年第 1 学期', current: false },
          { term: '2025-2026-1', label: '2025-2026 学年第 1 学期', current: true }
        ])
      }
      if (url === '/enrollments/policy') {
        return Promise.resolve({ currentTerm: '2025-2026-1' })
      }
      return Promise.resolve(['2025-2026-1'])
    })

    const result = await loadTerms()

    expect(result.terms).toEqual(['2026-2027-1', '2025-2026-1'])
    expect(result.currentTerm).toBe('2025-2026-1')
    expect(result.labelOf('2026-2027-1')).toBe('2026-2027 学年第 1 学期')
  })

  it('字典里没有的学期退回按编码格式化', async () => {
    vi.mocked(request).mockImplementation((url) => {
      if (url === '/semesters') return Promise.resolve([])
      if (url === '/enrollments/policy') return Promise.resolve({ currentTerm: '2025-2026-1' })
      return Promise.resolve(['2025-2026-1', '2024-2025-2'])
    })

    const result = await loadTerms()

    expect(result.terms).toEqual(['2025-2026-1', '2024-2025-2'])
    expect(result.labelOf('2024-2025-2')).toBe('2024-2025 学年第 2 学期')
  })

  it('策略里拿不到当前学期时，退回字典里的 current 标记', async () => {
    vi.mocked(request).mockImplementation((url) => {
      if (url === '/semesters') {
        return Promise.resolve([
          { term: '2026-2027-1', label: 'x', current: true },
          { term: '2025-2026-1', label: 'y', current: false }
        ])
      }
      return Promise.resolve(null)
    })

    const result = await loadTerms()

    expect(result.currentTerm).toBe('2026-2027-1')
  })

  it('同一轮页面内复用缓存，只有显式 force 才重新请求', async () => {
    vi.mocked(request).mockResolvedValue([])

    await loadTerms()
    const callsAfterFirst = vi.mocked(request).mock.calls.length
    await loadTerms()
    expect(vi.mocked(request).mock.calls.length).toBe(callsAfterFirst)

    await loadTerms(true)
    expect(vi.mocked(request).mock.calls.length).toBeGreaterThan(callsAfterFirst)
  })

  it('接口全挂时降级成空列表，页面仍然可用', async () => {
    vi.mocked(request).mockRejectedValue(new Error('boom'))

    const result = await loadTerms()

    expect(result.terms).toEqual([])
    expect(result.currentTerm).toBe('')
    // 没有字典也得能格式化，否则下拉的 label 全是 undefined
    expect(result.labelOf('2025-2026-1')).toBe('2025-2026 学年第 1 学期')
  })
})
