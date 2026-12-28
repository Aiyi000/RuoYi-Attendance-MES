using System;
using System.IO;
using System.Net;
using System.Text;
using System.Threading.Tasks;
using Microsoft.Owin;
using Newtonsoft.Json;
using Newtonsoft.Json.Serialization;
using U8InterfaceService.Infrastructure;
using U8InterfaceService.Models;
using U8InterfaceService.Options;

namespace U8InterfaceService.Security
{
    /// <summary>
    /// 鉴权中间件（OWIN）：/api/*（健康检查除外）与 /watchdog* 必须带正确密钥。
    /// 头名二选一配置 U8.AuthHeader：Any（默认，X-U8-Token 或 X-Api-Key 任一匹配，
    /// 兼容 Java 现状 X-Api-Key 与商用网关惯例 X-U8-Token）/ 固定其中一个。
    /// 本服务只允许内网访问（防火墙限定来源为协同平台服务器），密钥是第二道闸，不是唯一防线。
    /// Swagger 文档页不鉴权（内网运维用），但调接口仍需带头——上线前确认防火墙范围。
    /// </summary>
    public sealed class AuthMiddleware : OwinMiddleware
    {
        private static readonly JsonSerializerSettings JsonSettings = new JsonSerializerSettings
        {
            ContractResolver = new CamelCasePropertyNamesContractResolver(),
        };

        private readonly U8Options _opt;

        public AuthMiddleware(OwinMiddleware next, U8Options opt) : base(next) { _opt = opt; }

        public override async Task Invoke(IOwinContext ctx)
        {
            var path = ctx.Request.Path.Value ?? "";
            var needAuth = (path.StartsWith("/api/", StringComparison.OrdinalIgnoreCase)
                            || path.Equals("/watchdog", StringComparison.OrdinalIgnoreCase)
                            || path.StartsWith("/watchdog/", StringComparison.OrdinalIgnoreCase))
                           && !path.Equals("/api/Sys/Health", StringComparison.OrdinalIgnoreCase);
            if (needAuth && !IsAuthorized(ctx.Request))
            {
                SimpleLog.Warn("鉴权失败 path=" + path + " remote=" + ctx.Request.RemoteIpAddress);
                ctx.Response.StatusCode = (int)HttpStatusCode.Unauthorized;
                ctx.Response.ContentType = "application/json; charset=utf-8";
                var body = JsonConvert.SerializeObject(
                    ApiEnvelope.Fail("UNAUTHORIZED", "X-U8-Token / X-Api-Key 缺失或不正确"), JsonSettings);
                await ctx.Response.WriteAsync(body).ConfigureAwait(false);
                return;
            }
            await Next.Invoke(ctx).ConfigureAwait(false);
        }

        private bool IsAuthorized(IOwinRequest req)
        {
            if (string.IsNullOrEmpty(_opt.ApiKey)) return false; // 未配密钥一律拒绝，防裸奔
            var mode = _opt.AuthHeader ?? "Any";
            if (mode.Equals("X-U8-Token", StringComparison.OrdinalIgnoreCase))
                return FixedEquals(req.Headers.Get("X-U8-Token"), _opt.ApiKey);
            if (mode.Equals("X-Api-Key", StringComparison.OrdinalIgnoreCase))
                return FixedEquals(req.Headers.Get("X-Api-Key"), _opt.ApiKey);
            return FixedEquals(req.Headers.Get("X-U8-Token"), _opt.ApiKey)
                   || FixedEquals(req.Headers.Get("X-Api-Key"), _opt.ApiKey);
        }

        /// <summary>定长比较，避免计时侧信道（内网场景聊胜于无，成本为零）。</summary>
        private static bool FixedEquals(string a, string b)
        {
            if (a == null || b == null || a.Length != b.Length) return false;
            var diff = 0;
            for (var i = 0; i < a.Length; i++) diff |= a[i] ^ b[i];
            return diff == 0;
        }
    }

    /// <summary>
    /// WatchDog 采集中间件：缓冲请求/响应 body，计时后入审计队列（异步落盘，不阻塞请求）。
    /// 只采集 /api/* 与 /watchdog 自身不采集（避免自引用刷屏）；健康检查不采集。
    /// </summary>
    public sealed class WatchdogMiddleware : OwinMiddleware
    {
        private readonly Watchdog _watchdog;
        private readonly U8Options _opt;

        public WatchdogMiddleware(OwinMiddleware next, Watchdog watchdog, U8Options opt) : base(next)
        {
            _watchdog = watchdog;
            _opt = opt;
        }

        public override async Task Invoke(IOwinContext ctx)
        {
            var path = ctx.Request.Path.Value ?? "";
            var collect = path.StartsWith("/api/", StringComparison.OrdinalIgnoreCase)
                          && !path.Equals("/api/Sys/Health", StringComparison.OrdinalIgnoreCase);
            if (!collect)
            {
                await Next.Invoke(ctx).ConfigureAwait(false);
                return;
            }

            string requestBody = null;
            if (ctx.Request.Body != null && ctx.Request.Body.CanRead)
            {
                using (var ms = new MemoryStream())
                {
                    await ctx.Request.Body.CopyToAsync(ms).ConfigureAwait(false);
                    requestBody = Encoding.UTF8.GetString(ms.ToArray());
                    ms.Position = 0;
                    ctx.Request.Body = ms; // 回填给 WebApi 模型绑定
                }
            }

            var originalResponse = ctx.Response.Body;
            var buffer = new MemoryStream();
            ctx.Response.Body = buffer;
            var started = DateTime.Now;
            string error = null;
            try
            {
                await Next.Invoke(ctx).ConfigureAwait(false);
            }
            catch (Exception ex)
            {
                error = ex.ToString();
                throw;
            }
            finally
            {
                var elapsed = (long)(DateTime.Now - started).TotalMilliseconds;
                buffer.Position = 0;
                var responseBody = Encoding.UTF8.GetString(buffer.ToArray());
                buffer.Position = 0;
                await buffer.CopyToAsync(originalResponse).ConfigureAwait(false);
                ctx.Response.Body = originalResponse;
                buffer.Dispose();

                string accountSet, interfaceCode;
                Watchdog.ExtractContext(requestBody, out accountSet, out interfaceCode);
                _watchdog.Record(new WatchdogEntry
                {
                    Time = started.ToString("yyyy-MM-dd HH:mm:ss.fff"),
                    Method = ctx.Request.Method,
                    Path = path,
                    Status = ctx.Response.StatusCode,
                    ElapsedMs = elapsed,
                    RemoteIp = ctx.Request.RemoteIpAddress,
                    AccountSet = accountSet ?? _opt.AccountSet,
                    InterfaceCode = interfaceCode,
                    IdempotencyKey = ctx.Request.Headers.Get("X-Idempotency-Key"),
                    RequestBody = requestBody,
                    ResponseBody = responseBody,
                    Error = error,
                });
            }
        }
    }
}
