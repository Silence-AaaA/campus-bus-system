<template>
  <div class="admin-shell">
    <aside class="admin-sidebar">
      <div class="sidebar-brand" @click="$router.push('/admin/routes')">
        <span class="brand-mark">
          <svg viewBox="0 0 32 32" width="20" height="20" fill="none" aria-hidden="true">
            <rect x="4" y="6" width="24" height="16" rx="4" fill="#FFFFFF" />
            <rect x="7" y="9" width="18" height="7" rx="1.8" fill="#134E4A" />
            <circle cx="9.5" cy="24.5" r="2.5" fill="#E85D04" />
            <circle cx="22.5" cy="24.5" r="2.5" fill="#E85D04" />
          </svg>
        </span>
        <div class="brand-copy">
          <div class="brand-title">校途班车管理</div>
          <div class="brand-sub mono-num">DISPATCH CONSOLE</div>
        </div>
      </div>

      <div class="nav-section-label">运营调度</div>
      <nav class="sidebar-nav" aria-label="管理员端主导航">
        <router-link to="/admin/routes" class="sidebar-link">
          <el-icon class="nav-icon"><Guide /></el-icon>
          <span>线路管理</span>
        </router-link>
        <router-link to="/admin/schedules" class="sidebar-link">
          <el-icon class="nav-icon"><Calendar /></el-icon>
          <span>班次管理</span>
        </router-link>
        <router-link to="/admin/refunds" class="sidebar-link">
          <el-icon class="nav-icon"><DocumentChecked /></el-icon>
          <span>订单与退票管理</span>
          <span v-if="pendingRefunds > 0" class="pending-badge mono-num" title="待审退票">
            {{ pendingRefunds > 99 ? '99+' : pendingRefunds }}
          </span>
        </router-link>
        <router-link to="/admin/stats" class="sidebar-link">
          <el-icon class="nav-icon"><DataAnalysis /></el-icon>
          <span>运营统计</span>
        </router-link>
      </nav>

      <div class="sidebar-footer">
        <div class="admin-card">
          <span class="admin-avatar">{{ adminInitial }}</span>
          <div class="admin-info">
            <span class="admin-name">{{ auth.user?.name || '管理员' }}</span>
            <span class="admin-account mono-num">{{ auth.user?.account }}</span>
          </div>
        </div>
        <button type="button" class="sidebar-logout" @click="handleLogout">
          <el-icon><SwitchButton /></el-icon>
          <span>退出登录</span>
        </button>
      </div>
    </aside>

    <div class="admin-content-wrap">
      <header class="admin-topbar">
        <div class="topbar-left">
          <span class="topbar-crumb">运营控制台</span>
          <span class="crumb-sep">/</span>
          <span class="topbar-title">{{ currentTitle }}</span>
        </div>
        <div class="topbar-right">
          <span class="topbar-date mono-num">{{ todayText }}</span>
          <span class="flat-badge info no-dot">管理员</span>
        </div>
      </header>

      <main class="admin-main">
        <router-view v-slot="{ Component }">
          <transition name="route-fade" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Calendar, DataAnalysis, DocumentChecked, Guide, SwitchButton } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { getStatsSummaryApi } from '@/api/admin'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const pendingRefunds = ref(0)
const currentTitle = computed(() => route.meta.title || '运营管理台')

const adminInitial = computed(() => {
  const name = (auth.user?.name || '管').trim()
  return name.slice(0, 1)
})

const todayText = computed(() => {
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  const week = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()]
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${week}`
})

async function refreshPendingCount() {
  try {
    const data = await getStatsSummaryApi({})
    pendingRefunds.value = Number(data?.pendingRefunds || 0)
  } catch {
    // 角标为辅助提醒，失败时静默忽略
  }
}

watch(
  () => route.path,
  () => {
    refreshPendingCount()
  }
)

onMounted(refreshPendingCount)

function handleLogout() {
  auth.logout()
  router.push('/login')
}
</script>

<style scoped>
.admin-shell {
  display: flex;
  min-height: 100vh;
}

.admin-sidebar {
  position: sticky;
  top: 0;
  height: 100vh;
  width: 240px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  background:
    radial-gradient(circle at 0% 0%, rgba(232, 93, 4, 0.14), transparent 34%),
    linear-gradient(180deg, #134E4A 0%, #0D3835 65%, #092725 100%);
  color: #FFFFFF;
  box-shadow: 4px 0 20px rgba(9, 39, 37, 0.12);
  z-index: 20;
}

.sidebar-brand {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 20px 18px 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
  cursor: pointer;
}

.brand-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.14);
  border: 1px solid rgba(255, 255, 255, 0.22);
  flex-shrink: 0;
}

.brand-title {
  font-size: 15px;
  font-weight: 700;
  color: #FFFFFF;
  letter-spacing: 0.02em;
}

.brand-sub {
  font-size: 9.5px;
  color: rgba(204, 232, 228, 0.72);
  letter-spacing: 0.12em;
  margin-top: 2px;
}

.nav-section-label {
  padding: 18px 20px 8px;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: rgba(204, 232, 228, 0.55);
}

.sidebar-nav {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 0 12px;
}

.sidebar-link {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 14px;
  border-radius: 10px;
  color: rgba(235, 246, 244, 0.78);
  text-decoration: none;
  font-size: 14px;
  font-weight: 500;
  transition: background-color 0.18s ease, color 0.18s ease, transform 0.18s ease;
}

.nav-icon {
  font-size: 17px;
  flex-shrink: 0;
}

.sidebar-link:hover {
  background-color: rgba(255, 255, 255, 0.1);
  color: #FFFFFF;
}

.sidebar-link.router-link-active {
  background-color: rgba(255, 255, 255, 0.16);
  color: #FFFFFF;
  font-weight: 600;
  box-shadow: inset 3px 0 0 var(--accent-amber);
}

.pending-badge {
  margin-left: auto;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background-color: var(--accent-amber);
  color: #FFFFFF;
  font-size: 11px;
  font-weight: 700;
  box-shadow: 0 2px 6px rgba(232, 93, 4, 0.45);
}

.sidebar-footer {
  padding: 14px 14px 18px;
  border-top: 1px solid rgba(255, 255, 255, 0.1);
}

.admin-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.08);
  margin-bottom: 10px;
}

.admin-avatar {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background-color: var(--accent-amber);
  color: #FFFFFF;
  font-weight: 700;
  font-size: 13px;
  flex-shrink: 0;
}

.admin-info {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
  min-width: 0;
}

.admin-name {
  font-size: 13px;
  font-weight: 600;
  color: #FFFFFF;
}

.admin-account {
  font-size: 11.5px;
  color: rgba(204, 232, 228, 0.72);
}

.sidebar-logout {
  width: 100%;
  height: 34px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 500;
  color: rgba(255, 255, 255, 0.9);
  background-color: transparent;
  border: 1px solid rgba(255, 255, 255, 0.22);
  border-radius: 8px;
  cursor: pointer;
  transition: background-color 0.18s ease, border-color 0.18s ease;
}

.sidebar-logout:hover {
  background-color: rgba(255, 255, 255, 0.12);
  border-color: rgba(255, 255, 255, 0.45);
}

.admin-content-wrap {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.admin-topbar {
  position: sticky;
  top: 0;
  z-index: 15;
  height: 60px;
  padding: 0 28px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: var(--bg-glass);
  backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--border-color);
}

.topbar-left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.topbar-crumb {
  font-size: 13px;
  color: var(--text-muted);
}

.crumb-sep {
  color: var(--border-strong);
  font-size: 13px;
}

.topbar-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
}

.topbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.topbar-date {
  font-size: 12.5px;
  color: var(--text-muted);
}

.admin-main {
  flex: 1;
  padding: 24px 28px 36px;
  max-width: 1440px;
  width: 100%;
}
</style>
