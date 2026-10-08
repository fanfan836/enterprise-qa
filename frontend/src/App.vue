<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from './stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const isLoginPage = computed(() => route.path === '/login')

const homePath = computed(() => (auth.isAdmin.value ? '/' : '/qa'))

/** 一屏铺满、内部滚动的业务页（不含控制台首页） */
const isWorkspacePage = computed(() => {
  if (isLoginPage.value) return false
  return [
    '/qa',
    '/feedback',
    '/admin/feedback',
    '/documents',
    '/knowledge-bases',
    '/admin/eval',
  ].includes(route.path)
})

const showBrandSubtitle = computed(() => isLoginPage.value || route.path === '/')

const roleLabel = computed(() => {
  const role = auth.user.value?.role
  if (role === 'ADMIN') return '管理员'
  if (role === 'EMPLOYEE') return '员工'
  return ''
})

const pageSubtitle = computed(() => {
  if (route.path === '/login') return '安全登录 · 企业知识库'
  if (route.path === '/') return '管理控制台 · 服务状态与快捷入口'
  if (route.path === '/knowledge-bases') return '知识库管理 · 启停与授权'
  if (route.path === '/documents') return '文档入库 · 解析 · 索引 · 发布'
  if (route.path === '/qa') {
    return auth.isAdmin.value ? '多轮流式问答 · 证据可追溯' : '制度问答 · 依据可查'
  }
  if (route.path === '/feedback') return '我的反馈 · 处理进度'
  if (route.path === '/admin/feedback') return '反馈处理 · 管理员回复'
  if (route.path === '/admin/eval') return '封存测试集 · 效果评估'
  return '企业制度智能问答 · 本地知识库'
})

type NavItem = { to: string; label: string; icon: string }

const navGroups = computed<NavItem[][]>(() => {
  if (auth.isAdmin.value) {
    return [
      [{ to: '/', label: '控制台', icon: '⌂' }],
      [
        { to: '/knowledge-bases', label: '知识库', icon: '◫' },
        { to: '/documents', label: '文档', icon: '▤' },
      ],
      [
        { to: '/qa', label: '问答', icon: '✦' },
        { to: '/feedback', label: '反馈', icon: '◎' },
      ],
      [
        { to: '/admin/feedback', label: '处理', icon: '✎' },
        { to: '/admin/eval', label: '评估', icon: '◈' },
      ],
    ]
  }
  return [
    [
      { to: '/qa', label: '问答', icon: '✦' },
      { to: '/feedback', label: '我的反馈', icon: '◎' },
    ],
  ]
})

onMounted(() => {
  if (!auth.loaded.value) {
    void auth.refresh()
  }
})

async function handleLogout() {
  await auth.logout()
  ElMessage.success('已退出登录')
  await router.push('/login')
}
</script>

<template>
  <div
    class="app-shell"
    :class="{
      'app-shell--login': isLoginPage,
      'app-shell--employee': auth.isAuthenticated.value && !auth.isAdmin.value && !isLoginPage,
      'app-shell--workspace': isWorkspacePage && !isLoginPage,
    }"
  >
    <header v-if="!isLoginPage" class="topbar glass-panel">
      <router-link :to="homePath" class="brand brand-link">
        <div class="brand-mark">EQ</div>
        <div>
          <h1 class="brand-title">企业制度智能问答</h1>
          <p v-if="showBrandSubtitle" class="brand-sub">{{ pageSubtitle }}</p>
        </div>
      </router-link>

      <div class="topbar-actions">
        <nav v-if="auth.isAuthenticated.value" class="nav-pills">
          <template v-for="(group, groupIndex) in navGroups" :key="groupIndex">
            <span v-if="groupIndex > 0" class="nav-divider" aria-hidden="true" />
            <router-link
              v-for="item in group"
              :key="item.to"
              :to="item.to"
              class="nav-pill"
              active-class="nav-pill--active"
            >
              <span class="nav-icon">{{ item.icon }}</span>
              {{ item.label }}
            </router-link>
          </template>
        </nav>

        <div v-if="auth.user.value" class="user-chip">
          <span class="user-name">{{ auth.user.value.displayName }}</span>
          <el-tag size="small" effect="plain" round>{{ roleLabel }}</el-tag>
          <el-button size="small" round plain @click="handleLogout">退出</el-button>
        </div>
        <router-link v-else-if="route.path !== '/login'" to="/login" class="nav-pill nav-pill--cta">
          登录
        </router-link>
      </div>
    </header>

    <main
      class="main-content"
      :class="{ 'main-content--workspace': isWorkspacePage && !isLoginPage }"
    >
      <router-view v-slot="{ Component }">
        <transition name="page-fade" mode="out-in">
          <component :is="Component" />
        </transition>
      </router-view>
    </main>
  </div>
</template>

<style scoped>
.app-shell {
  width: 100%;
  min-height: 100vh;
  box-sizing: border-box;
}

.app-shell:not(.app-shell--login) {
  max-width: none;
  margin: 0;
  padding: 16px clamp(14px, 2.2vw, 32px) 32px;
  display: flex;
  flex-direction: column;
  gap: var(--eq-chrome-gap, 32px);
}

.app-shell--workspace {
  min-height: 100vh;
  height: 100vh;
  max-height: 100vh;
  padding-top: 14px;
  padding-bottom: 16px;
  overflow: hidden;
}

.app-shell--workspace .topbar {
  flex-shrink: 0;
}

.app-shell--login {
  max-width: none;
  padding: 0;
}

.app-shell--employee .brand-title {
  font-size: 17px;
}

.topbar {
  position: sticky;
  top: 16px;
  z-index: 100;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 14px 20px;
  margin-bottom: 0;
  flex-shrink: 0;
  border-radius: var(--eq-radius-lg);
}

.brand {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}

.brand-link {
  text-decoration: none;
  color: inherit;
  border-radius: var(--eq-radius-md);
  transition: opacity var(--eq-transition);
}

.brand-link:hover {
  opacity: 0.92;
}

.brand-mark {
  width: 44px;
  height: 44px;
  border-radius: 14px;
  background: linear-gradient(135deg, #0ea5e9, #6366f1);
  color: #fff;
  font-weight: 700;
  font-size: 15px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 8px 20px rgba(14, 165, 233, 0.35);
  flex-shrink: 0;
}

.brand-title {
  margin: 0;
  font-size: 18px;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--eq-text);
  line-height: 1.3;
}

.brand-sub {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--eq-text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 280px;
}

.topbar-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}

.nav-pills {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.nav-divider {
  width: 1px;
  height: 22px;
  margin: 0 4px;
  background: var(--eq-border);
  flex-shrink: 0;
}

.nav-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  border-radius: var(--eq-radius-full);
  font-size: 13px;
  font-weight: 500;
  color: var(--eq-text-secondary);
  text-decoration: none;
  background: transparent;
  border: 1px solid transparent;
  transition: all var(--eq-transition);
}

.nav-pill:hover {
  color: var(--eq-primary-dark);
  background: rgba(14, 165, 233, 0.08);
}

.nav-pill--active {
  color: #fff !important;
  background: linear-gradient(135deg, var(--eq-primary), #6366f1) !important;
  box-shadow: 0 4px 12px rgba(14, 165, 233, 0.3);
}

.nav-pill--active .nav-icon {
  color: #ffffff !important;
  opacity: 1;
}

.nav-pill--cta {
  background: var(--eq-primary-soft);
  color: var(--eq-primary-dark);
}

.nav-icon {
  font-size: 12px;
  opacity: 0.85;
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-left: 8px;
  border-left: 1px solid var(--eq-border);
}

.user-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--eq-text);
}

.main-content {
  flex: 1;
  min-height: 0;
  width: 100%;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

@media (max-width: 900px) {
  .topbar {
    flex-direction: column;
    align-items: stretch;
  }

  .topbar-actions {
    flex-direction: column;
    align-items: stretch;
  }

  .nav-pills {
    justify-content: flex-start;
  }

  .user-chip {
    border-left: none;
    padding-left: 0;
    justify-content: space-between;
  }

  .brand-sub {
    max-width: none;
  }
}
</style>
