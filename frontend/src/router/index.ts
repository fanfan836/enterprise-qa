import { createRouter, createWebHistory } from 'vue-router'
import HomeView from '../views/HomeView.vue'
import DocumentUploadView from '../views/DocumentUploadView.vue'
import QaView from '../views/QaView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', name: 'home', component: HomeView },
    { path: '/documents', name: 'documents', component: DocumentUploadView },
    { path: '/qa', name: 'qa', component: QaView },
  ],
})

export default router

