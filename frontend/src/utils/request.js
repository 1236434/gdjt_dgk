const BASE_URL = '/api'

/** 请求超时时间：接口偶发慢查询时，避免页面一直转圈 */
const DEFAULT_TIMEOUT = 15000

function clearLogin() {
  localStorage.removeItem('course_token')
  localStorage.removeItem('course_user')
}

/**
 * 带超时的 fetch：超时后主动中断请求，并抛出可读的错误信息。
 */
async function fetchWithTimeout(url, options, timeout) {
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), timeout)
  try {
    return await fetch(url, { ...options, signal: controller.signal })
  } catch (error) {
    if (error.name === 'AbortError') {
      throw new Error('请求超时，请稍后重试')
    }
    throw new Error('网络异常，请检查网络连接')
  } finally {
    clearTimeout(timer)
  }
}

function authHeaders() {
  const token = localStorage.getItem('course_token')
  return token ? { Authorization: `Bearer ${token}` } : {}
}

/**
 * 请求后端接口，自动携带 JWT，并拆包 Result<T> 的 data 字段。
 *
 * <p>body 是 FormData 时不设置 Content-Type，交给浏览器带 boundary。
 */
export async function request(path, options = {}) {
  const { headers, timeout = DEFAULT_TIMEOUT, ...rest } = options
  const isFormData = typeof FormData !== 'undefined' && rest.body instanceof FormData
  const response = await fetchWithTimeout(`${BASE_URL}${path}`, {
    ...rest,
    headers: {
      ...(isFormData ? {} : { 'Content-Type': 'application/json' }),
      ...authHeaders(),
      ...headers
    }
  }, timeout)

  if (response.status === 401 && path !== '/auth/login') {
    clearLogin()
    window.location.assign('/login')
    throw new Error('登录已过期，请重新登录')
  }

  if (!response.ok) {
    let message = `请求失败（HTTP ${response.status}）`
    let traceId = ''
    try {
      const payload = await response.json()
      if (payload?.message) message = payload.message
      if (payload?.traceId) traceId = payload.traceId
    } catch (_) {
      // 响应体不是 JSON，保留默认提示
    }
    // 5xx 才带错误编号：4xx 是用户自己能修的问题，把编号塞进提示只会干扰阅读。
    // 带上编号后用户截个图，就能在服务端日志里按 traceId 找到这次请求的全部上下文。
    if (response.status >= 500 && traceId) {
      message = `${message}（错误编号 ${traceId}）`
    }
    throw new Error(message)
  }

  const payload = await response.json()
  if (payload && typeof payload === 'object' && !Array.isArray(payload) && 'code' in payload) {
    if (payload.code !== 200) {
      throw new Error(payload.message || '请求失败')
    }
    return payload.data
  }
  return payload
}

/**
 * 下载文件（CSV / ICS）：带 token 请求二进制，按 Content-Disposition 的文件名保存。
 */
export async function download(path, fallbackName = 'download') {
  const response = await fetchWithTimeout(`${BASE_URL}${path}`, {
    headers: authHeaders()
  }, 30000)

  if (response.status === 401) {
    clearLogin()
    window.location.assign('/login')
    throw new Error('登录已过期，请重新登录')
  }
  if (!response.ok) {
    let message = `下载失败（HTTP ${response.status}）`
    try {
      const payload = await response.json()
      if (payload?.message) message = payload.message
    } catch (_) {
      // 忽略非 JSON 响应
    }
    throw new Error(message)
  }

  const blob = await response.blob()
  const filename = parseFilename(response.headers.get('Content-Disposition')) || fallbackName
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}

/**
 * 解析 Content-Disposition，优先取 RFC 5987 的 filename*（支持中文名）。
 */
function parseFilename(disposition) {
  if (!disposition) return ''
  const encoded = /filename\*=UTF-8''([^;]+)/i.exec(disposition)
  if (encoded) {
    try {
      return decodeURIComponent(encoded[1])
    } catch (_) {
      return encoded[1]
    }
  }
  const plain = /filename="?([^";]+)"?/i.exec(disposition)
  return plain ? plain[1] : ''
}
