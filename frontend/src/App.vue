<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from './stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const pageSubtitle = computed(() => {
  if (route.path === '/login') {
    return '登录 · 管理员 / 员工'
  }
  if (route.path === '/knowledge-bases') {
    return '知识库管理 · 启停与员工授权（管理员）'
  }
  if (route.path === '/documents') {
    return '文档上传 · 按页解析 · 索引（管理员）'
  }
  if (route.path === '/qa') {
    return '多轮 + 流式 RAG 问答 · 历史归档 · 证据追溯'
  }
  if (route.path === '/feedback') {
    return '问答反馈 · 查看处理进度'
  }
  if (route.path === '/admin/feedback') {
    return '反馈处理 · 管理员回复'
  }
  if (route.path === '/admin/eval') {
    return '封存测试集 · 批量评估（管理员）'
  }
  return '本地知识库问答系统 · 开发中'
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
  <div class="layout">
    <header class="header">
      <div>
        <h1>企业制度智能问答系统</h1>
        <p class="subtitle">{{ pageSubtitle }}</p>
      </div>
      <div class="right">
        <nav v-if="auth.isAuthenticated.value" class="nav">
          <router-link to="/" class="nav-link" active-class="active">首页</router-link>
          <router-link
            v-if="auth.isAdmin.value"
            to="/knowledge-bases"
            class="nav-link"
            active-class="active"
          >
            知识库
          </router-link>
          <router-link
            v-if="auth.isAdmin.value"
            to="/documents"
            class="nav-link"
            active-class="active"
          >
            文档上传
          </router-link>
          <router-link to="/qa" class="nav-link" active-class="active">智能问答</router-link>
          <router-link to="/feedback" class="nav-link" active-class="active">我的反馈</router-link>
          <router-link
            v-if="auth.isAdmin.value"
            to="/admin/feedback"
            class="nav-link"
            active-class="active"
          >
            反馈处理
          </router-link>
          <router-link
            v-if="auth.isAdmin.value"
            to="/admin/eval"
            class="nav-link"
            active-class="active"
          >
            效果评估
          </router-link>
        </nav>
        <div v-if="auth.user.value" class="user-box">
          <span class="user-text">
            {{ auth.user.value.displayName }}
            <el-tag size="small" type="info">{{ auth.user.value.role }}</el-tag>
          </span>
          <el-button size="small" @click="handleLogout">退出</el-button>
        </div>
        <router-link v-else-if="route.path !== '/login'" to="/login" class="nav-link">登录</router-link>
      </div>
    </header>

    <main class="main">
      <router-view />
    </main>
  </div>
</template>

<style scoped>
.layout {
  max-width: 1180px;
  margin: 0 auto;
  padding: 32px 20px 48px;
}

.header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 24px;
}

.header h1 {
  margin: 0 0 8px;
  font-size: 28px;
  font-weight: 600;
  color: #1f2a37;
}

.subtitle {
  margin: 0;
  color: #6b7280;
  font-size: 14px;
}

.right {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}

.nav {
  display: flex;
  gap: 8px;
}

.nav-link {
  padding: 8px 14px;
  border-radius: 8px;
  color: #374151;
  background: #fff;
  border: 1px solid #e5e7eb;
  font-size: 14px;
  text-decoration: none;
}

.nav-link.active {
  color: #fff;
  background: #409eff;
  border-color: #409eff;
}

.user-box {
  display: flex;
  align-items: center;
  gap: 8px;
}

.user-text {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #374151;
  font-size: 13px;
}

.main {
  min-height: 400px;
}
</style>
