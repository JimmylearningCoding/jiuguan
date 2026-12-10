import axios, { type AxiosInstance, type AxiosRequestConfig } from 'axios'

export interface ApiResult<T> {
  code: number
  message: string
  data: T
  requestId?: string
}

type ApiClient = Omit<AxiosInstance, 'get' | 'post' | 'put' | 'patch' | 'delete'> & {
  get<T = unknown>(url: string, config?: AxiosRequestConfig): Promise<T>
  post<T = unknown>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T>
  put<T = unknown>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T>
  patch<T = unknown>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T>
  delete<T = unknown>(url: string, config?: AxiosRequestConfig): Promise<T>
}

export const http: ApiClient = axios.create({
  baseURL: '/api',
  timeout: 30_000,
  withCredentials: true
}) as unknown as ApiClient

http.interceptors.request.use((config) => {
  const token = sessionStorage.getItem('somtop.accessToken')
  if (token) config.headers.Authorization = `Bearer ${token}`
  config.headers['X-Request-Id'] = crypto.randomUUID()
  const storeId = sessionStorage.getItem('somtop.storeId')
  if (storeId) config.headers['X-Store-Id'] = storeId
  return config
})

http.interceptors.response.use(
  (response) => response.data,
  (error) => {
    const data = error?.response?.data
    const message = data?.message || (error?.response?.status === 401 ? '登录已失效，请重新登录' : error?.message) || '请求失败'
    const normalized: any = new Error(message)
    normalized.response = error?.response
    normalized.status = error?.response?.status
    normalized.code = data?.code
    return Promise.reject(normalized)
  }
)

export async function login(username: string, password: string, platform = false, tenantCode = 'somtop', terminal = 'admin') {
  const url = platform ? '/platform/v1/auth/login' : '/v1/auth/login'
  const body = platform ? { username, password, mfaCode: '123456' } : { username, password, tenantCode, terminal }
  const res = await http.post<ApiResult<{ accessToken: string; expiresIn: number; user?: { storeId?: number } }>>(url, body)
  if (res.code !== 0) throw new Error(res.message)
  sessionStorage.setItem('somtop.accessToken', res.data.accessToken)
  if (res.data.user?.storeId) sessionStorage.setItem('somtop.storeId', String(res.data.user.storeId))
  else sessionStorage.removeItem('somtop.storeId')
  return res.data
}

export async function switchStore(storeId: number) {
  const res = await http.post<ApiResult<{ accessToken: string; expiresIn: number; user?: { storeId?: number } }>>('/v1/auth/switch-store', { storeId })
  if (res.code !== 0) throw new Error(res.message)
  sessionStorage.setItem('somtop.accessToken', res.data.accessToken)
  sessionStorage.setItem('somtop.storeId', String(storeId))
  return res.data
}

export async function me(platform = false) {
  const res = await http.get<ApiResult<unknown>>(platform ? '/platform/v1/auth/me' : '/v1/auth/me')
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}

export async function logout(platform = false) {
  try {
    await http.post(platform ? '/platform/v1/auth/logout' : '/v1/auth/logout', {})
  } finally {
    sessionStorage.removeItem('somtop.accessToken')
    sessionStorage.removeItem('somtop.storeId')
  }
}


export async function customerSms(storeId: number, phone: string) {
  const res = await http.post<ApiResult<{ sent: boolean; debugCode?: string }>>('/v1/customer/auth/sms', { storeId, phone })
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}

export async function customerLogin(storeId: number, phone: string, code: string) {
  const res = await http.post<ApiResult<{ accessToken: string; expiresIn: number; customer: unknown }>>('/v1/customer/auth/login', { storeId, phone, code })
  if (res.code !== 0) throw new Error(res.message)
  sessionStorage.setItem('somtop.accessToken', res.data.accessToken)
  sessionStorage.setItem('somtop.storeId', String(storeId))
  return res.data
}

export async function customerStores(storeId?: number) {
  const query = storeId ? `?storeId=${encodeURIComponent(storeId)}` : ''
  const res = await http.get<ApiResult<Array<{ id: number; name: string; address?: string; status: number }>>>(`/v1/customer/stores${query}`)
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}

export async function customerSwitchStore(storeId: number) {
  const res = await http.post<ApiResult<{ accessToken: string; expiresIn: number; customer: unknown }>>('/v1/customer/auth/switch-store', { storeId })
  if (res.code !== 0) throw new Error(res.message)
  sessionStorage.setItem('somtop.accessToken', res.data.accessToken)
  sessionStorage.setItem('somtop.storeId', String(storeId))
  return res.data
}

export async function customerMe() {
  const res = await http.get<ApiResult<unknown>>('/v1/customer/me')
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}

export async function customerLogout() {
  try { await http.post('/v1/customer/auth/logout', {}) } catch { /* ignore */ }
  sessionStorage.removeItem('somtop.accessToken')
  sessionStorage.removeItem('somtop.storeId')
}
