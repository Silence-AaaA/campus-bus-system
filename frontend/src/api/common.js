import http from './http'

export function getMeApi() {
  return http.get('/common/me')
}

export function getCommonRoutesApi() {
  return http.get('/common/routes')
}

export function getRouteStopsApi(routeId) {
  return http.get(`/common/routes/${routeId}/stops`)
}
