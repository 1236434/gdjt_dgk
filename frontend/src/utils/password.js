/**
 * 密码复杂度规则，与后端 `common/PasswordPolicy` 保持一致。
 *
 * 后端是最终裁决者，这里只做即时提示，避免用户填完提交才被打回。
 * 注意：仅约束「新设置的密码」，历史弱口令仍可登录。
 */
export const PASSWORD_PATTERN = /^(?=.*[A-Za-z])(?=.*\d)\S{8,32}$/

export const PASSWORD_MESSAGE = '密码需 8~32 位，且同时包含字母和数字'

/** 直接可用在 el-form :rules 上的密码校验规则 */
export const passwordRules = [
  { required: true, message: '请输入密码', trigger: 'blur' },
  { pattern: PASSWORD_PATTERN, message: PASSWORD_MESSAGE, trigger: 'blur' }
]
