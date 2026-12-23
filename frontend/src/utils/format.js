export function formatTime(timeStr) {
  if (!timeStr) return '--:--'
  return String(timeStr).slice(0, 5)
}

export function formatMoney(val) {
  const num = Number(val ?? 0)
  return `¥${num.toFixed(2)}`
}

export function today() {
  const date = new Date()
  return [date.getFullYear(), date.getMonth() + 1, date.getDate()]
    .map(part => String(part).padStart(2, '0')).join('-')
}

export function stopMinutes(trip, offset = 0) {
  const [hours, minutes] = trip.departTime.split(':').map(Number)
  return hours * 60 + minutes + Number(offset)
}

export function stopTime(trip, offset = 0) {
  if (!trip.departTime) return '--:--'
  const minutes = stopMinutes(trip, offset)
  const day = minutes < 0 ? '前日 ' : minutes >= 1440 ? '次日 ' : ''
  const clock = (minutes + 1440) % 1440
  const pad = part => String(part).padStart(2, '0')
  return `${day}${pad(Math.floor(clock / 60))}:${pad(clock % 60)}`
}

export function bookingLabel(trip) {
  if (trip.alreadyBooked) return '查看行程'
  if (trip.isCutoff) return '已截止'
  if (!trip.remainingSeats) return '已售罄'
  return trip.canBook ? '选座订票' : '不可订'
}

/**
 * 基于发车日期 + 发车时刻 + arrive_offset_min 计算预计到站时刻（正确处理跨午夜）
 */
export function calcEtaText(departDate, departTime, offsetMin) {
  if (!departDate || !departTime) {
    return offsetMin === 0 ? '发车点 (+0 分钟)' : `+${offsetMin} 分钟`
  }
  return `${stopTime({ departTime }, offsetMin)} (+${offsetMin}m)`
}

export const ORDER_STATUS_META = {
  BOOKED: { label: '已订票', type: 'success' },
  REFUND_PENDING: { label: '退票待审', type: 'warning' },
  REFUNDED: { label: '已退票', type: 'neutral' },
  REFUND_REJECTED: { label: '退票已驳回（仍可乘车）', type: 'danger' }
}

export const SCHEDULE_STATUS_META = {
  OPEN: { label: '在售', type: 'success' },
  CLOSED: { label: '停售', type: 'warning' },
  CANCELLED: { label: '已取消', type: 'danger' }
}

export const STOP_TYPE_META = {
  START: { label: '起点', className: 'start', color: '#205bd8' },
  WAYPOINT: { label: '途经', className: 'waypoint', color: '#385baf' },
  END: { label: '终点', className: 'end', color: '#B91C1C' }
}

export const GENDER_MAP = {
  0: '保密',
  1: '男',
  2: '女'
}

export const IDENTITY_MAP = {
  STUDENT: '学生',
  STAFF: '教职工'
}
