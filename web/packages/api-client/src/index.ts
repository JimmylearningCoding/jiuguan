import axios, { type AxiosInstance, type AxiosRequestConfig } from 'axios'

// crypto.randomUUID is unavailable on some browsers when the H5 is opened over a LAN HTTP address.
export function newUuid(): string {
  const source = globalThis.crypto
  if (typeof source?.randomUUID === 'function') return source.randomUUID()
  const bytes = new Uint8Array(16)
  if (typeof source?.getRandomValues === 'function') source.getRandomValues(bytes)
  else for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256)
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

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
  config.headers['X-Request-Id'] = newUuid()
  const storeId = sessionStorage.getItem('somtop.storeId')
  if (storeId) config.headers['X-Store-Id'] = storeId
  return config
})

const refreshClient = axios.create({ baseURL: '/api', timeout: 15_000, withCredentials: true })
let refreshPromise: Promise<string> | null = null

function isAuthRequest(url: string) {
  return /\/auth\/(login|password-login|password|register|sms|refresh|logout|switch-store)/.test(url)
}

function refreshAccessToken(url: string) {
  if (refreshPromise) return refreshPromise
  const customer = url.includes('/customer/')
  const endpoint = customer ? '/v1/customer/auth/refresh' : '/v1/auth/refresh'
  refreshPromise = refreshClient.post<ApiResult<{ accessToken: string; user?: { storeId?: number } }>>(endpoint, {})
    .then((response) => {
      const result = response.data
      if (result.code !== 0 || !result.data?.accessToken) throw new Error(result.message || '登录已失效，请重新登录')
      sessionStorage.setItem('somtop.accessToken', result.data.accessToken)
      if (result.data.user?.storeId) sessionStorage.setItem('somtop.storeId', String(result.data.user.storeId))
      return result.data.accessToken
    })
    .finally(() => { refreshPromise = null })
  return refreshPromise
}

http.interceptors.response.use(
  (response) => response.data,
  async (error) => {
    const status = error?.response?.status
    const original: any = error?.config || {}
    const url = String(original.url || '')
    if (status === 401 && !original._retry && !isAuthRequest(url) && !url.includes('/platform/') && sessionStorage.getItem('somtop.accessToken')) {
      original._retry = true
      try {
        const token = await refreshAccessToken(url)
        original.headers = { ...(original.headers || {}), Authorization: `Bearer ${token}` }
        return (http as any)(original)
      } catch {
        sessionStorage.removeItem('somtop.accessToken')
        sessionStorage.removeItem('somtop.storeId')
      }
    }
    const data = error?.response?.data
    const message = data?.message || (status === 401 ? '登录已失效，请重新登录' : error?.message) || '请求失败'
    const normalized: any = new Error(message)
    normalized.response = error?.response
    normalized.status = status
    normalized.code = data?.code
    return Promise.reject(normalized)
  }
)

export async function login(username: string, password: string, platform = false, tenantCode = 'somtop', terminal = 'admin') {
  const url = platform ? '/platform/v1/auth/login' : '/v1/auth/login'
  const body = platform ? { username, password } : { username, password, tenantCode, terminal }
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


export async function customerPasswordLogin(storeId: number, phone: string, password: string) {
  const res = await http.post<ApiResult<{ accessToken: string; expiresIn: number; customer: unknown }>>('/v1/customer/auth/password-login', { storeId, phone, password })
  if (res.code !== 0) throw new Error(res.message)
  sessionStorage.setItem('somtop.accessToken', res.data.accessToken)
  return res.data
}

export async function customerPasswordRegister(storeId: number, phone: string, password: string, captchaId: string, captchaCode: string, agreedToTerms: boolean) {
  const res = await http.post<ApiResult<{ accessToken: string; expiresIn: number; customer: unknown }>>('/v1/customer/auth/password-register', { storeId, phone, password, captchaId, captchaCode, agreedToTerms })
  if (res.code !== 0) throw new Error(res.message)
  sessionStorage.setItem('somtop.accessToken', res.data.accessToken)
  return res.data
}

export async function customerSetPassword(password: string) {
  const res = await http.post<ApiResult<{ passwordSet: boolean }>>('/v1/customer/auth/password', { password })
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}

export async function customerCaptcha(storeId: number, phone: string) {
  const res = await http.post<ApiResult<{ id: string; image: string }>>('/v1/customer/auth/sms/captcha', { storeId, phone })
  if (res.code !== 0 || !res.data) throw new Error(res.message || '图形验证码加载失败')
  return res.data
}

export async function customerSms(storeId: number, phone: string, captchaId: string, captchaCode: string, confirmation = false) {
  const res = await http.post<ApiResult<{ sent: boolean; debugCode?: string }>>(confirmation ? '/v1/customer/me/phone/sms' : '/v1/customer/auth/sms', { storeId, phone, captchaId, captchaCode })
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}

export async function customerLogin(storeId: number, phone: string, code: string) {
  const res = await http.post<ApiResult<{ accessToken?: string; expiresIn?: number; customer?: unknown; registrationRequired?: boolean; registrationToken?: string }>>('/v1/customer/auth/login', { storeId, phone, code })
  if (res.code !== 0) throw new Error(res.message)
  if (res.data.accessToken) {
    sessionStorage.setItem('somtop.accessToken', res.data.accessToken)
    sessionStorage.setItem('somtop.storeId', String(storeId))
  }
  return res.data
}

export async function customerRefresh() {
  const res = await http.post<ApiResult<{ accessToken: string; expiresIn: number; customer?: unknown }>>('/v1/customer/auth/refresh', {})
  if (res.code !== 0 || !res.data?.accessToken) throw new Error(res.message || '顾客会话已失效')
  sessionStorage.setItem('somtop.accessToken', res.data.accessToken)
  return res.data
}

export async function customerRegister(registrationToken: string, nickname: string, avatarUrl: string, agreedToTerms: boolean, password: string) {
  const res = await http.post<ApiResult<{ accessToken: string; expiresIn: number; customer: unknown }>>('/v1/customer/auth/register', { registrationToken, nickname, avatarUrl, agreedToTerms, password })
  if (res.code !== 0) throw new Error(res.message)
  sessionStorage.setItem('somtop.accessToken', res.data.accessToken)
  return res.data
}

export async function customerAvatarUpload(file: File, registrationToken: string) {
  const form = new FormData(); form.append('file', file)
  const res = await http.post<ApiResult<{ url: string; filename: string }>>('/v1/customer/auth/avatar', form, { headers: { 'X-Registration-Token': registrationToken } })
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}

export async function customerProfileAvatarUpload(file: File) {
  const form = new FormData(); form.append('file', file)
  const res = await http.post<ApiResult<{ url: string; filename: string }>>('/v1/customer/profile/avatar', form)
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}

export async function customerStores(storeId?: number) {
  const query = storeId ? `?storeId=${encodeURIComponent(storeId)}` : ''
  const res = await http.get<ApiResult<Array<{ id: number; name: string; address?: string; status: number }>>>(`/v1/customer/stores${query}`)
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}

export async function publicBranding(tenantCode?: string) {
  const res = await http.get<ApiResult<{ tenantCode: string; brandName: string }>>('/v1/public/branding', {
    params: tenantCode ? { tenantCode } : undefined,
  })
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
