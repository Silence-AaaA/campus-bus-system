import http from './http'

// 线路管理
export function getAdminRoutesApi(params) {
  return http.get('/admin/routes', { params })
}
export function createRouteApi(data) {
  return http.post('/admin/routes', data)
}
export function updateRouteApi(id, data) {
  return http.put(`/admin/routes/${id}`, data)
}
export function updateRouteStatusApi(id, status) {
  return http.patch(`/admin/routes/${id}/status`, { status })
}
export function deleteRouteApi(id) {
  return http.delete(`/admin/routes/${id}`)
}

// 途经站点管理
export function createStopApi(routeId, data) {
  return http.post(`/admin/routes/${routeId}/stops`, data)
}
export function updateStopApi(routeId, stopId, data) {
  return http.put(`/admin/routes/${routeId}/stops/${stopId}`, data)
}
export function deleteStopApi(routeId, stopId) {
  return http.delete(`/admin/routes/${routeId}/stops/${stopId}`)
}

// 班次管理
export function getAdminSchedulesApi(params) {
  return http.get('/admin/schedules', { params })
}
export function createScheduleApi(data) {
  return http.post('/admin/schedules', data)
}
export function updateScheduleApi(id, data) {
  return http.put(`/admin/schedules/${id}`, data)
}
export function updateScheduleStatusApi(id, status) {
  return http.patch(`/admin/schedules/${id}/status`, { status })
}
export function deleteScheduleApi(id) {
  return http.delete(`/admin/schedules/${id}`)
}
export function getAdminSeatsApi(scheduleId) {
  return http.get(`/admin/schedules/${scheduleId}/seats`)
}

// 订单与退票审批
export function getAdminOrdersApi(params) {
  return http.get('/admin/orders', { params })
}
export function reviewRefundApi(orderId, data) {
  return http.post(`/admin/orders/${orderId}/refund-review`, data)
}

// 运营统计
export function getStatsSummaryApi(params) {
  return http.get('/admin/stats/summary', { params })
}
export function getStatsByScheduleApi(params) {
  return http.get('/admin/stats/by-schedule', { params })
}
export function getStatsByRouteApi(params) {
  return http.get('/admin/stats/by-route', { params })
}
