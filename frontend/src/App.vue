<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()

const pageSubtitle = computed(() => {
  if (route.path === '/documents') {
    return '文档上传 · 按页解析 · 索引（T04/T05）'
  }
  if (route.path === '/qa') {
    return '单轮 RAG 问答 · 本地模型 · 证据追溯（T06）'
  }
  return '本地知识库问答系统 · 开发中'
})
</script>

<template>
  <div class="layout">
    <header class="header">
      <div>
        <h1>企业制度智能问答系统</h1>
        <p class="subtitle">{{ pageSubtitle }}</p>
      </div>
      <nav class="nav">
        <router-link to="/" class="nav-link" active-class="active">首页</router-link>
        <router-link to="/documents" class="nav-link" active-class="active">文档上传</router-link>
        <router-link to="/qa" class="nav-link" active-class="active">智能问答</router-link>
      </nav>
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

.nav {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

.nav-link {
  padding: 8px 14px;
  border-radius: 8px;
  color: #374151;
  background: #fff;
  border: 1px solid #e5e7eb;
  font-size: 14px;
}

.nav-link.active {
  color: #fff;
  background: #409eff;
  border-color: #409eff;
}

.main {
  min-height: 400px;
}
</style>
