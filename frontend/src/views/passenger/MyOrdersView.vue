<template>
  <div>
    <div class="page-header">
      <div class="page-title-group">
        <h2 class="page-title">我的订票与凭证</h2>
        <p class="page-subtitle">查看电子乘车凭证、到站时刻或申请退票。</p>
      </div>
    </div>

    <!-- 状态胶囊 Tabs -->
    <div class="status-tabs" role="tablist" aria-label="订单状态筛选">
      <button
        v-for="tab in statusTabs"
        :key="tab.value || 'ALL'"
        type="button"
        role="tab"
        :aria-selected="query.orderStatus === tab.value"
        class="status-tab"
        :class="{ active: query.orderStatus === tab.value }"
        @click="switchStatus(tab.value)"
      >
        {{ tab.label }}
      </button>
    </div>

    <div class="filter-bar">
      <el-select v-model="query.routeId" placeholder="全部线路" clearable style="width: 220px;">
        <el-option
          v-for="r in routeOptions"
          :key="r.id"
          :label="`${r.routeCode} · ${r.routeName}`"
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
      <el-button type="primary" @click="handleSearch">
        <el-icon><Search /></el-icon>
        <span>查询</span>
      </el-button>
      <el-button @click="handleReset">重置</el-button>
    </div>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows" :row-class-name="rowClassName">
        <el-table-column label="订单号" prop="orderNo" width="195">
          <template #default="{ row }">
            <span class="mono-num order-no-txt">{{ row.orderNo }}</span>
          </template>
        </el-table-column>

        <el-table-column label="线路 / 班次" min-width="230">
          <template #default="{ row }">
            <div class="cell-strong">
              <span>{{ row.routeName }}</span>
              <span v-if="row.scheduleStatus === 'CANCELLED'" class="flat-badge danger" style="margin-left: 6px;">班次已取消</span>
            </div>
            <div class="cell-sub mono-num">
              {{ row.departDate }} {{ formatTime(row.departTime) }} · {{ row.busPlate }}
            </div>
          </template>
        </el-table-column>

        <el-table-column label="座位" width="86" align="center">
          <template #default="{ row }">
            <span class="mono-num seat-pill">{{ row.seatNo }}</span>
          </template>
        </el-table-column>

        <el-table-column label="成交票价" width="100" align="right">
          <template #default="{ row }">
            <span class="mono-num price-col">{{ formatMoney(row.amount) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="180" align="center">
          <template #default="{ row }">
            <span class="flat-badge" :class="orderBadgeType(row.orderStatus)">
              {{ orderStatusLabel(row.orderStatus) }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="下单时间" width="165">
          <template #default="{ row }">
            <span class="mono-num cell-sub">{{ row.createdAt }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openVoucher(row.id)">
              <el-icon><Ticket /></el-icon>
              <span>电子凭证</span>
            </el-button>
            <el-button
              v-if="row.orderStatus === 'BOOKED'"
              link
              type="danger"
              :disabled="!row.canRefund"
              @click="openRefundDialog(row)"
            >
              申请退票
            </el-button>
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

    <!-- 实体票根风格电子乘车凭证弹窗 -->
    <el-dialog v-model="voucherVisible" title="电子乘车凭证" width="520px" destroy-on-close>
      <div v-if="voucherLoading" class="state-loading-box">正在加载电子凭证…</div>
      <div v-else-if="voucher" class="boarding-pass">
        <div v-if="voucher.scheduleStatus === 'CANCELLED'" class="cancel-stripe-alert">
          <strong>班次已取消警示：</strong>该班次已被管理员取消，您可不受 15 分钟截止限制直接发起退票申请。
        </div>

        <!-- 深松墨绿票头 -->
        <div class="bp-header">
          <div class="bp-brand">
            <span class="bp-logo">校途</span>
            <div class="bp-meta">
              <span class="bp-title">校园班车电子登车牌</span>
              <span class="bp-order mono-num">{{ voucher.orderNo }}</span>
            </div>
          </div>
          <span class="bp-status-pill">{{ orderStatusLabel(voucher.orderStatus) }}</span>
        </div>

        <!-- 路线主视觉 -->
        <div class="bp-body">
          <div class="bp-route">
            <div class="bp-station">
              <small>始发校区</small>
              <strong>{{ voucher.originCampus }}</strong>
            </div>

            <div class="bp-track">
              <span class="route-code-pill soft">{{ voucher.routeCode }}</span>
              <svg viewBox="0 0 120 18" width="100%" height="18" aria-hidden="true">
                <line x1="6" y1="9" x2="108" y2="9" stroke="#9BC0BC" stroke-width="2" stroke-dasharray="4 4" />
                <circle cx="6" cy="9" r="4" fill="#134E4A" />
                <path d="M106 4 L115 9 L106 14" fill="none" stroke="#E85D04" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" />
              </svg>
              <span class="bp-dur mono-num">约 {{ voucher.durationMin }} 分钟</span>
            </div>

            <div class="bp-station right">
              <small>目的校区</small>
              <strong>{{ voucher.destCampus }}</strong>
            </div>
          </div>

          <div class="bp-depart-strip">
            <div class="strip-item">
              <span class="v-label">发车时刻</span>
              <strong class="strip-time mono-num">{{ formatTime(voucher.departTime) }}</strong>
            </div>
            <div class="strip-item">
              <span class="v-label">发车日期</span>
              <strong class="strip-val mono-num">{{ voucher.departDate }}</strong>
            </div>
            <div class="strip-item right">
              <span class="v-label">座位号</span>
              <strong class="strip-seat mono-num">{{ voucher.seatNo }}</strong>
            </div>
          </div>
        </div>

        <!-- 左右半圆撕票口 + 虚线打孔 -->
        <div class="bp-tear" aria-hidden="true">
          <span class="tear-hole left"></span>
          <span class="tear-line"></span>
          <span class="tear-hole right"></span>
        </div>

        <!-- 票根副券 -->
        <div class="bp-stub">
          <div class="bp-grid">
            <div class="v-item">
              <span class="v-label">乘车人</span>
              <span class="v-val">{{ voucher.passengerName }}</span>
            </div>
            <div class="v-item">
              <span class="v-label">学号 / 工号</span>
              <span class="v-val mono-num">{{ voucher.studentNo }}</span>
            </div>
            <div class="v-item">
              <span class="v-label">车牌号</span>
              <span class="v-val mono-num">{{ voucher.busPlate }}</span>
            </div>
            <div class="v-item">
              <span class="v-label">成交票价</span>
              <span class="v-val mono-num">{{ formatMoney(voucher.amount) }}</span>
            </div>
          </div>

          <!-- 斜角状态印章 -->
          <div class="bp-stamp" :class="stampClass(voucher.orderStatus)">
            {{ stampText(voucher.orderStatus) }}
          </div>

          <div v-if="voucher.refundReason || voucher.reviewRemark" class="voucher-audit-box">
            <div v-if="voucher.refundReason" class="audit-row">
              <span class="v-label">退票申请理由：</span>
              <span>{{ voucher.refundReason }}</span>
            </div>
            <div v-if="voucher.reviewRemark" class="audit-row">
              <span class="v-label">审批意见：</span>
              <span>{{ voucher.reviewRemark }}</span>
            </div>
            <div v-if="voucher.reviewedAt" class="audit-row">
              <span class="v-label">审批时间：</span>
              <span class="mono-num">{{ voucher.reviewedAt }}</span>
              <span v-if="voucher.reviewerName" class="reviewer-tag">（审批人：{{ voucher.reviewerName }}）</span>
            </div>
          </div>

          <!-- 确定性 SVG 条码装饰 + 路线图按钮 -->
          <div class="bp-bottom">
            <div class="barcode-wrap" aria-hidden="true">
              <svg viewBox="0 0 210 34" width="180" height="30" class="barcode-svg">
                <rect
                  v-for="(bar, i) in barcodeBars(voucher.orderNo)"
                  :key="i"
                  :x="bar.x"
                  y="0"
                  :width="bar.w"
                  height="34"
                  fill="#11221F"
                />
              </svg>
              <span class="barcode-tip mono-num">上车请向驾驶员出示本凭证</span>
            </div>

            <el-button type="primary" plain @click="openVoucherMap">
              <el-icon><MapLocation /></el-icon>
              <span>查看路线图</span>
            </el-button>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="voucherVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 退票申请弹窗 -->
    <el-dialog v-model="refundDialog.visible" title="申请退票" width="470px" destroy-on-close>
      <div v-if="refundDialog.order" class="flat-alert warning" style="margin-bottom: 14px;">
        订单号 <strong class="mono-num">{{ refundDialog.order.orderNo }}</strong>
        （{{ refundDialog.order.routeName }} · 座位 {{ refundDialog.order.seatNo }}）。
        <span v-if="refundDialog.order.scheduleStatus === 'CANCELLED'">该班次已取消，不受 15 分钟限制。</span>
        <span v-else>审核期间座位保持锁定；若被管理员驳回，车票仍可正常乘车且不可重复申请。</span>
      </div>
      <el-form ref="refundFormRef" :model="refundDialog.form" :rules="refundRules" label-position="top">
        <el-form-item label="退票申请理由（至少 4 个字）" prop="refundReason">
          <el-input
            v-model="refundDialog.form.refundReason"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="请说明退票原因，例如临时调课或改乘其他班次"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="refundDialog.visible = false">取消</el-button>
        <el-button type="danger" :loading="refundDialog.submitting" @click="submitRefund">
          提交退票申请
        </el-button>
      </template>
    </el-dialog>

    <RouteMapModal
      v-model:visible="mapState.visible"
      :route-id="mapState.routeId"
      :depart-date="mapState.departDate"
      :depart-time="mapState.departTime"
    />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { MapLocation, Search, Ticket } from '@element-plus/icons-vue'
import { getCommonRoutesApi } from '@/api/common'
import { applyRefundApi, getPassengerOrderDetailApi, getPassengerOrdersApi } from '@/api/passenger'
import { formatMoney, formatTime, ORDER_STATUS_META } from '@/utils/format'
import RouteMapModal from '@/components/RouteMapModal.vue'

const statusTabs = [
  { label: '全部订单', value: '' },
  { label: '已订票', value: 'BOOKED' },
  { label: '退票待审', value: 'REFUND_PENDING' },
  { label: '已退票', value: 'REFUNDED' },
  { label: '已驳回（仍可乘）', value: 'REFUND_REJECTED' }
]

const loading = ref(false)
const routeOptions = ref([])
const rows = ref([])
const total = ref(0)

const query = reactive({
  orderStatus: '',
  routeId: null,
  departDate: '',
  pageNum: 1,
  pageSize: 10
})

const voucherVisible = ref(false)
const voucherLoading = ref(false)
const voucher = ref(null)

const refundFormRef = ref(null)
const refundDialog = reactive({
  visible: false,
  submitting: false,
  order: null,
  form: {
    refundReason: ''
  }
})

const refundRules = {
  refundReason: [
    { required: true, message: '请填写退票申请理由', trigger: 'blur' },
    { min: 4, max: 200, message: '退票理由至少 4 个字符，最多 200 个字符', trigger: 'blur' }
  ]
}

const mapState = reactive({
  visible: false,
  routeId: null,
  departDate: '',
  departTime: ''
})

function orderStatusLabel(status) {
  return ORDER_STATUS_META[status]?.label || status
}

function orderBadgeType(status) {
  return ORDER_STATUS_META[status]?.type || 'neutral'
}

function stampClass(status) {
  if (status === 'BOOKED') return 'booked'
  if (status === 'REFUND_PENDING') return 'pending'
  if (status === 'REFUNDED') return 'refunded'
  return 'rejected'
}

function stampText(status) {
  if (status === 'BOOKED') return '有效乘车'
  if (status === 'REFUND_PENDING') return '退票审核中'
  if (status === 'REFUNDED') return '已退票'
  return '驳回·可乘'
}

// 基于订单号生成稳定的装饰条码序列
function barcodeBars(seedStr) {
  const s = String(seedStr || 'CAMPUSBUS')
  let hash = 2166136261
  for (let i = 0; i < s.length; i += 1) {
    hash ^= s.charCodeAt(i)
    hash = Math.imul(hash, 16777619)
  }
  const bars = []
  let x = 2
  while (x < 204) {
    hash = Math.imul(hash ^ (x * 31), 16777619)
    const w = ((hash >>> 0) % 3) + 1.4
    const gap = (((hash >>> 4) % 3) + 1.8)
    bars.push({ x, w })
    x += w + gap
  }
  return bars
}

function rowClassName({ row }) {
  return row.scheduleStatus === 'CANCELLED' && row.orderStatus === 'BOOKED' ? 'row-cancelled-alert' : ''
}

function switchStatus(status) {
  query.orderStatus = status
  query.pageNum = 1
  loadData()
}

async function loadData() {
  loading.value = true
  try {
    const res = await getPassengerOrdersApi({
      orderStatus: query.orderStatus || undefined,
      routeId: query.routeId || undefined,
      departDate: query.departDate || undefined,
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
  query.orderStatus = ''
  query.routeId = null
  query.departDate = ''
  query.pageNum = 1
  loadData()
}

async function openVoucher(orderId) {
  voucherVisible.value = true
  voucherLoading.value = true
  voucher.value = null
  try {
    voucher.value = await getPassengerOrderDetailApi(orderId)
  } finally {
    voucherLoading.value = false
  }
}

function openVoucherMap() {
  if (!voucher.value) return
  mapState.routeId = voucher.value.routeId
  mapState.departDate = voucher.value.departDate
  mapState.departTime = voucher.value.departTime
  mapState.visible = true
}

function openRefundDialog(row) {
  refundDialog.order = row
  refundDialog.form.refundReason = ''
  refundDialog.visible = true
}

async function submitRefund() {
  if (!refundFormRef.value || !refundDialog.order) return
  const valid = await refundFormRef.value.validate().catch(() => false)
  if (!valid) return
  refundDialog.submitting = true
  try {
    await applyRefundApi(refundDialog.order.id, {
      refundReason: refundDialog.form.refundReason.trim()
    })
    ElMessage.success('退票申请已提交，等待管理员审核')
    refundDialog.visible = false
    await loadData()
  } finally {
    refundDialog.submitting = false
  }
}

onMounted(async () => {
  const [routes] = await Promise.all([getCommonRoutesApi(), loadData()])
  routeOptions.value = routes || []
})
</script>

<style scoped>
.status-tabs {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 6px;
  padding: 5px;
  margin-bottom: 14px;
  border-radius: var(--radius-md);
  background-color: var(--bg-surface);
  border: 1px solid var(--border-color);
  box-shadow: var(--shadow-xs);
}

.status-tab {
  padding: 7px 16px;
  border-radius: var(--radius-sm);
  border: none;
  background: transparent;
  color: var(--text-secondary);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 0.18s ease, color 0.18s ease, box-shadow 0.18s ease;
}

.status-tab:hover {
  background-color: var(--bg-hover);
  color: var(--brand-pine);
}

.status-tab.active {
  background-color: var(--brand-pine);
  color: #FFFFFF;
  box-shadow: 0 2px 8px rgba(19, 78, 74, 0.22);
}

.order-no-txt {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-secondary);
}

.cell-strong {
  font-weight: 600;
  color: var(--text-primary);
}

.cell-sub {
  margin-top: 3px;
  font-size: 12px;
  color: var(--text-muted);
}

.seat-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 2px 10px;
  border-radius: var(--radius-xs);
  background-color: var(--brand-pine-soft);
  border: 1px solid var(--brand-pine-border);
  color: var(--brand-pine);
  font-weight: 700;
  font-size: 13px;
}

.price-col {
  font-weight: 700;
  color: var(--text-primary);
}

/* 实体登车票根 */
.boarding-pass {
  position: relative;
  border-radius: 16px;
  background-color: #FFFFFF;
  border: 1px solid var(--border-strong);
  box-shadow: var(--shadow-md);
  overflow: hidden;
}

.cancel-stripe-alert {
  padding: 10px 16px;
  font-size: 12.5px;
  color: #991B1B;
  background: repeating-linear-gradient(
    -45deg,
    #FEF2F2,
    #FEF2F2 8px,
    #FEE2E2 8px,
    #FEE2E2 16px
  );
  border-bottom: 1px solid #FCA5A5;
}

.bp-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 16px 20px;
  background: linear-gradient(135deg, #165B56 0%, #134E4A 60%, #0D3835 100%);
  color: #FFFFFF;
}

.bp-brand {
  display: flex;
  align-items: center;
  gap: 12px;
}

.bp-logo {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 5px 9px;
  border-radius: 8px;
  background-color: var(--accent-amber);
  color: #FFFFFF;
  font-size: 12.5px;
  font-weight: 700;
  letter-spacing: 0.06em;
}

.bp-meta {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}

.bp-title {
  font-size: 13px;
  font-weight: 600;
  color: rgba(255, 255, 255, 0.92);
}

.bp-order {
  font-size: 11.5px;
  color: rgba(204, 232, 228, 0.85);
  margin-top: 2px;
}

.bp-status-pill {
  padding: 3px 10px;
  border-radius: var(--radius-pill);
  font-size: 11.5px;
  font-weight: 600;
  background: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.28);
  white-space: nowrap;
}

.bp-body {
  padding: 20px 22px 16px;
}

.bp-route {
  display: grid;
  grid-template-columns: 1fr 1.2fr 1fr;
  align-items: center;
  gap: 10px;
  margin-bottom: 18px;
}

.bp-station {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.bp-station.right {
  text-align: right;
}

.bp-station small {
  font-size: 11px;
  color: var(--text-muted);
}

.bp-station strong {
  font-size: 18px;
  font-weight: 700;
  color: var(--text-primary);
}

.bp-track {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
}

.bp-dur {
  font-size: 11px;
  color: var(--text-muted);
}

.bp-depart-strip {
  display: grid;
  grid-template-columns: 1.1fr 1.1fr 0.8fr;
  gap: 12px;
  padding: 12px 16px;
  border-radius: var(--radius-md);
  background-color: var(--bg-subtle);
  border: 1px solid var(--border-color);
}

.strip-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.strip-item.right {
  text-align: right;
}

.strip-time {
  font-size: 24px;
  font-weight: 700;
  color: var(--brand-pine);
  line-height: 1.1;
}

.strip-val {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
  margin-top: 4px;
}

.strip-seat {
  font-size: 22px;
  font-weight: 700;
  color: var(--accent-amber);
  line-height: 1.1;
}

/* 撕票打孔线 */
.bp-tear {
  position: relative;
  display: flex;
  align-items: center;
  height: 22px;
  background-color: #FFFFFF;
}

.tear-line {
  width: 100%;
  border-top: 2px dashed var(--border-strong);
  margin: 0 18px;
}

.tear-hole {
  position: absolute;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background-color: #FFFFFF;
  border: 1px solid var(--border-strong);
  box-shadow: inset 0 2px 4px rgba(17, 34, 31, 0.08);
}

.tear-hole.left {
  left: -12px;
}

.tear-hole.right {
  right: -12px;
}

/* 副券与印章 */
.bp-stub {
  position: relative;
  padding: 14px 22px 20px;
}

.bp-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 12px 18px;
}

.v-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.v-label {
  font-size: 11.5px;
  color: var(--text-muted);
}

.v-val {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.bp-stamp {
  position: absolute;
  right: 22px;
  top: 12px;
  padding: 4px 10px;
  border: 2px solid currentColor;
  border-radius: 6px;
  font-size: 11.5px;
  font-weight: 800;
  letter-spacing: 0.08em;
  transform: rotate(-10deg);
  opacity: 0.72;
  pointer-events: none;
}

.bp-stamp.booked {
  color: var(--color-success);
}

.bp-stamp.pending {
  color: var(--accent-amber);
}

.bp-stamp.refunded {
  color: var(--color-neutral);
}

.bp-stamp.rejected {
  color: var(--color-danger);
}

.voucher-audit-box {
  margin-top: 14px;
  padding: 10px 12px;
  background-color: var(--bg-canvas);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-sm);
  font-size: 12.5px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.reviewer-tag {
  margin-left: 6px;
  color: var(--text-muted);
}

.bp-bottom {
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px dashed var(--border-color);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.barcode-wrap {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.barcode-svg {
  display: block;
  opacity: 0.85;
}

.barcode-tip {
  font-size: 10.5px;
  color: var(--text-muted);
}
</style>
