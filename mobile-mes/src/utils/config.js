// U8 轻量 MES + 供应商协同移动端配置（RuoYi-Vue-Plus，ruoyi-mes 模块）：
// - 业务接口 /mes/**，登录 /auth/login，用户信息 /system/user/getInfo
// - H5 调试走 vite 代理（相对路径）；小程序真机没有代理，联调前把 HOST 改成
//   后端公网 HTTPS 域名，并加入小程序 request 合法域名。前端不放任何业务密钥；
//   下面的 RSA 密钥对是若依接口加密的默认前端密钥（与 plus-ui .env 同口径，
//   更换时须与后端 application.yml api-decrypt 一同更换）。
export const HOST = ''

// 若依 app 客户端（sys_client 种子行 client_key=app，grant_type 含 password）。
// 登录请求体 clientId 与每个请求头 clientid 都用它，须与 token 内 clientid 一致，
// 否则 SecurityConfig 拦截器报「客户端ID与Token不匹配」。这是客户端标识不是密钥。
export const CLIENT_ID = '428a8310cd442757ae699df5d894f051'

// 接口加密 RSA 密钥对（与 plus-ui VITE_APP_RSA_PUBLIC_KEY / PRIVATE_KEY 一致）
export const RSA_PUBLIC_KEY = 'MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDvEDuRIOM3oZPWj9Ukoc5pQklR4PFH6/clnjeFqjDLIgDyQvjxhgqAZQA+E9eD6qu6FsXPmK8djcL+nh3cFHz4pX473jDvO3Sve+8yL3VRQ0n2pRgQ2a01MJsy+WwTZCBYWf0VnLRIvANUoWQgy9vz94q7Va44dg7A1/3ICf+xAwIDAQAB'
export const RSA_PRIVATE_KEY = 'MIICdgIBADANBgkqhkiG9w0BAQEFAASCAmAwggJcAgEAAoGBAObq7yrxfvyieZtTjAYyrdvi59tYTXxjO5ajmPCRSXBY9M9wQ1tli297JN6mnY53UJMNyOFNSZVi8WSFoIXjpR87FmvChJlzeN/dZdd3SEs48Ee66XKeSePYqxa8oO5GKDsnajgpsOHKXSeeVSIysiIPS2/WsEqk0In9P4w3RsRFAgMBAAECgYBiMEWwce24SPICnRzuScBpvmsudrbEDIH7BOd0a6LZlcnLJwZNJ7mJlshPsHNQb+WgEf135+BBGEhioPtn0yuTdEuKP4kB9UdYUKiayWCoWhJpesv7sAD4RDClV7dhuV+gcd1AXD+YzyRIPbGm0VC2U+4q8/+UPRpVjqskbLVTgQJBAPRpou7g3S8n4XB527kq0D8I3+ZYwMxZhszwhrCDpJU319+ucmpLVwYIzDmZVeID2QQdUaDfIEViFHu95xDrGiUCQQDx3YOKn3yaEctk/ERVn7hDAyAXUbd8/pv2b24/M/l1ZevlsFem8U4Jk5Mu64t3z3YGJoymEjQmbucwT01iKhehAkEAxlnccsRmfFh/KkqauKE4M4++NTAd9zlInpUsmZ+cN8UEGnF2RTEzRKBrLOt1uWCqBB7PGiE6DVTVjr7FAQPrSQJAT5yeY87DcONSk9cFlzmPqV8p/QME5rvYEnHzVBKDlkUKNPyqnWToTvaoh9U4fyNmsfeWbEOprszqhFhWHG3GgQJAK8+ynmyFhaw63+Hx2KU5zR4hVuQso2IzrEurGxCxybV6mR7VBerb4502+EPx3PmOgxQL+niUFhcMWxcvBFP9+A=='

// 本地登录态 key（与考勤移动端区分，避免同域 H5 调试串 token）
export const TOKEN_KEY = 'ruoyi_mes_token'
export const USER_KEY = 'ruoyi_mes_user'
export const PERM_KEY = 'ruoyi_mes_perms'
export const ROLE_KEY = 'ruoyi_mes_roles'
