/**
 * README 截图生成脚本（不参与构建，也不进 CI）。
 *
 * 前置条件：本机已启动数据库、后端（8080）与前端 dev server（5173），
 * 并且已导入 database/seed.sql 的演示数据。
 *
 * 用法：
 *   npm i -D playwright            # 首次需要，脚本用系统已装的 Chrome
 *   node docs/capture-screenshots.mjs
 *
 * 说明：
 * - 用 channel: 'chrome' 复用本机 Chrome，不额外下载 Chromium。
 * - 截图前会用管理员身份做两次无损操作（关闭再开启一门课的选课），
 *   只为让操作审计页有内容可截，做完状态复原。
 */
import { chromium } from 'playwright'
import fs from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const WEB = process.env.WEB_BASE || 'http://localhost:5173'
const API = process.env.API_BASE || 'http://localhost:8080'
const OUT = path.join(path.dirname(fileURLToPath(import.meta.url)), 'screenshots')
// ONLY=grades,dashboard 只重拍指定的几张，改一张图不用等全套
const ONLY = (process.env.ONLY || '').split(',').map((s) => s.trim()).filter(Boolean)

async function login(username, password) {
  const res = await fetch(`${API}/api/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password })
  })
  const body = await res.json()
  if (body.code !== 200) throw new Error(`登录失败 ${username}: ${body.message}`)
  return body.data
}

async function call(user, method, urlPath, data) {
  const res = await fetch(API + urlPath, {
    method,
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${user.token}`
    },
    body: data ? JSON.stringify(data) : undefined
  })
  return res.json()
}

async function newContext(user) {
  const ctx = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    deviceScaleFactor: 1.5,
    locale: 'zh-CN',
    timezoneId: 'Asia/Shanghai'
  })
  if (user) {
    const { token, userId, username, name, role } = user
    await ctx.addInitScript(
      ([t, u]) => {
        localStorage.setItem('course_token', t)
        localStorage.setItem('course_user', JSON.stringify(u))
      },
      [token, { userId, username, name, role }]
    )
  }
  return ctx
}

async function shot(ctx, urlPath, file, { waitFor, settle = 1200, height } = {}) {
  if (ONLY.length && !ONLY.some((key) => file.startsWith(key))) return
  const page = await ctx.newPage()
  // 页面内容在 el-main 里滚动，fullPage 截不到折叠部分，要截全得改视口高度
  if (height) await page.setViewportSize({ width: 1440, height })
  await page.goto(WEB + urlPath, { waitUntil: 'networkidle' })
  if (waitFor) await page.waitForSelector(waitFor, { timeout: 10000 }).catch(() => {})
  await page.waitForTimeout(settle)
  await page.screenshot({ path: path.join(OUT, file) })
  await page.close()
  console.log('saved', file)
}

await fs.mkdir(OUT, { recursive: true })

const browser = await chromium.launch({ channel: 'chrome' })

try {
  // 登录页：未登录态
  const guest = await newContext()
  await shot(guest, '/login', 'login.png')
  await guest.close()

  const student = await login('student1', '123456')
  const studentCtx = await newContext(student)
  await shot(studentCtx, '/', 'enrollment.png', { waitFor: '.el-table__row', height: 1150 })
  await shot(studentCtx, '/timetable', 'timetable.png')
  await shot(studentCtx, '/grades', 'grades.png', { waitFor: '.el-table__row', height: 520 })
  await studentCtx.close()

  const admin = await login('admin', '123456')

  // 制造几条不同类型的审计记录，操作全部复原：
  // 关闭/开启一门课的选课，再录入并删除一条成绩
  const coursePage = await call(admin, 'GET', '/api/admin/courses?pageNum=1&pageSize=1')
  const courseId = coursePage.data?.records?.[0]?.id
  if (courseId) {
    await call(admin, 'PATCH', `/api/admin/courses/${courseId}/status?status=0`)
    await call(admin, 'PATCH', `/api/admin/courses/${courseId}/status?status=1`)
  }
  const grade = await call(admin, 'POST', '/api/admin/grades',
    { studentId: 2, courseId: 9, score: 88 })
  if (grade.code === 200 && grade.data) {
    await call(admin, 'DELETE', `/api/admin/grades/${grade.data}`)
  }

  const adminCtx = await newContext(admin)
  await shot(adminCtx, '/dashboard', 'dashboard.png', { settle: 2000 })
  await shot(adminCtx, '/admin/grades', 'admin-grades.png', { waitFor: '.el-table__row' })
  await shot(adminCtx, '/admin/semesters', 'semesters.png', { waitFor: '.el-table__row' })
  await shot(adminCtx, '/admin/audit-logs', 'audit.png', { settle: 1500 })
  await adminCtx.close()
} finally {
  await browser.close()
}
