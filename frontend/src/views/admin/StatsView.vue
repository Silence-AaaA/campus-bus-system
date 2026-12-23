<template>
  <div>
    <div class="page-header">
      <div class="page-title-group">
        <h2 class="page-title">运营统计</h2>
      </div>
    </div>

    <div class="filter-bar">
      <el-date-picker
        v-model="dateRange"
        type="daterange"
        value-format="YYYY-MM-DD"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        clearable
        style="width: 280px;"
      />
      <el-select v-model="scheduleQuery.routeId" placeholder="班次明细筛选线路" clearable style="width: 220px;">
        <el-option
          v-for="r in routeOptions"
          :key="r.id"
          :label="`${r.routeCode} · ${r.routeName}`"
          :value="r.id"
        />
      </el-select>
      <el-button type="primary" @click="handleSearch">
        <el-icon><Search /></el-icon>
        <span>查询统计</span>
      </el-button>
      <el-button @click="handleReset">重置</el-button>
    </div>

    <!-- 顶部 4 张差异化视觉 KPI 卡片 -->
    <div class="kpi-grid">
      <div class="kpi-card transit-enter" style="animation-delay: 0ms;">
        <div class="kpi-top">
          <span class="kpi-label">总班次</span>
          <span class="kpi-icon pine"><el-icon><Calendar /></el-icon></span>
        </div>
        <div class="kpi-value mono-num">{{ summary.totalSchedules }}</div>
        <div class="kpi-foot">本期排班总数</div>
      </div>

      <div class="kpi-card transit-enter" style="animation-delay: 50ms;">
        <div class="kpi-top">
          <span class="kpi-label">有效订票（张）</span>
          <span class="kpi-icon teal"><el-icon><Ticket /></el-icon></span>
        </div>
        <div class="kpi-value mono-num">{{ summary.validTickets }}</div>
        <div class="kpi-foot">当前有效乘车票数</div>
      </div>

      <div class="kpi-card revenue transit-enter" style="animation-delay: 100ms;">
        <div class="kpi-top">
          <span class="kpi-label">总实收（元）</span>
          <span class="kpi-icon green"><el-icon><Wallet /></el-icon></span>
        </div>
        <div class="kpi-value mono-num">{{ formatMoney(summary.totalRevenue) }}</div>
        <div class="kpi-foot">本期订单实收总额</div>
      </div>

      <div
        class="kpi-card pending-card transit-enter"
        :class="{ alert: Number(summary.pendingRefunds) > 0 }"
        style="animation-delay: 150ms;"
        @click="$router.push('/admin/refunds')"
      >
        <div class="kpi-top">
          <span class="kpi-label">待审退票（笔）</span>
          <span class="kpi-icon amber"><el-icon><Bell /></el-icon></span>
        </div>
        <div class="kpi-value mono-num">{{ summary.pendingRefunds }}</div>
        <div class="kpi-foot kpi-link">
          <span>{{ Number(summary.pendingRefunds) > 0 ? '点击前往审批处理 →' : '暂无待审申请' }}</span>
        </div>
      </div>
    </div>

    <!-- 按班次统计 -->
    <div class="table-card" style="margin-bottom: 20px;">
      <div class="section-head">
        <div class="sh-left">
          <strong class="section-title">按班次统计</strong>
        </div>
      </div>

      <el-table v-loading="loadingSched" :data="scheduleRows">
        <el-table-column label="线路" min-width="190">
          <template #default="{ row }">
            <div class="line-cell">
              <span class="route-code-pill soft">{{ row.routeCode }}</span>
              <strong>{{ row.routeName }}</strong>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="发车时间 / 车牌" min-width="200">
          <template #default="{ row }">
            <span class="mono-num">{{ row.departDate }} {{ formatTime(row.departTime) }} · {{ row.busPlate }}</span>
          </template>
        </el-table-column>
        <el-table-column label="班次状态" width="102" align="center">
          <template #default="{ row }">
            <span class="flat-badge" :class="SCHEDULE_STATUS_META[row.status]?.type || 'neutral'">
              {{ SCHEDULE_STATUS_META[row.status]?.label || row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="总座 / 有效票" width="118" align="center">
          <template #default="{ row }">
            <span class="mono-num">{{ row.totalSeats }} / <strong>{{ row.validTickets }}</strong></span>
          </template>
        </el-table-column>
        <el-table-column label="待审退票" width="96" align="center">
          <template #default="{ row }">
            <span v-if="Number(row.pendingRefunds) > 0" class="flat-badge amber no-dot mono-num">
              {{ row.pendingRefunds }}
            </span>
            <span v-else class="mono-num muted-num">0</span>
          </template>
        </el-table-column>
        <el-table-column label="实收票款" width="108" align="right">
          <template #default="{ row }">
            <span class="mono-num rev-num">{{ formatMoney(row.actualRevenue) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="退款金额" width="108" align="right">
          <template #default="{ row }">
            <span class="mono-num muted-num">{{ formatMoney(row.refundAmount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="上座率" width="148" align="right">
          <template #default="{ row }">
            <div class="occ-cell">
              <div class="mini-progress occ-bar">
                <div
                  class="mini-progress-bar"
                  :class="occBarClass(row.occupancyRate)"
                  :style="{ width: `${Math.min(100, Math.max(0, Number(row.occupancyRate || 0)))}%` }"
                ></div>
              </div>
              <span class="mono-num occ-val">{{ Number(row.occupancyRate).toFixed(1) }}%</span>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-bar">
        <el-pagination
          v-model:current-page="scheduleQuery.pageNum"
          v-model:page-size="scheduleQuery.pageSize"
          :total="scheduleTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadBySchedule"
          @size-change="() => { scheduleQuery.pageNum = 1; loadBySchedule() }"
        />
      </div>
    </div>

    <!-- 按线路汇总 -->
    <div class="table-card">
      <div class="section-head">
        <div class="sh-left">
          <strong class="section-title">按线路汇总</strong>
        </div>
      </div>

      <el-table v-loading="loadingRoute" :data="routeRows">
        <el-table-column label="线路编码 / 名称" min-width="210">
          <template #default="{ row }">
            <div class="line-cell">
              <span class="route-code-pill soft">{{ row.routeCode }}</span>
              <strong>{{ row.routeName }}</strong>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="区间" min-width="165">
          <template #default="{ row }">
            <span class="campus-pair">
              <span>{{ row.originCampus }}</span>
              <span class="pair-arrow">→</span>
              <span>{{ row.destCampus }}</span>
            </span>
          </template>
        </el-table-column>
        <el-table-column label="班次数" width="84" align="center">
          <template #default="{ row }">
            <span class="mono-num">{{ row.scheduleCount }}</span>
          </template>
        </el-table-column>
        <el-table-column label="总座位数" width="90" align="center">
          <template #default="{ row }">
            <span class="mono-num">{{ row.totalSeats }}</span>
          </template>
        </el-table-column>
        <el-table-column label="有效票" width="84" align="center">
          <template #default="{ row }">
            <strong class="mono-num">{{ row.validTickets }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="待审退票" width="96" align="center">
          <template #default="{ row }">
            <span v-if="Number(row.pendingRefunds) > 0" class="flat-badge amber no-dot mono-num">
              {{ row.pendingRefunds }}
            </span>
            <span v-else class="mono-num muted-num">0</span>
          </template>
        </el-table-column>
        <el-table-column label="实收票款" width="108" align="right">
          <template #default="{ row }">
            <span class="mono-num rev-num">{{ formatMoney(row.actualRevenue) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="退款金额" width="108" align="right">
          <template #default="{ row }">
            <span class="mono-num muted-num">{{ formatMoney(row.refundAmount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="上座率" width="148" align="right">
          <template #default="{ row }">
            <div class="occ-cell">
              <div class="mini-progress occ-bar">
                <div
                  class="mini-progress-bar"
                  :class="occBarClass(row.occupancyRate)"
                  :style="{ width: `${Math.min(100, Math.max(0, Number(row.occupancyRate || 0)))}%` }"
                ></div>
              </div>
              <span class="mono-num occ-val">{{ Number(row.occupancyRate).toFixed(1) }}%</span>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-bar">
        <el-pagination
          v-model:current-page="routeQuery.pageNum"
          v-model:page-size="routeQuery.pageSize"
          :total="routeTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadByRoute"
          @size-change="() => { routeQuery.pageNum = 1; loadByRoute() }"
        />
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Bell, Calendar, Search, Ticket, Wallet } from '@element-plus/icons-vue'
import { getCommonRoutesApi } from '@/api/common'
import { getStatsByRouteApi, getStatsByScheduleApi, getStatsSummaryApi } from '@/api/admin'
import { formatMoney, formatTime, SCHEDULE_STATUS_META } from '@/utils/format'

const dateRange = ref([])
const routeOptions = ref([])

const summary = reactive({
  totalSchedules: 0,
  validTickets: 0,
  totalRevenue: 0,
  pendingRefunds: 0
})

const loadingSched = ref(false)
const scheduleRows = ref([])
const scheduleTotal = ref(0)
const scheduleQuery = reactive({
  routeId: null,
  pageNum: 1,
  pageSize: 10
})

const loadingRoute = ref(false)
const routeRows = ref([])
const routeTotal = ref(0)
const routeQuery = reactive({
  pageNum: 1,
  pageSize: 10
})

function occBarClass(rate) {
  const num = Number(rate || 0)
  if (num >= 80) return 'amber'
  if (num >= 40) return 'success'
  return ''
}

function rangeParams() {
  if (Array.isArray(dateRange.value) && dateRange.value.length === 2) {
    return { startDate: dateRange.value[0], endDate: dateRange.value[1] }
  }
  return {}
}

async function loadSummary() {
  const data = await getStatsSummaryApi(rangeParams())
  Object.assign(summary, data || { totalSchedules: 0, validTickets: 0, totalRevenue: 0, pendingRefunds: 0 })
}

async function loadBySchedule() {
  loadingSched.value = true
  try {
    const res = await getStatsByScheduleApi({
      ...rangeParams(),
      routeId: scheduleQuery.routeId || undefined,
      pageNum: scheduleQuery.pageNum,
      pageSize: scheduleQuery.pageSize
    })
    scheduleRows.value = res.list || []
    scheduleTotal.value = res.total || 0
  } finally {
    loadingSched.value = false
  }
}

async function loadByRoute() {
  loadingRoute.value = true
  try {
    const res = await getStatsByRouteApi({
      ...rangeParams(),
      pageNum: routeQuery.pageNum,
      pageSize: routeQuery.pageSize
    })
    routeRows.value = res.list || []
    routeTotal.value = res.total || 0
  } finally {
    loadingRoute.value = false
  }
}

function handleSearch() {
  scheduleQuery.pageNum = 1
  routeQuery.pageNum = 1
  Promise.all([loadSummary(), loadBySchedule(), loadByRoute()])
}

function handleReset() {
  dateRange.value = []
  scheduleQuery.routeId = null
  scheduleQuery.pageNum = 1
  routeQuery.pageNum = 1
  Promise.all([loadSummary(), loadBySchedule(), loadByRoute()])
}

onMounted(async () => {
  routeOptions.value = await getCommonRoutesApi()
  await Promise.all([loadSummary(), loadBySchedule(), loadByRoute()])
})
</script>

<style scoped>
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 20px;
}

.kpi-card {
  position: relative;
  background-color: var(--bg-surface);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  padding: 18px 20px;
  box-shadow: var(--shadow-xs);
  transition: transform 0.2s var(--ease-out), box-shadow 0.2s var(--ease-out), border-color 0.2s ease;
}

.kpi-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-sm);
}

.kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.kpi-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}

.kpi-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 10px;
  font-size: 17px;
}

.kpi-icon.pine {
  background-color: var(--brand-blue-soft);
  color: var(--brand-blue);
}

.kpi-icon.teal {
  background-color: var(--color-info-bg);
  color: var(--color-info);
}

.kpi-icon.green {
  background-color: var(--color-success-bg);
  color: var(--color-success);
}

.kpi-icon.amber {
  background-color: var(--accent-amber-soft);
  color: var(--accent-amber);
}

.kpi-value {
  font-size: 30px;
  font-weight: 700;
  color: var(--text-primary);
  line-height: 1.15;
  letter-spacing: -0.02em;
}

.kpi-card.revenue .kpi-value {
  color: var(--color-success);
}

.kpi-foot {
  margin-top: 8px;
  font-size: 12px;
  color: var(--text-muted);
}

.pending-card {
  cursor: pointer;
}

.pending-card.alert {
  background: linear-gradient(135deg, #FFF8F2 0%, #FFFFFF 70%);
  border-color: var(--accent-amber-border);
  border-left: 4px solid var(--accent-amber);
}

.pending-card.alert .kpi-value {
  color: var(--accent-amber-text);
}

.pending-card.alert .kpi-link {
  color: var(--accent-amber-text);
  font-weight: 600;
}

.section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--divider-color);
}

.sh-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.section-title {
  font-size: 15px;
  color: var(--text-primary);
}

.section-note {
  font-size: 12px;
  color: var(--text-muted);
}

.line-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.campus-pair {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--text-secondary);
}

.pair-arrow {
  color: var(--accent-amber);
  font-weight: 700;
}

.rev-num {
  font-weight: 700;
  color: var(--brand-blue);
}

.muted-num {
  color: var(--text-muted);
}

.occ-cell {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}

.occ-bar {
  width: 68px;
  flex-shrink: 0;
}

.occ-val {
  min-width: 46px;
  font-size: 12.5px;
  font-weight: 700;
  color: var(--text-primary);
}

@media (max-width: 1080px) {
  .kpi-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 560px) {
  .kpi-grid {
    grid-template-columns: 1fr;
  }
}
</style>
