<template>
  <div>
    <header class="page-header">
      <h1 class="page-title">运营概览</h1>
      <el-date-picker v-model="date" value-format="YYYY-MM-DD" :clearable="false" aria-label="运营日期" @change="load" />
    </header>
    <section class="surface metrics">
      <div>班次总数<strong>{{ summary.totalSchedules }}</strong></div>
      <div>有效订票<strong>{{ summary.validTickets }}</strong></div>
      <div>实收票款<strong>{{ formatMoney(summary.totalRevenue) }}</strong></div>
      <router-link :to="{ path: '/admin/refunds', query: { pending: '1', date } }">
        待审退票<strong>{{ summary.pendingRefunds }} <el-icon><Right /></el-icon></strong>
      </router-link>
    </section>
    <section class="surface">
      <header class="surface-head">
        <h2>{{ date === today() ? '今日班次' : '当日班次' }}</h2>
        <el-button link type="primary" @click="$router.push('/admin/schedules')">班次管理 →</el-button>
      </header>
      <div class="list">
        <el-table v-loading="loading" :data="rows" empty-text="当日暂无排班">
          <el-table-column label="发车时间" width="115">
            <template #default="{ row }"><strong>{{ formatTime(row.departTime) }}</strong></template>
          </el-table-column>
          <el-table-column label="线路" min-width="220">
            <template #default="{ row }"><span class="route-code-pill soft">{{ row.routeCode }}</span>　{{ row.routeName }}</template>
          </el-table-column>
          <el-table-column label="车牌" prop="busPlate" width="130" />
          <el-table-column label="已订 / 总座" width="125">
            <template #default="{ row }">{{ row.validTickets }} / {{ row.totalSeats }}</template>
          </el-table-column>
          <el-table-column label="上座率" min-width="155">
            <template #default="{ row }"><el-progress :percentage="Number(row.occupancyRate)" color="var(--brand-primary)" /></template>
          </el-table-column>
          <el-table-column label="状态" width="105" align="center">
            <template #default="{ row }">
              <span class="flat-badge" :class="SCHEDULE_STATUS_META[row.status]?.type">{{ SCHEDULE_STATUS_META[row.status]?.label }}</span>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination v-if="total > 10" v-model:current-page="page" class="pagination-bar" :total="total" layout="prev, pager, next" @current-change="loadRows" />
      </div>
    </section>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { Right } from '@element-plus/icons-vue'
import { getStatsByScheduleApi, getStatsSummaryApi } from '@/api/admin'
import { today, formatTime, formatMoney, SCHEDULE_STATUS_META } from '@/utils/format'

const date = ref(today())
const summary = ref({})
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
let request = 0

async function loadRows() {
  const current = ++request
  loading.value = true
  const data = await getStatsByScheduleApi({ startDate: date.value, endDate: date.value, pageNum: page.value, pageSize: 10 }).catch(() => null)
  if (current !== request) return
  rows.value = data?.list || []
  total.value = data?.total || 0
  loading.value = false
}

async function load() {
  page.value = 1
  const day = date.value
  loadRows()
  const data = await getStatsSummaryApi({ startDate: day, endDate: day }).catch(() => null)
  if (date.value === day) summary.value = data || {}
}

onMounted(load)
</script>

<style scoped>
.metrics { display: grid; grid-template-columns: repeat(4, 1fr); padding: 24px 0; margin-bottom: 22px; color: var(--text-muted); }
.metrics > * { padding: 0 28px; border-right: 1px solid var(--divider-color); }
.metrics strong { color: var(--text-primary); display: flex; align-items: center; gap: 8px; font: 700 29px/1.2 Arial, sans-serif; margin-top: 8px; }
.metrics a { color: inherit; text-decoration: none; border: none; }
.metrics a strong { color: var(--accent-amber-text); }
.metrics i { font-size: 19px; }
.list { padding: 12px 20px 18px; }
</style>
