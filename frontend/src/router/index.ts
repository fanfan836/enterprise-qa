import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '../views/HomeView.vue'
import DocumentUploadView from '../views/DocumentUploadView.vue'
import QaView from '../views/QaView.vue'
import LoginView from '../views/LoginView.vue'
import KnowledgeBaseView from '../views/KnowledgeBaseView.vue'
import FeedbackView from '../views/FeedbackView.vue'
import AdminFeedbackView from '../views/AdminFeedbackView.vue'
import AdminEvalView from '../views/AdminEvalView.vue'
import { useAuthStore } from '../stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: LoginView, meta: { public: true } },
    {
      path: '/',
      name: 'home',
      component: HomeView,
      meta: { roles: ['ADMIN'] },
    },
    {
      path: '/knowledge-bases',
      name: 'knowledge-bases',
      component: KnowledgeBaseView,
      meta: { roles: ['ADMIN'] },
    },
    {
      path: '/documents',
      name: 'documents',
      component: DocumentUploadView,
      meta: { roles: ['ADMIN'] },
    },
    {
      path: '/qa',
      name: 'qa',
      component: QaView,
      meta: { roles: ['ADMIN', 'EMPLOYEE'] },
    },
    {
      path: '/feedback',
      name: 'feedback',
      component: FeedbackView,
      meta: { roles: ['ADMIN', 'EMPLOYEE'] },
    },
    {
      path: '/admin/feedback',
      name: 'admin-feedback',
      component: AdminFeedbackView,
      meta: { roles: ['ADMIN'] },
    },
    {
      path: '/admin/eval',
      name: 'admin-eval',
      component: AdminEvalView,
      meta: { roles: ['ADMIN'] },
    },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (!auth.loaded.value) {
    await auth.refresh()
  }

  if (to.meta.public) {
    if (auth.isAuthenticated.value && to.name === 'login') {
      return auth.isAdmin.value ? '/documents' : '/qa'
    }
    return true
  }

  if (!auth.isAuthenticated.value) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }

  const roles = to.meta.roles as string[] | undefined
  if (roles && auth.role.value && !roles.includes(auth.role.value)) {
    return auth.isAdmin.value ? '/documents' : '/qa'
  }

  return true
})

export default router
