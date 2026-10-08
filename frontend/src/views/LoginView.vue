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
    ElMessage.success(`欢迎回来，${user.displayName}`)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    if (redirect) {
      await router.replace(redirect)
    } else {
      await router.replace(user.role === 'ADMIN' ? '/' : '/qa')
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '登录失败')
  } finally {
    loading.value = false
  }
}

function fillDemo(role: 'admin' | 'employee') {
  if (role === 'admin') {
    username.value = 'admin'
    password.value = 'admin123'
  } else {
    username.value = 'employee'
    password.value = 'employee123'
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-hero">
      <div class="hero-float">
        <div class="hero-brand-mark" aria-hidden="true">
          <img src="/favicon.svg" alt="" class="hero-brand-icon" width="112" height="107" />
          <span class="hero-brand-shine" />
        </div>
        <h2 class="hero-title">天河问答系统</h2>
        <p class="hero-desc">
          基于本地大模型的企业制度智能问答。检索有据、引用可追溯、流式作答，让合规咨询像对话一样自然。
        </p>
        <ul class="hero-features">
          <li>混合检索 · 多轮追问</li>
          <li>证据引用 · 权限隔离</li>
          <li>本地部署 · 内网可演示</li>
        </ul>
      </div>
    </div>

    <div class="login-panel glass-panel">
      <div class="panel-head">
        <h3>登录系统</h3>
        <p>管理员进入控制台；员工登录后直接进入制度问答</p>
      </div>

      <div class="demo-chips">
        <button type="button" class="demo-chip" @click="fillDemo('admin')">管理员演示</button>
        <button type="button" class="demo-chip" @click="fillDemo('employee')">员工演示</button>
      </div>

      <el-form label-position="top" class="login-form" @submit.prevent="submit">
        <el-form-item label="用户名">
          <el-input
            v-model="username"
            size="large"
            autocomplete="username"
            :disabled="loading"
            placeholder="admin 或 employee"
            @keyup.enter="submit"
          />
        </el-form-item>
        <el-form-item label="密码">
          <el-input
            v-model="password"
            size="large"
            type="password"
            show-password
            autocomplete="current-password"
            :disabled="loading"
            @keyup.enter="submit"
          />
        </el-form-item>
        <el-button type="primary" size="large" :loading="loading" class="submit-btn" @click="submit">
          {{ loading ? '登录中…' : '进入系统' }}
        </el-button>
      </el-form>

      <p class="footer-note">演示环境 · 生产须关闭默认账号</p>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1fr 420px;
  align-items: center;
  gap: 48px;
  padding: 48px clamp(24px, 6vw, 80px);
}

.login-hero {
  max-width: 520px;
}

.hero-float {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 16px;
  animation: hero-float 4.2s ease-in-out infinite;
}

@keyframes hero-float {
  0%,
  100% {
    transform: translateY(0);
  }
  50% {
    transform: translateY(-10px);
  }
}

.hero-brand-mark {
  position: relative;
  width: 112px;
  height: 107px;
  flex-shrink: 0;
  overflow: visible;
}

.hero-brand-icon {
  display: block;
  width: 100%;
  height: 100%;
  filter: drop-shadow(0 10px 28px rgba(134, 59, 255, 0.35));
}

.hero-brand-shine {
  position: absolute;
  inset: 0;
  background: linear-gradient(
    45deg,
    transparent 38%,
    rgba(255, 255, 255, 0.8) 50%,
    transparent 62%
  );
  mask-image: url('/favicon.svg');
  mask-size: 100% 100%;
  mask-repeat: no-repeat;
  mask-position: center;
  -webkit-mask-image: url('/favicon.svg');
  -webkit-mask-size: 100% 100%;
  -webkit-mask-repeat: no-repeat;
  -webkit-mask-position: center;
  transform: translate(-125%, -125%);
  animation: hero-brand-shine 2.6s ease-in-out infinite;
  pointer-events: none;
}

@keyframes hero-brand-shine {
  0%,
  55% {
    transform: translate(-125%, -125%);
  }
  75% {
    transform: translate(125%, 125%);
  }
  100% {
    transform: translate(125%, 125%);
  }
}

.hero-title {
  margin: 0;
  font-size: clamp(28px, 4vw, 40px);
  font-weight: 700;
  letter-spacing: -0.03em;
  line-height: 1.2;
  background: linear-gradient(135deg, #0f172a 0%, #0369a1 100%);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.hero-desc {
  margin: 0;
  font-size: 16px;
  line-height: 1.75;
  color: var(--eq-text-secondary);
}

.hero-features {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.hero-features li {
  padding: 8px 16px;
  border-radius: var(--eq-radius-full);
  background: rgba(255, 255, 255, 0.7);
  border: 1px solid var(--eq-border);
  font-size: 13px;
  color: var(--eq-text-secondary);
}

.login-panel {
  padding: 36px 32px;
  border-radius: var(--eq-radius-lg);
}

.panel-head h3 {
  margin: 0 0 6px;
  font-size: 22px;
  font-weight: 650;
  color: var(--eq-text);
}

.panel-head p {
  margin: 0 0 20px;
  font-size: 14px;
  color: var(--eq-text-muted);
}

.demo-chips {
  display: flex;
  gap: 8px;
  margin-bottom: 20px;
}

.demo-chip {
  flex: 1;
  padding: 8px 12px;
  border: 1px dashed var(--eq-border);
  border-radius: var(--eq-radius-sm);
  background: rgba(255, 255, 255, 0.5);
  color: var(--eq-text-secondary);
  font-size: 12px;
  cursor: pointer;
  transition: all var(--eq-transition);
}

.demo-chip:hover {
  border-color: var(--eq-primary);
  color: var(--eq-primary-dark);
  background: var(--eq-primary-soft);
}

.submit-btn {
  width: 100%;
  margin-top: 8px;
  height: 44px;
  font-size: 15px;
  font-weight: 600;
  border-radius: var(--eq-radius-sm) !important;
}

.footer-note {
  margin: 20px 0 0;
  text-align: center;
  font-size: 12px;
  color: var(--eq-text-muted);
}

@media (max-width: 960px) {
  .login-page {
    grid-template-columns: 1fr;
    padding-top: 32px;
  }

  .login-hero {
    text-align: center;
    max-width: none;
  }

  .hero-float {
    align-items: center;
    margin-left: auto;
    margin-right: auto;
  }

  .hero-features {
    justify-content: center;
  }
}
</style>
