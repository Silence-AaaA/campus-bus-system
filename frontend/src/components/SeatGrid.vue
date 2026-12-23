<template>
  <div class="seat-grid-wrap">
    <div class="seat-legend">
      <div class="legend-items">
        <span class="legend-chip"><i class="chip-seat available"></i>可选</span>
        <span v-if="mode === 'passenger'" class="legend-chip"><i class="chip-seat selected"></i>已选</span>
        <span class="legend-chip"><i class="chip-seat locked"></i>已锁定/已售</span>
      </div>
      <span class="legend-note">2+2 车厢 · A/D 靠窗</span>
    </div>

    <div class="cabin-frame">
      <!-- 车头挡风玻璃轮廓 -->
      <div class="bus-windshield">
        <div class="windshield-glass">
          <span class="front-label">车头行驶方向</span>
        </div>
      </div>

      <!-- 驾驶舱 + 前门指示 -->
      <div class="cockpit-bar">
        <div class="driver-seat">
          <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
            <circle cx="12" cy="12" r="8" />
            <circle cx="12" cy="12" r="2" />
            <line x1="12" y1="4" x2="12" y2="10" />
            <line x1="5.2" y1="16" x2="10.2" y2="13" />
            <line x1="18.8" y1="16" x2="13.8" y2="13" />
          </svg>
          <span>驾驶位</span>
        </div>
        <div class="door-tag">
          <span>前门上车</span>
          <i class="door-notch"></i>
        </div>
      </div>

      <!-- 列标题：明确靠窗与过道 -->
      <div class="col-header-row">
        <span class="row-num-cell"></span>
        <div class="col-label">
          <strong>A</strong>
          <small>窗</small>
        </div>
        <div class="col-label">
          <strong>B</strong>
          <small>道</small>
        </div>
        <span class="aisle-label">过道</span>
        <div class="col-label">
          <strong>C</strong>
          <small>道</small>
        </div>
        <div class="col-label">
          <strong>D</strong>
          <small>窗</small>
        </div>
      </div>

      <!-- 座位行 -->
      <div class="seats-body">
        <div v-for="row in groupedRows" :key="row.rowNo" class="seat-row">
          <span class="row-num-cell mono-num">{{ String(row.rowNo).padStart(2, '0') }}</span>

          <button
            v-for="col in ['A', 'B']"
            :key="col"
            type="button"
            class="seat-btn mono-num"
            :class="seatClass(row.map[col])"
            :disabled="isDisabled(row.map[col])"
            @click="handleSeatClick(row.map[col])"
          >
            <span class="seat-headrest"></span>
            <span class="seat-code">{{ row.map[col]?.seatNo || '-' }}</span>
          </button>

          <span class="aisle-cell" aria-hidden="true"></span>

          <button
            v-for="col in ['C', 'D']"
            :key="col"
            type="button"
            class="seat-btn mono-num"
            :class="seatClass(row.map[col])"
            :disabled="isDisabled(row.map[col])"
            @click="handleSeatClick(row.map[col])"
          >
            <span class="seat-headrest"></span>
            <span class="seat-code">{{ row.map[col]?.seatNo || '-' }}</span>
          </button>
        </div>
      </div>

      <!-- 车尾收口 -->
      <div class="bus-rear">
        <span class="rear-label">车尾</span>
      </div>
    </div>

    <!-- 管理端点击座位详情卡 -->
    <div v-if="mode === 'admin' && activeSeat" class="admin-seat-detail">
      <div class="detail-head">
        <div class="detail-seat-title">
          <span class="detail-seat-pill mono-num">{{ activeSeat.seatNo }}</span>
          <span>座位占用详情</span>
        </div>
        <span class="flat-badge" :class="activeSeat.seatStatus === 'LOCKED' ? 'warning' : 'success'">
          {{ activeSeat.seatStatus === 'LOCKED' ? '已锁定' : '空闲可选' }}
        </span>
      </div>
      <div v-if="activeSeat.seatStatus === 'LOCKED'" class="detail-grid">
        <div class="detail-item">
          <span class="d-label">乘客姓名</span>
          <strong class="d-val">{{ activeSeat.passengerName || '-' }}</strong>
        </div>
        <div class="detail-item">
          <span class="d-label">学号 / 工号</span>
          <strong class="d-val mono-num">{{ activeSeat.studentNo || '-' }}</strong>
        </div>
        <div class="detail-item">
          <span class="d-label">联系电话</span>
          <strong class="d-val mono-num">{{ activeSeat.phone || '-' }}</strong>
        </div>
        <div class="detail-item">
          <span class="d-label">订单状态</span>
          <strong class="d-val">{{ orderStatusLabel(activeSeat.orderStatus) }}</strong>
        </div>
        <div class="detail-item span-2">
          <span class="d-label">关联订单号</span>
          <strong class="d-val mono-num">{{ activeSeat.orderNo || '-' }}</strong>
        </div>
      </div>
      <div v-else class="d-empty">当前座位为空闲状态，暂无有效订票记录。</div>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { ORDER_STATUS_META } from '@/utils/format'

const props = defineProps({
  seats: { type: Array, default: () => [] },
  mode: { type: String, default: 'passenger' }, // 'passenger' | 'admin'
  modelValue: { type: [Number, String, null], default: null }
})

const emit = defineEmits(['update:modelValue'])
const activeSeat = ref(null)

watch(
  () => props.seats,
  () => {
    activeSeat.value = null
  }
)

const groupedRows = computed(() => {
  const byRow = new Map()
  for (const seat of props.seats) {
    if (!byRow.has(seat.seatRow)) {
      byRow.set(seat.seatRow, { rowNo: seat.seatRow, map: {} })
    }
    byRow.get(seat.seatRow).map[seat.seatCol] = seat
  }
  return Array.from(byRow.values()).sort((a, b) => a.rowNo - b.rowNo)
})

function isDisabled(seat) {
  if (!seat) return true
  if (props.mode === 'passenger') {
    return seat.seatStatus !== 'AVAILABLE'
  }
  return false
}

function seatClass(seat) {
  if (!seat) return 'missing'
  if (props.mode === 'passenger' && props.modelValue === seat.id) {
    return 'selected'
  }
  if (props.mode === 'admin' && activeSeat.value?.id === seat.id) {
    return seat.seatStatus === 'LOCKED' ? 'locked focused' : 'available focused'
  }
  return seat.seatStatus === 'LOCKED' ? 'locked' : 'available'
}

function handleSeatClick(seat) {
  if (!seat) return
  if (props.mode === 'passenger') {
    if (seat.seatStatus !== 'AVAILABLE') return
    emit('update:modelValue', props.modelValue === seat.id ? null : seat.id)
    return
  }
  activeSeat.value = seat
}

function orderStatusLabel(status) {
  return ORDER_STATUS_META[status]?.label || status || '-'
}
</script>

<style scoped>
.seat-grid-wrap {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.seat-legend {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 9px 14px;
  border-radius: var(--radius-sm);
  background-color: var(--bg-subtle);
  border: 1px solid var(--border-color);
  font-size: 12px;
  color: var(--text-secondary);
}

.legend-items {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px;
}

.legend-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-weight: 500;
}

.chip-seat {
  position: relative;
  display: inline-block;
  width: 16px;
  height: 16px;
  border-radius: 5px 5px 3px 3px;
  border: 1.5px solid transparent;
}

.chip-seat::before {
  content: '';
  position: absolute;
  top: 0;
  left: 2px;
  right: 2px;
  height: 4px;
  border-radius: 0 0 2px 2px;
}

.chip-seat.available {
  background-color: var(--seat-available-bg);
  border-color: var(--seat-available-border);
}

.chip-seat.available::before {
  background-color: var(--seat-available-head);
}

.chip-seat.selected {
  background-color: var(--seat-selected-bg);
  border-color: var(--seat-selected-border);
}

.chip-seat.selected::before {
  background-color: var(--seat-selected-head);
}

.chip-seat.locked {
  background: repeating-linear-gradient(
    -45deg,
    #edf1f7,
    #edf1f7 3px,
    #dee5f1 3px,
    #dee5f1 6px
  );
  border-color: var(--seat-locked-border);
}

.legend-note {
  color: var(--text-muted);
  font-weight: 500;
}

/* 大巴车厢轮廓 */
.cabin-frame {
  position: relative;
  max-width: 460px;
  width: 100%;
  margin: 0 auto;
  padding: 0 18px 16px;
  border-radius: 36px 36px 20px 20px;
  border: 2px solid var(--border-strong);
  background: linear-gradient(180deg, #f6f9ff 0%, #FFFFFF 18%, #f8faff 100%);
  box-shadow: inset 0 2px 8px rgba(19, 32, 58, 0.04), var(--shadow-sm);
}

.bus-windshield {
  padding: 12px 14px 10px;
}

.windshield-glass {
  height: 30px;
  border-radius: 22px 22px 8px 8px;
  background: linear-gradient(180deg, #e0eaff 0%, #eff5ff 100%);
  border: 1px solid var(--brand-blue-border);
  display: flex;
  align-items: center;
  justify-content: center;
}

.front-label {
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.14em;
  color: var(--brand-blue);
}

.cockpit-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 8px 12px;
  margin-bottom: 10px;
  border-bottom: 1px dashed var(--border-strong);
}

.driver-seat {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: var(--radius-xs);
  background-color: var(--bg-subtle);
  border: 1px solid var(--border-color);
  color: var(--brand-blue);
  font-size: 12px;
  font-weight: 600;
}

.door-tag {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  font-weight: 600;
  color: var(--accent-amber-text);
  background-color: var(--accent-amber-soft);
  border: 1px solid var(--accent-amber-border);
  padding: 3px 9px;
  border-radius: var(--radius-pill);
}

.door-notch {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background-color: var(--accent-amber);
}

.col-header-row,
.seat-row {
  display: grid;
  grid-template-columns: 28px 1fr 1fr 44px 1fr 1fr;
  gap: 8px;
  align-items: center;
}

.col-header-row {
  margin-bottom: 8px;
}

.col-label {
  display: flex;
  align-items: baseline;
  justify-content: center;
  gap: 3px;
  font-size: 12px;
  color: var(--text-secondary);
}

.col-label small {
  font-size: 10px;
  color: var(--text-muted);
}

.aisle-label {
  text-align: center;
  font-size: 11px;
  color: var(--text-muted);
}

.seats-body {
  display: flex;
  flex-direction: column;
  gap: 9px;
  max-height: 360px;
  overflow-y: auto;
  padding: 4px 2px;
}

.row-num-cell {
  text-align: center;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text-muted);
}

.aisle-cell {
  position: relative;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}

.aisle-cell::before {
  content: '';
  width: 1px;
  height: 22px;
  background: repeating-linear-gradient(
    to bottom,
    var(--border-strong) 0,
    var(--border-strong) 4px,
    transparent 4px,
    transparent 8px
  );
}

/* 座椅造型 */
.seat-btn {
  position: relative;
  height: 44px;
  padding: 6px 2px 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  border-radius: 10px 10px 6px 6px;
  border: 1.5px solid transparent;
  font-size: 12.5px;
  font-weight: 700;
  cursor: pointer;
  overflow: hidden;
  transition: transform 0.18s var(--ease-spring), box-shadow 0.18s ease, background-color 0.18s ease, border-color 0.18s ease;
}

.seat-headrest {
  position: absolute;
  top: 0;
  left: 8px;
  right: 8px;
  height: 6px;
  border-radius: 0 0 5px 5px;
  transition: background-color 0.18s ease;
}

.seat-code {
  position: relative;
  z-index: 1;
}

.seat-btn.available {
  background-color: var(--seat-available-bg);
  border-color: var(--seat-available-border);
  color: var(--seat-available-text);
  box-shadow: 0 2px 0 #cddcf6;
}

.seat-btn.available .seat-headrest {
  background-color: var(--seat-available-head);
}

.seat-btn.available:hover {
  transform: translateY(-2px);
  border-color: var(--brand-blue);
  background-color: var(--brand-blue-soft);
  box-shadow: 0 4px 10px rgba(33, 94, 245, 0.16);
}

.seat-btn.selected {
  background-color: var(--seat-selected-bg);
  border-color: var(--seat-selected-border);
  color: var(--seat-selected-text);
  box-shadow: 0 4px 12px rgba(33, 94, 245, 0.34);
  animation: seat-pop 0.24s var(--ease-spring);
}

.seat-btn.selected .seat-headrest {
  background-color: var(--seat-selected-head);
}

.seat-btn.locked {
  background: repeating-linear-gradient(
    -45deg,
    #eff3fa,
    #eff3fa 4px,
    #e2e8f4 4px,
    #e2e8f4 8px
  );
  border-color: var(--seat-locked-border);
  color: var(--seat-locked-text);
}

.seat-btn.locked .seat-headrest {
  background-color: var(--seat-locked-head);
}

.seat-btn.locked:disabled {
  cursor: not-allowed;
}

.seat-btn.focused {
  outline: 2.5px solid var(--accent-amber);
  outline-offset: 2px;
}

.bus-rear {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed var(--border-color);
  text-align: center;
}

.rear-label {
  font-size: 11px;
  color: var(--text-muted);
  letter-spacing: 0.2em;
}

/* 管理端座位详情卡 */
.admin-seat-detail {
  padding: 14px 18px;
  border-radius: var(--radius-md);
  background-color: var(--bg-subtle);
  border: 1px solid var(--border-color);
}

.detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.detail-seat-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text-primary);
}

.detail-seat-pill {
  padding: 2px 9px;
  border-radius: var(--radius-xs);
  background-color: var(--brand-blue);
  color: #FFFFFF;
  font-size: 13px;
  font-weight: 700;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px 16px;
}

.detail-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.detail-item.span-2 {
  grid-column: span 2;
}

.d-label {
  font-size: 11.5px;
  color: var(--text-muted);
}

.d-val {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.d-empty {
  font-size: 13px;
  color: var(--text-muted);
}

@keyframes seat-pop {
  0% {
    transform: scale(0.92);
  }
  60% {
    transform: scale(1.06);
  }
  100% {
    transform: scale(1);
  }
}
</style>
