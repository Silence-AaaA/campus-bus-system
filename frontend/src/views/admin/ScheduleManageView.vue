<template>
  <div>
    <div class="page-header">
      <div class="page-title-group">
        <h2 class="page-title">班次管理</h2>
        <p class="page-subtitle">排班维护、售票状态调整与座位查看。</p>
      </div>
      <el-button type="primary" @click="openCreateDialog">
        <el-icon><Plus /></el-icon>
        <span>新增班次</span>
      </el-button>
    </div>

    <div class="filter-bar">
      <el-select v-model="query.routeId" placeholder="全部线路" clearable style="width: 220px;">
        <el-option
          v-for="r in allRoutes"
          :key="r.id"
          :label="`${r.routeCode} · ${r.routeName}${r.status === 0 ? ' (停用)' : ''}`"
          :value="r.id"
        />
      </el-select>
      <el-date-picker
        v-model="query.departDate"
        type="date"
        value-format="YYYY-MM-DD"
        placeholder="发车日期"
        clearable
        style="width: 170px;"
      />
      <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 150px;">
        <el-option label="在售" value="OPEN" />
        <el-option label="停售" value="CLOSED" />
        <el-option label="已取消" value="CANCELLED" />
      </el-select>
      <el-button type="primary" @click="handleSearch">
        <el-icon><Search /></el-icon>
        <span>查询</span>
      </el-button>
      <el-button @click="handleReset">重置</el-button>
    </div>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows">
        <el-table-column label="线路" min-width="195">
          <template #default="{ row }">
            <div class="line-cell">
              <span class="route-code-pill soft">{{ row.routeCode }}</span>
              <strong class="route-name-txt">{{ row.routeName }}</strong>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="车牌号" width="120">
          <template #default="{ row }">
            <span class="mono-num plate-chip">{{ row.busPlate }}</span>
          </template>
        </el-table-column>
        <el-table-column label="发车时间" width="160">
          <template #default="{ row }">
            <span class="mono-num">{{ row.departDate }} {{ formatTime(row.departTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="票价" width="96" align="right">
          <template #default="{ row }">
            <span class="mono-num price-txt">{{ formatMoney(row.price) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="余票 / 总座" width="136" align="center">
          <template #default="{ row }">
            <div class="seat-meter-cell">
              <span class="mono-num">{{ row.remainingSeats }} / {{ row.totalSeats }}</span>
              <div class="mini-progress" style="width: 78px;">
                <div
                  class="mini-progress-bar"
                  :class="row.remainingSeats === 0 ? 'danger' : row.remainingSeats <= 5 ? 'amber' : 'success'"
                  :style="{ width: `${row.totalSeats ? Math.round((row.remainingSeats / row.totalSeats) * 100) : 0}%` }"
                ></div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="订单数" width="84" align="center">
          <template #default="{ row }">
            <span class="mono-num order-num-pill">{{ row.orderCount }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="102" align="center">
          <template #default="{ row }">
            <span class="flat-badge" :class="SCHEDULE_STATUS_META[row.status]?.type || 'neutral'">
              {{ SCHEDULE_STATUS_META[row.status]?.label || row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="320" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openSeatModal(row)">座位图</el-button>
            <el-button link type="primary" :disabled="row.status === 'CANCELLED'" @click="openEditDialog(row)">
              编辑
            </el-button>
            <el-button
              v-if="row.status === 'OPEN'"
              link
              type="warning"
              @click="changeStatus(row, 'CLOSED')"
            >
              停售
            </el-button>
            <el-button
              v-if="row.status === 'CLOSED'"
              link
              type="success"
              @click="changeStatus(row, 'OPEN')"
            >
              恢复在售
            </el-button>
            <el-button
              v-if="row.status !== 'CANCELLED'"
              link
              type="danger"
              @click="changeStatus(row, 'CANCELLED')"
            >
              取消
            </el-button>
            <el-button link type="danger" @click="removeSchedule(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-bar">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadData"
          @size-change="handleSizeChange"
        />
      </div>
    </div>

    <!-- 新增/编辑班次弹窗 -->
    <el-dialog
      v-model="dialog.visible"
      :title="dialog.id ? '编辑班次' : '新增班次'"
      width="490px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="dialog.form" :rules="formRules" label-width="96px">
        <el-form-item label="所属线路" prop="routeId">
          <el-select v-model="dialog.form.routeId" placeholder="请选择启用线路" style="width: 100%;">
            <el-option
              v-for="r in enabledRoutes"
              :key="r.id"
              :label="`${r.routeCode} · ${r.routeName}`"
              :value="r.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="车牌号" prop="busPlate">
          <el-input v-model="dialog.form.busPlate" placeholder="如 豫G·C1008" maxlength="16" />
        </el-form-item>
        <el-form-item label="发车日期" prop="departDate">
          <el-date-picker
            v-model="dialog.form.departDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择日期"
            style="width: 100%;"
          />
        </el-form-item>
        <el-form-item label="发车时刻" prop="departTime">
          <el-time-picker
            v-model="dialog.form.departTime"
            format="HH:mm"
            value-format="HH:mm:ss"
            placeholder="选择时刻"
            style="width: 100%;"
          />
        </el-form-item>
        <el-form-item label="班次票价" prop="price">
          <el-input-number v-model="dialog.form.price" :min="0" :precision="2" :step="0.5" style="width: 100%;" />
        </el-form-item>
        <el-form-item v-if="!dialog.id" label="总座位数" prop="totalSeats">
          <el-select v-model="dialog.form.totalSeats" style="width: 100%;">
            <el-option label="20 座（5 排 × 4）" :value="20" />
            <el-option label="32 座（8 排 × 4）" :value="32" />
            <el-option label="40 座（10 排 × 4）" :value="40" />
            <el-option label="44 座（11 排 × 4）" :value="44" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="dialog.submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <!-- 管理端实时座位图弹窗 -->
    <el-dialog v-model="seatModal.visible" title="实时座位图" width="580px" destroy-on-close>
      <div v-if="seatModal.schedule" class="seat-modal-summary">
        <div class="sms-top">
          <span class="route-code-pill soft">{{ seatModal.schedule.routeCode }}</span>
          <strong>{{ seatModal.schedule.routeName }}</strong>
          <span class="sms-seats mono-num">余票 {{ seatModal.schedule.remainingSeats }} / {{ seatModal.schedule.totalSeats }}</span>
        </div>
        <div class="sms-sub mono-num">
          {{ seatModal.schedule.departDate }} {{ formatTime(seatModal.schedule.departTime) }}
          · {{ seatModal.schedule.busPlate }}
        </div>
      </div>
      <div v-if="seatModal.loading" class="state-loading-box">正在加载实时座位…</div>
      <SeatGrid v-else :seats="seatModal.seats" mode="admin" />
      <template #footer>
        <el-button @click="seatModal.visible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'
import { getCommonRoutesApi } from '@/api/common'
import {
  createScheduleApi,
  deleteScheduleApi,
  getAdminSchedulesApi,
  getAdminSeatsApi,
  updateScheduleApi,
  updateScheduleStatusApi
} from '@/api/admin'
import { formatMoney, formatTime, SCHEDULE_STATUS_META } from '@/utils/format'
import SeatGrid from '@/components/SeatGrid.vue'

const loading = ref(false)
const allRoutes = ref([])
const rows = ref([])
const total = ref(0)

const enabledRoutes = computed(() => allRoutes.value.filter((r) => r.status === 1))

const query = reactive({
  routeId: null,
  departDate: '',
  status: '',
  pageNum: 1,
  pageSize: 10
})

const formRef = ref(null)
const dialog = reactive({
  visible: false,
  submitting: false,
  id: null,
  form: {
    routeId: null,
    busPlate: '',
    departDate: '',
    departTime: '08:00:00',
    price: 0,
    totalSeats: 40
  }
})

const formRules = {
  routeId: [{ required: true, message: '请选择线路', trigger: 'change' }],
  busPlate: [{ required: true, message: '请输入车牌号', trigger: 'blur' }],
  departDate: [{ required: true, message: '请选择发车日期', trigger: 'change' }],
  departTime: [{ required: true, message: '请选择发车时刻', trigger: 'change' }],
  price: [{ required: true, message: '请输入票价', trigger: 'change' }],
  totalSeats: [{ required: true, message: '请选择总座位数', trigger: 'change' }]
}

const seatModal = reactive({
  visible: false,
  loading: false,
  schedule: null,
  seats: []
})

async function loadRoutes() {
  allRoutes.value = await getCommonRoutesApi()
}

async function loadData() {
  loading.value = true
  try {
    const res = await getAdminSchedulesApi({
      routeId: query.routeId || undefined,
      departDate: query.departDate || undefined,
      status: query.status || undefined,
      pageNum: query.pageNum,
      pageSize: query.pageSize
    })
    rows.value = res.list || []
    total.value = res.total || 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.pageNum = 1
  loadData()
}
function handleSizeChange() {
  query.pageNum = 1
  loadData()
}
function handleReset() {
  query.routeId = null
  query.departDate = ''
  query.status = ''
  query.pageNum = 1
  loadData()
}

function openCreateDialog() {
  dialog.id = null
  dialog.form = {
    routeId: enabledRoutes.value[0]?.id ?? null,
    busPlate: '',
    departDate: '',
    departTime: '09:00:00',
    price: 0,
    totalSeats: 40
  }
  dialog.visible = true
}

function openEditDialog(row) {
  dialog.id = row.id
  dialog.form = {
    routeId: row.routeId,
    busPlate: row.busPlate,
    departDate: row.departDate,
    departTime: row.departTime,
    price: Number(row.price),
    totalSeats: row.totalSeats
  }
  dialog.visible = true
}

async function submitForm() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  dialog.submitting = true
  try {
    if (dialog.id) {
      await updateScheduleApi(dialog.id, {
        routeId: dialog.form.routeId,
        busPlate: dialog.form.busPlate.trim(),
        departDate: dialog.form.departDate,
        departTime: dialog.form.departTime,
        price: dialog.form.price
      })
      ElMessage.success('班次已更新')
    } else {
      await createScheduleApi({
        routeId: dialog.form.routeId,
        busPlate: dialog.form.busPlate.trim(),
        departDate: dialog.form.departDate,
        departTime: dialog.form.departTime,
        price: dialog.form.price,
        totalSeats: dialog.form.totalSeats
      })
      ElMessage.success(`班次已创建，并自动生成 ${dialog.form.totalSeats} 个 2+2 座位`)
    }
    dialog.visible = false
    await loadData()
  } finally {
    dialog.submitting = false
  }
}

async function changeStatus(row, target) {
  const tip = target === 'CANCELLED'
    ? `确认取消班次「${row.busPlate} · ${row.departDate} ${formatTime(row.departTime)}」？取消操作不可逆，存量已订票乘客可不受 15 分钟限制申请退票。`
    : `确认将班次状态切换为「${SCHEDULE_STATUS_META[target]?.label}」？`
  await ElMessageBox.confirm(tip, '状态变更确认', { type: 'warning' })
  await updateScheduleStatusApi(row.id, target)
  ElMessage.success('状态已更新')
  await loadData()
}

async function removeSchedule(row) {
  await ElMessageBox.confirm(
    `确认软删除班次「${row.busPlate} · ${row.departDate} ${formatTime(row.departTime)}」？仅无任何订票记录（含已退票）的班次允许删除，删除后同车辆时段可重新排班。`,
    '删除确认',
    { type: 'warning' }
  )
  await deleteScheduleApi(row.id)
  ElMessage.success('班次及空座位已软删除')
  await loadData()
}

async function openSeatModal(row) {
  seatModal.schedule = row
  seatModal.seats = []
  seatModal.visible = true
  seatModal.loading = true
  try {
    seatModal.seats = await getAdminSeatsApi(row.id)
  } finally {
    seatModal.loading = false
  }
}

onMounted(async () => {
  await Promise.all([loadRoutes(), loadData()])
})
</script>

<style scoped>
.line-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.route-name-txt {
  color: var(--text-primary);
  font-weight: 600;
}

.plate-chip {
  padding: 2px 7px;
  border-radius: var(--radius-xs);
  background-color: var(--bg-subtle);
  border: 1px solid var(--border-color);
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
}

.price-txt {
  font-weight: 700;
  color: var(--brand-pine);
}

.seat-meter-cell {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  font-size: 12.5px;
  font-weight: 600;
}

.order-num-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 26px;
  padding: 1px 8px;
  border-radius: var(--radius-pill);
  background-color: var(--bg-subtle);
  color: var(--text-secondary);
  font-size: 12.5px;
  font-weight: 600;
}

.seat-modal-summary {
  padding: 12px 16px;
  margin-bottom: 14px;
  border-radius: var(--radius-md);
  background-color: var(--bg-subtle);
  border: 1px solid var(--border-color);
}

.sms-top {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  color: var(--text-primary);
}

.sms-seats {
  margin-left: auto;
  font-size: 12.5px;
  font-weight: 700;
  color: var(--brand-pine);
}

.sms-sub {
  margin-top: 5px;
  font-size: 12px;
  color: var(--text-muted);
}
</style>
