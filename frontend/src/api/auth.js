import http from './http'

export function loginApi(data) {
  return http.post('/auth/login', data)
}

export function sendEmailCodeApi(data) {
  return http.post('/auth/email-code', data)
}

export function registerApi(data) {
  return http.post('/auth/register', data)
}
