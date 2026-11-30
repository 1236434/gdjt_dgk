<template>
  <router-view v-if="isLogin" />

  <el-container v-else class="app-shell">
    <el-header class="app-header">
      <div class="brand">线上选课系统</div>
      <el-menu class="nav" mode="horizontal" :default-active="activeMenu" router>
        <el-menu-item v-for="item in menus" :key="item.path" :index="item.path">
          {{ item.label }}
        </el-menu-item>
      </el-menu>
      <div class="user-area">
        <el-tag v-if="role" size="small" :type="roleTagType">{{ roleLabel }}</el-tag>
        <span class="user-name">{{ store.user?.name || store.user?.username || '未登录' }}</span>
        <el-button v-if="store.isLoggedIn" link type="primary" @click="router.push('/profile')">
          个人中心
        </el-button>
        <el-button v-if="store.isLoggedIn" link type="primary" @click="handleLogout">退出登录</el-button>
        <el-button v-else link type="primary" @click="router.push('/login')">去登录</el-button>
      </div>
    </el-header>
    <el-main class="app-main">
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAppStore } from '@/stores/app'

const ROLE_LABELS = { student: '学生', teacher: '教师', admin: '管理员' }
const ROLE_TAG_TYPES = { student: 'info', teacher: 'warning', admin: 'danger' }

const route = useRoute()
const router = useRouter()
const store = useAppStore()

const isLogin = computed(() => route.path === '/login')
const role = computed(() => store.user?.role || '')
const roleLabel = computed(() => ROLE_LABELS[role.value] || '访客')
const roleTagType = computed(() => ROLE_TAG_TYPES[role.value] || 'info')

// 菜单按角色渲染：学生选课 / 课表 / 成绩；教师看板、课程与成绩；管理员多用户管理与操作审计
const menus = computed(() => {
  if (role.value === 'student') {
    return [
      { path: '/', label: '课程选课' },
      { path: '/timetable', label: '我的课表' },
      { path: '/grades', label: '我的成绩' }
    ]
  }
  if (role.value === 'admin') {
    return [
      { path: '/dashboard', label: '数据看板' },
      { path: '/admin/courses', label: '教务管理' },
      { path: '/admin/grades', label: '成绩管理' },
      { path: '/admin/semesters', label: '学期管理' },
      { path: '/admin/users', label: '用户管理' },
      { path: '/admin/audit-logs', label: '操作审计' }
    ]
  }
  if (role.value === 'teacher') {
    return [
      { path: '/dashboard', label: '数据看板' },
      { path: '/admin/courses', label: '教务管理' },
      { path: '/admin/grades', label: '成绩录入' }
    ]
  }
  return []
})

// 404 等页面没有对应菜单项，保持不高亮
const activeMenu = computed(() =>
  menus.value.some((item) => item.path === route.path) ? route.path : ''
)

function handleLogout() {
  store.logout()
  router.push('/login')
}
</script>

<style scoped>
.app-shell {
  height: 100%;
}

.app-header {
  display: flex;
  align-items: center;
  gap: 24px;
  border-bottom: 1px solid #ebeef5;
  background: #fff;
}

.brand {
  font-size: 18px;
  font-weight: 700;
  white-space: nowrap;
}

.nav {
  flex: 1;
  border-bottom: none;
}

.user-area {
  display: flex;
  align-items: center;
  gap: 12px;
  white-space: nowrap;
}

.user-name {
  font-size: 14px;
  color: #606266;
}

.app-main {
  padding: 0;
}
</style>
