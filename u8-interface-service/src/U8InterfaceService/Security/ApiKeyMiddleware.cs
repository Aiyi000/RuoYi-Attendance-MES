using Microsoft.Extensions.Options;
using U8InterfaceService.Models;
using U8InterfaceService.Options;

namespace U8InterfaceService.Security;

/// <summary>
/// X-Api-Key 鉴权：除健康检查外所有 /api 请求必须带与配置一致的密钥（Java 侧 MES_U8_API_KEY）。
/// 本服务只允许内网访问（防火墙限定来源为协同平台服务器），密钥是第二道闸，不是唯一防线。
/// </summary>
public sealed class ApiKeyMiddleware(RequestDelegate next, IOptions<U8Options> options, ILogger<ApiKeyMiddleware> log)
{
    public async Task InvokeAsync(HttpContext ctx)
    {
        if (ctx.Request.Path.StartsWithSegments("/api")
            && !ctx.Request.Path.Equals("/api/Sys/Health", StringComparison.OrdinalIgnoreCase))
        {
            var key = ctx.Request.Headers["X-Api-Key"].ToString();
            if (string.IsNullOrEmpty(options.Value.ApiKey) || key != options.Value.ApiKey)
            {
                log.LogWarning("鉴权失败 path={Path} remote={Remote}", ctx.Request.Path, ctx.Connection.RemoteIpAddress);
                ctx.Response.StatusCode = StatusCodes.Status401Unauthorized;
                await ctx.Response.WriteAsJsonAsync(ApiEnvelope.Fail("UNAUTHORIZED", "X-Api-Key 缺失或不正确"));
                return;
            }
        }
        await next(ctx);
    }
}
