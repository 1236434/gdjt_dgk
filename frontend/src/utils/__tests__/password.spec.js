import { describe, expect, it } from 'vitest'
import { PASSWORD_MESSAGE, PASSWORD_PATTERN, passwordRules } from '@/utils/password'

/**
 * 密码规则必须与后端 PasswordPolicy 一致：
 * 这里放宽了会把「前端通过、后端打回」变成常态，收紧了自己挡住合规密码。
 */
describe('PASSWORD_PATTERN', () => {
  it('接受字母 + 数字的 8~32 位密码', () => {
    expect(PASSWORD_PATTERN.test('abc12345')).toBe(true)
    expect(PASSWORD_PATTERN.test('Test1234')).toBe(true)
    expect(PASSWORD_PATTERN.test('a1'.repeat(16))).toBe(true)
  })

  it('拒绝纯数字、纯字母与过短密码', () => {
    expect(PASSWORD_PATTERN.test('12345678')).toBe(false)
    expect(PASSWORD_PATTERN.test('abcdefgh')).toBe(false)
    expect(PASSWORD_PATTERN.test('abc1234')).toBe(false)
  })

  it('拒绝超长密码与含空格的密码', () => {
    expect(PASSWORD_PATTERN.test('a1'.repeat(17))).toBe(false)
    expect(PASSWORD_PATTERN.test('abc 12345')).toBe(false)
  })
})

describe('passwordRules', () => {
  it('必填与格式两条规则都在，且都挂在 blur 上', () => {
    expect(passwordRules).toHaveLength(2)
    expect(passwordRules[0].required).toBe(true)
    expect(passwordRules[1].pattern).toBe(PASSWORD_PATTERN)
    expect(passwordRules.every((rule) => rule.trigger === 'blur')).toBe(true)
    expect(passwordRules[1].message).toBe(PASSWORD_MESSAGE)
  })
})
