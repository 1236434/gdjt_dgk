import { createRouter, createWebHistory } from 'vue-router'

/**
 * 路由全部懒加载：首屏只加载登录 / 当前页面用到的代码，
 * 避免把选课、教务、成绩、用户管理一次性打进主包。
 */
const HomeView = () => import('@/views/HomeView.vue')
const MyTimetable = () => import('@/views/MyTimetable.vue')
const MyGrades = () => import('@/views/MyGrades.vue')
const LoginView = () => import('@/views/LoginView.vue')
const RegisterView = () => import('@/views/RegisterView.vue')
const Dashboard = () => import('@/views/Dashboard.vue')
const AdminCourses = () => import('@/views/AdminCourses.vue')
const AdminGrades = () => import('@/views/AdminGrades.vue')
const AdminUsers = () => import('@/views/AdminUsers.vue')
const AdminSemesters = () => import('@/views/AdminSemesters.vue')
const AuditLogs = () => import('@/views/AuditLogs.vue')
const ProfileView = () => import('@/views/ProfileView.vue')
const NotFound = () => import('@/views/NotFound.vue')

/** 各角色登录后的默认落地页：学生去选课，教师/管理员先看数据看板 */
const DEFAULT_PATH_BY_ROLE = {
  student: '/',
  teacher: '/dashboard',
  admin: '/dashboard'
}

function readUser() {
  try {
    return JSON.parse(localStorage.getItem('course_user') || 'null')
  } catch (_) {
    return null
  }
}

function defaultPathOf(user) {
  return DEFAULT_PATH_BY_ROLE[user?.role] || '/'
}

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: LoginView,
      meta: { title: '登录', public: true }
    },
    {
      path: '/register',
      name: 'register',
      component: RegisterView,
      meta: { title: '学生注册', public: true }
    },
    {
      path: '/',
      name: 'home',
      component: HomeView,
      meta: { title: '课程选课', roles: ['student'] }
    },
    {
      path: '/timetable',
      name: 'timetable',
      component: MyTimetable,
      meta: { title: '我的课表', roles: ['student'] }
    },
    {
      path: '/grades',
      name: 'my-grades',
      component: MyGrades,
      meta: { title: '我的成绩', roles: ['student'] }
    },
    {
      path: '/dashboard',
      name: 'dashboard',
      component: Dashboard,
      meta: { title: '数据看板', roles: ['admin', 'teacher'] }
    },
    {
      path: '/admin/courses',
      name: 'admin-courses',
      component: AdminCourses,
      meta: { title: '教务管理', roles: ['admin', 'teacher'] }
    },
    {
      path: '/admin/grades',
      name: 'admin-grades',
      component: AdminGrades,
      meta: { title: '成绩管理', roles: ['admin', 'teacher'] }
    },
    {
      path: '/admin/semesters',
      name: 'admin-semesters',
      component: AdminSemesters,
      meta: { title: '学期管理', roles: ['admin'] }
    },
    {
      path: '/admin/users',
      name: 'admin-users',
      component: AdminUsers,
      meta: { title: '用户管理', roles: ['admin'] }
    },
    {
      path: '/admin/audit-logs',
      name: 'admin-audit-logs',
      component: AuditLogs,
      meta: { title: '操作审计', roles: ['admin'] }
    },
    {
      path: '/profile',
      name: 'profile',
      component: ProfileView,
      meta: { title: '个人中心', roles: ['student', 'teacher', 'admin'] }
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: NotFound,
      meta: { title: '页面不存在', public: true }
    }
  ]
})

router.beforeEach((to) => {
  const token = localStorage.getItem('course_token')
  const user = readUser()

  if (!to.meta.public && !token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  if (to.path === '/login' && token) {
    return { path: defaultPathOf(user) }
  }

  // 角色不匹配时回到该角色自己的首页，而不是显示一个只会处处报 403 的页面
  if (to.meta.roles && user && !to.meta.roles.includes(user.role)) {
    return { path: defaultPathOf(user) }
  }

  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 线上选课系统` : '线上选课系统'
})

export default router
