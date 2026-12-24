import axios from 'axios'
import { ElMessage } from 'element-plus'
import { clearTripSession } from '@/utils/tripSession'

const http = axios.create({
  baseURL: '/api',
  timeout: 15000
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('campus_bus_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    const payload = response.data
    if (payload && typeof payload.code === 'number') {
      if (payload.code === 200) {
        return payload.data
      }
      ElMessage.error(payload.message || '请求失败')
      return Promise.reject(new Error(payload.message || '请求失败'))
    }
    return payload
  },
  (error) => {
    const status = error.response?.status
    const serverMsg = error.response?.data?.message
    if (status === 401) {
      clearTripSession()
      localStorage.removeItem('campus_bus_token')
      localStorage.removeItem('campus_bus_user')
      const currentPath = window.location.pathname
      if (currentPath !== '/login') {
        ElMessage.error(serverMsg || '登录已过期，请重新登录')
        window.location.href = '/login'
      } else if (serverMsg) {
        ElMessage.error(serverMsg)
      }
    } else {
      ElMessage.error(serverMsg || '网络或服务异常，请稍后重试')
    }
    return Promise.reject(error)
  }
)

export default http
