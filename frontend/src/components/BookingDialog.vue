<template>
  <el-dialog v-model="visible" title="选座订票" width="550px" top="5vh" destroy-on-close
    :close-on-click-modal="false" :show-close="!submitting" :close-on-press-escape="!submitting">
    <template v-if="trip">
      <div class="summary">
        <strong>{{ trip.routeCode }}　{{ trip.originStopName }} → {{ trip.destStopName }}</strong>
        <div>{{ trip.departDate }}　{{ stopTime(trip, trip.originOffsetMin) }} 上车　·　{{ trip.busPlate }}</div>
      </div>
      <p v-if="loading" class="state-loading-box">正在加载实时座位…</p>
      <el-empty v-else-if="!seats.length" description="暂无座位信息">
        <el-button @click="loadSeats()">重新加载</el-button>
      </el-empty>
      <SeatGrid v-else v-model="selectedId" :seats="seats" mode="passenger" />
    </template>
    <template #footer>
      <div class="actions">
        <span>{{ selected ? `已选 ${selected.seatNo} · ` : '' }}{{ Number(trip.price) ? formatMoney(trip.price) : '免费' }}</span>
        <el-button :disabled="submitting" @click="visible = false">取消</el-button>
        <el-button type="primary" :disabled="!selected" :loading="submitting" @click="confirm">确认订票</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { createOrderApi, getPassengerSeatsApi } from '@/api/passenger'
import { formatMoney, stopTime } from '@/utils/format'
import SeatGrid from './SeatGrid.vue'

const emit = defineEmits(['booked', 'refresh'])
const router = useRouter()
const visible = ref(false)
const trip = ref(null)
const loading = ref(false)
const submitting = ref(false)
const seats = ref([])
const selectedId = ref(null)
const selected = computed(() => seats.value.find(seat => seat.id === selectedId.value && seat.seatStatus === 'AVAILABLE'))
let request = 0

async function loadSeats(preferredId) {
  const current = ++request
  selectedId.value = null
  seats.value = []
  loading.value = true
  const data = await getPassengerSeatsApi(trip.value.scheduleId).catch(() => [])
  if (request !== current) return
  loading.value = false
  seats.value = data || []
  if (preferredId && seats.value.length) {
    selectedId.value = preferredId
    if (!selected.value) {
      selectedId.value = null
      ElMessage.info('推荐座位已不可选，请重新选择')
    }
  }
}

function open(leg) {
  if (leg.alreadyBooked) return router.push('/passenger/orders')
  if (!leg.canBook || submitting.value) return
  trip.value = leg
  visible.value = true
  loadSeats(leg.recommendedSeat?.id)
}

async function confirm() {
  if (submitting.value || !selected.value) return
  submitting.value = true
  const scheduleId = trip.value.scheduleId
  try {
    const order = await createOrderApi({ scheduleId, seatId: selected.value.id })
    visible.value = false
    emit('booked', scheduleId)
    ElMessageBox.confirm(`座位 ${order.seatNo}，票价 ${formatMoney(order.amount)}。订单号：${order.orderNo}`, '订票成功', {
      confirmButtonText: '查看乘车凭证', cancelButtonText: '继续浏览', type: 'success'
    }).then(() => router.push('/passenger/orders')).catch(() => {})
  } catch {
    emit('refresh')
    await loadSeats()
  } finally {
    submitting.value = false
  }
}

defineExpose({ open })
</script>

<style scoped>
.summary { padding: 14px 18px; border-radius: 12px; background: var(--brand-primary-soft); margin-bottom: 14px; }
.summary div { margin-top: 4px; font-size: 13px; color: var(--text-secondary); }
.actions { display: flex; align-items: center; }
.actions span { margin-right: auto; color: var(--brand-primary); font-weight: 600; }
</style>
