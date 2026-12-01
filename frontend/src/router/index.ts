import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { tokenStorage } from '../api/tokens'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('../views/LoginView.vue'),
      meta: { public: true }
    },
    {
      path: '/',
      component: () => import('../layouts/AppLayout.vue'),
      children: [
        {
          path: '',
          name: 'dashboard',
          component: () => import('../views/DashboardView.vue')
        },
        {
          // Visibility is enforced server-side: non-members only receive their own projects.
          path: 'projects',
          name: 'projects',
          component: () => import('../views/ProjectsView.vue')
        },
        {
          path: 'projects/:id',
          name: 'project-detail',
          component: () => import('../views/ProjectDetailView.vue')
        },
        {
          // Partner directory of the caller's organization; writes need manager roles.
          path: 'partners',
          name: 'partners',
          component: () => import('../views/PartnersView.vue')
        },
        {
          path: 'partners/:id',
          name: 'partner-detail',
          component: () => import('../views/PartnerDetailView.vue')
        },
        {
          path: 'users',
          name: 'users',
          component: () => import('../views/UsersView.vue'),
          meta: { requiresAdmin: true }
        }
        // Partners, contracts, approvals and reports routes are added in their
        // respective phases (see docs/ARCHITECTURE.md §6).
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/' }
  ]
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    return true
  }
  if (!tokenStorage.getAccessToken()) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  try {
    await auth.restore()
  } catch {
    auth.logout()
    return { name: 'login' }
  }
  if (to.meta.requiresAdmin && !auth.isAdmin) {
    return { name: 'dashboard' }
  }
  return true
})
