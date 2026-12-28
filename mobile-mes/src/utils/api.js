import CryptoJS from 'crypto-js'
import { JSEncrypt } from 'jsencrypt'
import { HOST, CLIENT_ID, RSA_PUBLIC_KEY, RSA_PRIVATE_KEY, TOKEN_KEY, USER_KEY, PERM_KEY, ROLE_KEY } from './config.js'

export function getToken() { return uni.getStorageSync(TOKEN_KEY) || '' }
export function getUser() { try { return uni.getStorageSync(USER_KEY) || null } catch { return null } }
export function getPerms() { try { return uni.getStorageSync(PERM_KEY) || [] } catch { return [] } }
export function getRoles() { try { return uni.getStorageSync(ROLE_KEY) || [] } catch { return [] } }

/** 权限码判断（与后端 @SaCheckPermission 同口径）：超级管理员 *:*:* 全通。 */
export function hasPerm(code) {
  const perms = getPerms()
  return perms.includes('*:*:*') || perms.includes(code)
}
export function isSupplier() { return getRoles().includes('mes_supplier') }

export function clearLogin() {
  ;[TOKEN_KEY, USER_KEY, PERM_KEY, ROLE_KEY].forEach((k) => uni.removeStorageSync(k))
}

// ---- 若依接口加密（照 plus-ui request.ts/crypto.ts 口径）----
// 随机 32 位 hex 串作 AES 密钥（32 字节），AES/ECB/PKCS7 加密请求体（base64），
// 密钥 base64 后 RSA 公钥加密放 encrypt-key 头；响应同理用 RSA 私钥解出 AES 密钥再解密。
function aesEncrypt(text, keyStr) {
  const key = CryptoJS.enc.Utf8.parse(keyStr)
  return CryptoJS.AES.encrypt(text, key, { mode: CryptoJS.mode.ECB, padding: CryptoJS.pad.Pkcs7 }).toString()
}
function aesDecrypt(base64, keyStr) {
  const key = CryptoJS.enc.Utf8.parse(keyStr)
  const bytes = CryptoJS.AES.decrypt(base64, key, { mode: CryptoJS.mode.ECB, padding: CryptoJS.pad.Pkcs7 })
  return bytes.toString(CryptoJS.enc.Utf8)
}
function randomAesKey() {
  let s = ''
  const hex = '0123456789abcdef'
  for (let i = 0; i < 32; i++) s += hex[Math.floor(Math.random() * 16)]
  return s
}
function rsaEncrypt(txt) {
  const e = new JSEncrypt()
  e.setPublicKey(RSA_PUBLIC_KEY)
  return e.encrypt(txt)
}
function rsaDecrypt(txt) {
  const e = new JSEncrypt()
  e.setPrivateKey(RSA_PRIVATE_KEY)
  return e.decrypt(txt)
}

/**
 * 请求封装（RuoYi-Vue-Plus 口径）：
 * - token 放 Authorization: Bearer <token>，每请求必带 clientid 头（与 token 内一致）
 * - 响应 R<T> { code, msg, data }，code=200 成功，直接返回 data
 * - options.encrypt=true 时走接口加密（登录接口 @ApiEncrypt 必需），并解密加密响应
 * - options.noAuth=true 时不带 token（验证码/登录）
 * - 401 清登录态回登录页
 */
export function api(path, options = {}) {
  const headers = { 'Content-Type': 'application/json', clientid: CLIENT_ID }
  const token = getToken()
  if (token && !options.noAuth) headers['Authorization'] = 'Bearer ' + token
  let data = options.body
  if (options.encrypt && data != null) {
    const aesKey = randomAesKey()
    headers['encrypt-key'] = rsaEncrypt(CryptoJS.enc.Base64.stringify(CryptoJS.enc.Utf8.parse(aesKey)))
    data = aesEncrypt(typeof data === 'object' ? JSON.stringify(data) : String(data), aesKey)
  }
  return new Promise((resolve, reject) => {
    uni.request({
      url: HOST + path,
      method: options.method || 'GET',
      header: headers,
      data,
      success: (res) => {
        let body = res.data
        // 加密响应：encrypt-key 头里是 RSA 加密的 AES 密钥（base64），body 为 AES 密文
        const keyHeader = res.header && (res.header['encrypt-key'] || res.header['Encrypt-Key'])
        if (keyHeader && typeof body === 'string' && body) {
          try {
            const aesKey = CryptoJS.enc.Base64.parse(rsaDecrypt(keyHeader)).toString(CryptoJS.enc.Utf8)
            body = JSON.parse(aesDecrypt(body, aesKey))
          } catch (e) {
            reject(new Error('响应解密失败'))
            return
          }
        }
        if (res.statusCode === 401 || (body && Number(body.code) === 401)) {
          clearLogin()
          uni.reLaunch({ url: '/pages/login/index' })
          reject(new Error('未登录或登录已过期，请重新登录'))
          return
        }
        if (body && typeof body === 'object' && 'code' in body && 'data' in body) {
          if (Number(body.code) === 200) { resolve(body.data ?? null); return }
          reject(new Error(body.msg || `请求失败（${body.code}）`))
          return
        }
        if (res.statusCode < 200 || res.statusCode >= 300) {
          const msg = typeof body === 'string' ? body : (body && (body.msg || body.message)) || `请求失败（${res.statusCode}）`
          reject(new Error(msg))
          return
        }
        resolve(body === undefined || body === '' ? null : body)
      },
      fail: (err) => reject(new Error((err && err.errMsg) || '网络请求失败')),
    })
  })
}

/** 验证码：{ captchaEnabled, uuid, img(base64) } */
export function getCaptcha() {
  return api('/auth/code', { noAuth: true })
}

/** 账号密码登录（加密传输）→ 存 token → 拉 getInfo 存用户/角色/权限码。 */
export async function login(username, password, code, uuid) {
  const data = await api('/auth/login', {
    method: 'POST',
    noAuth: true,
    encrypt: true,
    body: { username, password, code, uuid, clientId: CLIENT_ID, grantType: 'password' },
  })
  const token = data && (data.access_token || data.accessToken)
  if (!token) throw new Error('登录响应缺少 token')
  uni.setStorageSync(TOKEN_KEY, token)
  const info = await api('/system/user/getInfo')
  uni.setStorageSync(USER_KEY, info.user || {})
  uni.setStorageSync(PERM_KEY, info.permissions || [])
  uni.setStorageSync(ROLE_KEY, info.roles || [])
  return info
}

export async function logout() {
  try { await api('/auth/logout', { method: 'POST' }) } catch { /* 忽略，本地清态为准 */ }
  clearLogin()
  uni.reLaunch({ url: '/pages/login/index' })
}

/** 数量：后端 BigDecimal 序列化为 string，统一转数；格式化去掉多余小数。 */
export function num(v) {
  const n = Number(v)
  return Number.isFinite(n) ? n : 0
}
export function fmtQty(v) {
  const n = num(v)
  return Number.isInteger(n) ? String(n) : String(Math.round(n * 1000) / 1000)
}
