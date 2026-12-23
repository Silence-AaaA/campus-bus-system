import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

import LoginView from '@/views/LoginView.vue'
import PassengerLayout from '@/layouts/PassengerLayout.vue'
import AdminLayout from '@/layouts/AdminLayout.vue'
import ScheduleHallView from '@/views/passenger/ScheduleHallView.vue'
import MyOrdersView from '@/views/passenger/MyOrdersView.vue'
import ProfileView from '@/views/passenger/ProfileView.vue'
import RouteManageView from '@/views/admin/RouteManageView.vue'
import ScheduleManageView from '@/views/admin/ScheduleManageView.vue'
import RefundManageView from '@/views/admin/RefundManageView.vue'
import StatsView from '@/views/admin/StatsView.vue'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: LoginView,
    meta: { public: true }
  },
  {
    path: '/',
    redirect: () => {
      const auth = useAuthStore()
      if (!auth.isAuthenticated) return '/login'
      return auth.role === 'ADMIN' ? '/admin/routes' : '/passenger/schedules'
    }
  },
  {
    path: '/passenger',
    component: PassengerLayout,
    redirect: '/passenger/schedules',
    meta: { role: 'PASSENGER' },
    children: [
      {
        path: 'schedules',
        name: 'PassengerSchedules',
        component: ScheduleHallView,
        meta: { role: 'PASSENGER', title: '班次与选座大厅' }
      },
      {
        path: 'orders',
        name: 'PassengerOrders',
        component: MyOrdersView,
        meta: { role: 'PASSENGER', title: '我的订票与凭证' }
      },
      {
        path: 'profile',
        name: 'PassengerProfile',
        component: ProfileView,
        meta: { role: 'PASSENGER', title: '个人中心' }
      }
    ]
  },
  {
    path: '/admin',
    component: AdminLayout,
    redirect: '/admin/routes',
    meta: { role: 'ADMIN' },
    children: [
      {
        path: 'routes',
        name: 'AdminRoutes',
        component: RouteManageView,
        meta: { role: 'ADMIN', title: '线路管理' }
      },
      {
        path: 'schedules',
        name: 'AdminSchedules',
        component: ScheduleManageView,
        meta: { role: 'ADMIN', title: '班次管理' }
      },
      {
        path: 'refunds',
        name: 'AdminRefunds',
        component: RefundManageView,
        meta: { role: 'ADMIN', title: '订单与退票管理' }
      },
      {
        path: 'stats',
        name: 'AdminStats',
        component: StatsView,
        meta: { role: 'ADMIN', title: '运营统计' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: () => {
      const auth = useAuthStore()
      return auth.isAuthenticated ? auth.homePath : '/login'
    }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    if (auth.isAuthenticated && auth.role) {
      return auth.homePath
    }
    return true
  }
  if (!auth.isAuthenticated) {
    return '/login'
  }
  if (!auth.role) {
    try {
      await auth.fetchMe()
    } catch {
      auth.logout()
      return '/login'
    }
  }
  if (to.meta.role && to.meta.role !== auth.role) {
    return auth.homePath
  }
  return true
})

export default router
