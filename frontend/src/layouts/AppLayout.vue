<template>
  <div>
    <header class="topbar">
      <div class="content-width bar">
        <router-link :to="auth.homePath" class="brand">
          <img src="@/assets/brand.svg" width="36" alt="" />校途{{ admin ? '运营' : '班车' }}
        </router-link>
        <nav aria-label="主导航">
          <router-link v-for="item in links" :key="item.path" :to="item.path">
            <SparkIcon v-if="item.name === 'PassengerAssistant'" />
            {{ item.meta.title }}
            <span v-if="item.name === 'AdminRefunds' && pending" class="count">{{ pending }}</span>
          </router-link>
        </nav>
        <el-dropdown trigger="click" @command="onCommand">
          <button class="account">
            <span>{{ name.slice(0, 1) }}</span>{{ name }}
            <el-icon><ArrowDown /></el-icon>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item disabled>{{ auth.user?.account }}</el-dropdown-item>
              <el-dropdown-item v-if="!admin" command="profile">个人中心</el-dropdown-item>
              <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>
    <main :class="{ 'content-width page-content': route.name !== 'PassengerSchedules' }">
      <router-view @reviewed="refreshPending" />
    </main>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ArrowDown } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { getStatsSummaryApi } from '@/api/admin'
import SparkIcon from '@/components/SparkIcon.vue'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const admin = computed(() => auth.role === 'ADMIN')
const name = computed(() => auth.user?.name || (admin.value ? '管理员' : '乘客'))
const links = computed(() => router.getRoutes().filter(item =>
  item.meta.role === auth.role && item.meta.title && item.name !== 'PassengerProfile'
))
const pending = ref(0)

async function refreshPending() {
  if (!admin.value) return
  const summary = await getStatsSummaryApi({}).catch(() => null)
  pending.value = summary?.pendingRefunds || 0
}

watch(() => route.path, refreshPending, { immediate: true })

function onCommand(command) {
  if (command === 'profile') return router.push('/passenger/profile')
  auth.logout()
  router.replace('/login')
}
</script>

<style scoped>
.topbar { background: white; border-bottom: 1px solid var(--border-color); position: sticky; top: 0; z-index: 1000; }
.bar, nav, a, .account { display: flex; align-items: center; }
.bar { height: 68px; gap: clamp(26px, 6vw, 78px); white-space: nowrap; }
a { color: var(--text-secondary); text-decoration: none; gap: 8px; }
.brand { color: var(--text-primary); font-size: 20px; font-weight: 750; }
nav { height: 100%; gap: clamp(20px, 3vw, 42px); margin-right: auto; }
nav a { height: 100%; position: relative; font-size: 15px; font-weight: 550; }
nav a:hover, nav a.router-link-active { color: var(--brand-primary); }
nav a.router-link-active::after { content: ''; position: absolute; inset: auto 6px 0; height: 3px; border-radius: 4px 4px 0 0; background: currentColor; }
.account { border: none; background: none; color: var(--text-primary); gap: 9px; cursor: pointer; font: inherit; }
.account span { background: #e3ecff; color: #194496; border-radius: 50%; line-height: 34px; width: 34px; font-weight: 600; }
.count { background: var(--accent-amber-soft); color: var(--accent-amber-text); padding: 0 6px; border-radius: 8px; font-size: 12px; }
.page-content { padding-block: 26px 42px; }
</style>
