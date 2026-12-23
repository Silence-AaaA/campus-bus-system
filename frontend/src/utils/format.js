export function formatTime(timeStr) {
  if (!timeStr) return '--:--'
  return String(timeStr).slice(0, 5)
}

export function formatMoney(val) {
  const num = Number(val ?? 0)
  return `¥${num.toFixed(2)}`
}

/**
 * 基于发车日期 + 发车时刻 + arrive_offset_min 计算预计到站时刻（正确处理跨午夜）
 */
export function calcEtaText(departDate, departTime, offsetMin) {
  if (!departDate || !departTime) {
    return offsetMin === 0 ? '发车点 (+0 分钟)' : `+${offsetMin} 分钟`
  }
  const [y, m, d] = String(departDate).split('-').map(Number)
  const [hh, mm] = String(departTime).slice(0, 5).split(':').map(Number)
  if (!y || !m || !d || Number.isNaN(hh) || Number.isNaN(mm)) {
    return `+${offsetMin} 分钟`
  }
  const base = new Date(y, m - 1, d, hh, mm, 0)
  const target = new Date(base.getTime() + Number(offsetMin || 0) * 60000)
  const pad = (n) => String(n).padStart(2, '0')
  const tStr = `${pad(target.getHours())}:${pad(target.getMinutes())}`
  const baseDay = new Date(y, m - 1, d).getTime()
  const targetDay = new Date(target.getFullYear(), target.getMonth(), target.getDate()).getTime()
  const dayDiff = Math.round((targetDay - baseDay) / 86400000)
  if (dayDiff > 0) {
    return `次日 ${tStr} (+${offsetMin}m)`
  }
  return `${tStr} (+${offsetMin}m)`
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
  START: { label: '起点', className: 'start', color: '#15803D' },
  WAYPOINT: { label: '途经', className: 'waypoint', color: '#0F766E' },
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
