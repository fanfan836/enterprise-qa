<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const username = ref('admin')
const password = ref('admin123')
const loading = ref(false)
const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

async function submit() {
  if (loading.value) return
  if (!username.value.trim() || !password.value) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const user = await auth.login(username.value.trim(), password.value)
    ElMessage.success(`已登录：${user.displayName}`)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    if (redirect) {
      await router.replace(redirect)
    } else {
      await router.replace(user.role === 'ADMIN' ? '/documents' : '/qa')
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <el-card shadow="never" class="login-card">
    <template #header>
      <div class="header">
        <span>登录</span>
        <el-tag type="info" size="small">会话鉴权 · 本地开发</el-tag>
      </div>
    </template>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="演示账号：admin / admin123（管理员）；employee / employee123（员工）"
      class="hint"
    />

    <el-form label-position="top" @submit.prevent="submit">
      <el-form-item label="用户名">
        <el-input v-model="username" autocomplete="username" :disabled="loading" @keyup.enter="submit" />
      </el-form-item>
      <el-form-item label="密码">
        <el-input
          v-model="password"
          type="password"
          show-password
          autocomplete="current-password"
          :disabled="loading"
          @keyup.enter="submit"
        />
      </el-form-item>
      <el-button type="primary" :loading="loading" style="width: 100%" @click="submit">
        {{ loading ? '登录中…' : '登录' }}
      </el-button>
    </el-form>
  </el-card>
</template>

<style scoped>
.login-card {
  max-width: 420px;
  margin: 40px auto 0;
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.hint {
  margin-bottom: 16px;
}
</style>
