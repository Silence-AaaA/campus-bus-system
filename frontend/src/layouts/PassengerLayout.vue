<template>
  <div class="layout-shell">
    <header class="top-nav">
      <div class="top-nav-inner">
        <div class="brand-group" @click="$router.push('/passenger/schedules')">
          <span class="brand-mark">
            <svg viewBox="0 0 32 32" width="20" height="20" fill="none" aria-hidden="true">
              <rect x="4" y="6" width="24" height="16" rx="4" fill="#FFFFFF" />
              <rect x="7" y="9" width="18" height="7" rx="1.8" fill="#134E4A" />
              <circle cx="9.5" cy="24.5" r="2.5" fill="#E85D04" />
              <circle cx="22.5" cy="24.5" r="2.5" fill="#E85D04" />
            </svg>
          </span>
          <div class="brand-text">
            <span class="brand-title">校途班车</span>
            <span class="brand-sub">乘客端</span>
          </div>
        </div>

        <nav class="nav-links" aria-label="乘客端主导航">
          <router-link to="/passenger/schedules" class="nav-link">
            <el-icon><Tickets /></el-icon>
            <span>班次与选座</span>
          </router-link>
          <router-link to="/passenger/orders" class="nav-link">
            <el-icon><Postcard /></el-icon>
            <span>我的凭证</span>
          </router-link>
          <router-link to="/passenger/profile" class="nav-link">
            <el-icon><User /></el-icon>
            <span>个人中心</span>
          </router-link>
        </nav>

        <div class="user-group">
          <div class="user-chip">
            <span class="avatar-dot">{{ userInitial }}</span>
            <div class="user-meta">
              <span class="user-name">{{ auth.user?.name || '乘客' }}</span>
              <span class="user-account mono-num">{{ auth.user?.account }}</span>
            </div>
          </div>
          <button type="button" class="logout-btn" title="退出登录" @click="handleLogout">
            <el-icon><SwitchButton /></el-icon>
            <span>退出</span>
          </button>
        </div>
      </div>
    </header>

    <main class="main-container">
      <router-view v-slot="{ Component }">
        <transition name="route-fade" mode="out-in">
          <component :is="Component" />
        </transition>
      </router-view>
    </main>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { Postcard, SwitchButton, Tickets, User } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()

const userInitial = computed(() => {
  const name = (auth.user?.name || '乘').trim()
  return name.slice(0, 1)
})

function handleLogout() {
  auth.logout()
  router.push('/login')
}
</script>

<style scoped>
.layout-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.top-nav {
  position: sticky;
  top: 0;
  z-index: 100;
  height: 64px;
  background-color: var(--bg-glass);
  backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--border-color);
}

.top-nav-inner {
  max-width: 1240px;
  height: 100%;
  margin: 0 auto;
  padding: 0 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
}

.brand-group {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  flex-shrink: 0;
}

.brand-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: linear-gradient(145deg, #1A625D 0%, #134E4A 100%);
  box-shadow: 0 3px 10px rgba(19, 78, 74, 0.25);
  transition: transform 0.2s var(--ease-spring);
}

.brand-group:hover .brand-mark {
  transform: scale(1.06);
}

.brand-text {
  display: flex;
  align-items: center;
  gap: 8px;
}

.brand-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.01em;
}

.brand-sub {
  font-size: 11px;
  font-weight: 600;
  color: var(--brand-pine);
  background-color: var(--brand-pine-soft);
  border: 1px solid var(--brand-pine-border);
  border-radius: var(--radius-pill);
  padding: 1px 8px;
}

.nav-links {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 4px;
  border-radius: var(--radius-pill);
  background-color: var(--bg-subtle);
  border: 1px solid var(--border-color);
}

.nav-link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 16px;
  border-radius: var(--radius-pill);
  color: var(--text-secondary);
  text-decoration: none;
  font-size: 13.5px;
  font-weight: 600;
  white-space: nowrap;
  transition: color 0.18s ease, background-color 0.18s ease, box-shadow 0.18s ease;
}

.nav-link:hover {
  color: var(--brand-pine);
  background-color: rgba(255, 255, 255, 0.7);
}

.nav-link.router-link-active {
  color: #FFFFFF;
  background-color: var(--brand-pine);
  box-shadow: 0 2px 8px rgba(19, 78, 74, 0.24);
}

.user-group {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 4px 12px 4px 4px;
  border-radius: var(--radius-pill);
  background-color: var(--bg-surface);
  border: 1px solid var(--border-color);
}

.avatar-dot {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: linear-gradient(145deg, var(--brand-pine) 0%, #1F6F68 100%);
  color: #FFFFFF;
  font-size: 12px;
  font-weight: 700;
}

.user-meta {
  display: flex;
  flex-direction: column;
  line-height: 1.15;
}

.user-name {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-primary);
}

.user-account {
  font-size: 11px;
  color: var(--text-muted);
}

.logout-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 36px;
  padding: 0 12px;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--text-secondary);
  background-color: var(--bg-surface);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-pill);
  cursor: pointer;
  transition: color 0.18s ease, border-color 0.18s ease, background-color 0.18s ease;
}

.logout-btn:hover {
  color: var(--color-danger);
  border-color: var(--color-danger-border);
  background-color: var(--color-danger-bg);
}

.main-container {
  flex: 1;
  width: 100%;
  max-width: 1240px;
  margin: 0 auto;
  padding: 26px 24px 40px;
}

@media (max-width: 820px) {
  .top-nav {
    height: auto;
    padding: 10px 0;
  }

  .top-nav-inner {
    flex-wrap: wrap;
    gap: 10px;
  }

  .nav-links {
    order: 3;
    width: 100%;
    justify-content: space-around;
  }

  .user-meta {
    display: none;
  }

  .user-chip {
    padding: 3px;
  }
}
</style>
