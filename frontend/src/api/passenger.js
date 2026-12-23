import http from './http'

export function getPassengerSchedulesApi(params) {
  return http.get('/passenger/schedules', { params })
}

export async function getDailySchedules(departDate, routeId) {
  const schedules = []
  for (let pageNum = 1; ; pageNum++) {
    const { list, total } = await getPassengerSchedulesApi({ departDate, routeId, pageNum, pageSize: 100 })
    schedules.push(...list)
    if (!list.length || schedules.length >= total) return schedules
  }
}

export function getPassengerSeatsApi(scheduleId) {
  return http.get(`/passenger/schedules/${scheduleId}/seats`)
}

export function createOrderApi(data) {
  return http.post('/passenger/orders', data)
}

export function getPassengerOrdersApi(params) {
  return http.get('/passenger/orders', { params })
}

export function getPassengerOrderDetailApi(orderId) {
  return http.get(`/passenger/orders/${orderId}`)
}

export function applyRefundApi(orderId, data) {
  return http.post(`/passenger/orders/${orderId}/refund`, data)
}

export function updateProfileApi(data) {
  return http.put('/passenger/profile', data)
}

export function changePasswordApi(data) {
  return http.put('/passenger/password', data)
}

export function planAiTripApi(data) {
  return http.post('/passenger/ai/plan', data)
}
