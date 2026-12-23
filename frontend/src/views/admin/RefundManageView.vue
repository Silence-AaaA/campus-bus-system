<template>
  <div>
    <div class="page-header">
      <div class="page-title-group">
        <h2 class="page-title">订单与退票管理</h2>
        <p class="page-subtitle">订单查询与退票申请审批。</p>
      </div>
      <button
        type="button"
        class="pending-toggle-btn"
        :class="{ active: query.orderStatus === 'REFUND_PENDING' }"
        @click="togglePendingOnly"
      >
        <el-icon><Filter /></el-icon>
        <span>{{ query.orderStatus === 'REFUND_PENDING' ? '显示全部订单' : '仅看待审退票' }}</span>
      </button>
    </div>

    <div class="filter-bar">
      <el-select v-model="query.orderStatus" placeholder="全部状态" clearable style="width: 190px;">
        <el-option label="已订票" value="BOOKED" />
        <el-option label="退票待审" value="REFUND_PENDING" />
        <el-option label="已退票" value="REFUNDED" />
        <el-option label="退票已驳回" value="REFUND_REJECTED" />
      </el-select>
      <el-select v-model="query.routeId" placeholder="全部线路" clearable style="width: 210px;">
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
      <el-input
        v-model="query.keyword"
        placeholder="乘客姓名 / 学号工号"
        clearable
        style="width: 210px;"
        @keyup.enter="handleSearch"
      >
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="handleReset">重置</el-button>
    </div>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows">
        <el-table-column label="订单号" prop="orderNo" width="195">
          <template #default="{ row }">
            <span class="mono-num order-no">{{ row.orderNo }}</span>
          </template>
        </el-table-column>
        <el-table-column label="乘客" width="122">
          <template #default="{ row }">
            <strong class="passenger-name">{{ row.passengerName }}</strong>
            <div class="mono-num sub-txt">{{ row.studentNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="班次与座位" min-width="225">
          <template #default="{ row }">
            <div class="schedule-line">
              <strong>{{ row.routeName }}</strong>
              <span v-if="row.scheduleStatus === 'CANCELLED'" class="flat-badge danger" style="margin-left: 6px;">已取消</span>
            </div>
            <div class="mono-num sub-txt">
              {{ row.departDate }} {{ formatTime(row.departTime) }} · {{ row.busPlate }} ·
              <span class="seat-mini">{{ row.seatNo }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="成交票价" width="98" align="right">
          <template #default="{ row }">
            <span class="mono-num price-txt">{{ formatMoney(row.amount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="退票理由 / 审批意见" min-width="155">
          <template #default="{ row }">
            <div v-if="row.refundReason" class="reason-txt">理由：{{ row.refundReason }}</div>
            <div v-if="row.reviewRemark" class="sub-txt">意见：{{ row.reviewRemark }}</div>
            <span v-if="!row.refundReason && !row.reviewRemark" class="sub-txt">—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="165" align="center">
          <template #default="{ row }">
            <span class="flat-badge" :class="ORDER_STATUS_META[row.orderStatus]?.type || 'neutral'">
              {{ ORDER_STATUS_META[row.orderStatus]?.label || row.orderStatus }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="104" fixed="right" align="center">
          <template #default="{ row }">
            <el-button
              v-if="row.orderStatus === 'REFUND_PENDING'"
              type="primary"
              size="small"
              @click="openReviewDialog(row)"
            >
              审核退票
            </el-button>
            <span v-else class="sub-txt">—</span>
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

    <!-- 审核弹窗 -->
    <el-dialog v-model="reviewDialog.visible" title="退票申请审核" width="510px" destroy-on-close>
      <div v-if="reviewDialog.order" class="review-info">
        <div class="ri-row">
          <span class="ri-label">订单号</span>
          <strong class="mono-num">{{ reviewDialog.order.orderNo }}</strong>
        </div>
        <div class="ri-row">
          <span class="ri-label">乘客</span>
          <strong>{{ reviewDialog.order.passengerName }}（<span class="mono-num">{{ reviewDialog.order.studentNo }}</span>）</strong>
        </div>
        <div class="ri-row">
          <span class="ri-label">班次 / 座位</span>
          <span>
            {{ reviewDialog.order.routeName }} ·
            <span class="mono-num">{{ reviewDialog.order.departDate }} {{ formatTime(reviewDialog.order.departTime) }}</span> ·
            <span class="seat-mini mono-num">{{ reviewDialog.order.seatNo }}</span>
          </span>
        </div>
        <div class="ri-reason">
          <span class="ri-label">退票申请理由</span>
          <p class="ri-reason-text">{{ reviewDialog.order.refundReason }}</p>
        </div>
      </div>

      <el-form label-position="top" style="margin-top: 16px;">
        <el-form-item label="审批结论">
          <el-radio-group v-model="reviewDialog.action">
            <el-radio value="APPROVE">审核通过（释座 + 回补余票）</el-radio>
            <el-radio value="REJECT">驳回（终态，保持锁座可乘车）</el-radio>
          </el-radio-group>
        </el-form-item>

        <div v-if="reviewDialog.action === 'REJECT'" class="flat-alert warning" style="margin-bottom: 12px;">
          注意：驳回为不可逆终态，乘客仍可凭原座位正常乘车，请务必填写明确的驳回结论。
        </div>

        <el-form-item :label="reviewDialog.action === 'REJECT' ? '驳回意见（必填）' : '审批意见（选填）'">
          <el-input
            v-model="reviewDialog.remark"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            :placeholder="reviewDialog.action === 'REJECT' ? '请填写明确的驳回原因' : '可选填写审批备注'"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="reviewDialog.visible = false">取消</el-button>
        <el-button
          :type="reviewDialog.action === 'APPROVE' ? 'primary' : 'danger'"
          :loading="reviewDialog.submitting"
          @click="submitReview"
        >
          {{ reviewDialog.action === 'APPROVE' ? '确认通过' : '确认驳回' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Filter, Search } from '@element-plus/icons-vue'
import { getCommonRoutesApi } from '@/api/common'
import { getAdminOrdersApi, reviewRefundApi } from '@/api/admin'
import { formatMoney, formatTime, ORDER_STATUS_META } from '@/utils/format'

const emit = defineEmits(['reviewed'])
const loading = ref(false)
const routeOptions = ref([])
const rows = ref([])
const total = ref(0)

const route = useRoute()
const query = reactive({
  orderStatus: route.query.pending === '1' ? 'REFUND_PENDING' : '',
  routeId: null,
  departDate: /^\d{4}-\d{2}-\d{2}$/.test(route.query.date) ? route.query.date : '',
  keyword: '',
  pageNum: 1,
  pageSize: 10
})

const reviewDialog = reactive({
  visible: false,
  submitting: false,
  order: null,
  action: 'APPROVE',
  remark: ''
})

async function loadData() {
  loading.value = true
  try {
    const res = await getAdminOrdersApi({
      orderStatus: query.orderStatus || undefined,
      routeId: query.routeId || undefined,
      departDate: query.departDate || undefined,
      keyword: query.keyword.trim() || undefined,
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
  query.keyword = ''
  query.pageNum = 1
  loadData()
}

function togglePendingOnly() {
  query.orderStatus = query.orderStatus === 'REFUND_PENDING' ? '' : 'REFUND_PENDING'
  query.pageNum = 1
  loadData()
}

function openReviewDialog(row) {
  reviewDialog.order = row
  reviewDialog.action = 'APPROVE'
  reviewDialog.remark = ''
  reviewDialog.visible = true
}

async function submitReview() {
  if (!reviewDialog.order) return
  const remark = reviewDialog.remark.trim()
  if (reviewDialog.action === 'REJECT' && !remark) {
    ElMessage.warning('驳回为终态操作，请填写明确的驳回意见')
    return
  }
  reviewDialog.submitting = true
  try {
    await reviewRefundApi(reviewDialog.order.id, {
      action: reviewDialog.action,
      reviewRemark: remark
    })
    ElMessage.success(reviewDialog.action === 'APPROVE' ? '已审核通过，座位已释放并回补余票' : '已驳回退票申请')
    reviewDialog.visible = false
    emit('reviewed')
    await loadData()
  } finally {
    reviewDialog.submitting = false
  }
}

onMounted(async () => {
  const [routes] = await Promise.all([getCommonRoutesApi(), loadData()])
  routeOptions.value = routes || []
})
</script>

<style scoped>
.pending-toggle-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 36px;
  padding: 0 16px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--accent-amber-border);
  background-color: var(--accent-amber-soft);
  color: var(--accent-amber-text);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 0.18s ease, color 0.18s ease, box-shadow 0.18s ease, transform 0.18s ease;
}

.pending-toggle-btn:hover {
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(232, 93, 4, 0.18);
}

.pending-toggle-btn.active {
  background-color: var(--accent-amber);
  border-color: var(--accent-amber);
  color: #FFFFFF;
  box-shadow: 0 4px 14px rgba(232, 93, 4, 0.3);
}

.order-no {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-secondary);
}

.passenger-name {
  color: var(--text-primary);
}

.schedule-line {
  display: flex;
  align-items: center;
}

.sub-txt {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-muted);
}

.reason-txt {
  font-size: 12.5px;
  color: var(--text-primary);
  font-weight: 500;
}

.seat-mini {
  display: inline-block;
  padding: 0 6px;
  border-radius: 4px;
  background-color: var(--brand-blue-soft);
  color: var(--brand-blue);
  font-weight: 700;
}

.price-txt {
  font-weight: 700;
  color: var(--text-primary);
}

.review-info {
  padding: 14px 16px;
  background-color: var(--bg-subtle);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  font-size: 13px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ri-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.ri-label {
  font-size: 12px;
  color: var(--text-muted);
  flex-shrink: 0;
}

.ri-reason {
  margin-top: 4px;
  padding-top: 8px;
  border-top: 1px dashed var(--border-strong);
}

.ri-reason-text {
  margin: 4px 0 0;
  padding: 8px 10px;
  border-radius: var(--radius-sm);
  background-color: #FFFFFF;
  border: 1px solid var(--border-color);
  color: var(--text-primary);
  font-weight: 500;
}
</style>
