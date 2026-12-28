using System.Net.Http.Formatting;
using System.Web.Http;
using Newtonsoft.Json;
using Newtonsoft.Json.Serialization;
using Owin;
using Swashbuckle.Application;
using U8InterfaceService.Security;

namespace U8InterfaceService
{
    /// <summary>
    /// OWIN 管道：WatchDog 采集 → 鉴权 → WebApi（REST 13 端点，路径/信封与阶段 4 契约不变）+ Swagger。
    /// 宿主：Program 里 WebApp.Start 自宿主（单 exe）；IIS 部署时用 Microsoft.Owin.Host.SystemWeb 同样走这里。
    /// </summary>
    public sealed class Startup
    {
        public void Configuration(IAppBuilder app)
        {
            app.Use<WatchdogMiddleware>(ServiceRegistry.Watchdog, ServiceRegistry.Options);
            app.Use<AuthMiddleware>(ServiceRegistry.Options);

            var config = new HttpConfiguration();
            config.MapHttpAttributeRoutes();

            // JSON camelCase 与 Java 字段对齐；只留 JSON 格式化器（不提供 XML，避免契约漂移）
            var json = config.Formatters.JsonFormatter;
            json.SerializerSettings.ContractResolver = new CamelCasePropertyNamesContractResolver();
            json.SerializerSettings.NullValueHandling = NullValueHandling.Include;
            config.Formatters.Remove(config.Formatters.XmlFormatter);

            // Swagger：/swagger/ui/index 文档页，/swagger/docs/v1 规范 JSON。
            // 文档页不鉴权（内网运维），实际调用仍需 X-U8-Token/X-Api-Key + X-Idempotency-Key。
            config.EnableSwagger(c =>
            {
                c.SingleApiVersion("v1", "U8 接口网关")
                    .Description("用友 U8 二次开发接口网关（.NET Framework 4.8 x86 / OWIN 自宿主）。" +
                                 "读走只读 SQL，写经 STA 线程池调用 CO 组件；统一信封 {success,code,message,data,voucherNo}。");
                var xml = GetXmlCommentsPath();
                if (xml != null) c.IncludeXmlComments(xml);
            }).EnableSwaggerUi(c =>
            {
                c.DocumentTitle("U8 接口网关 - Swagger");
            });

            app.UseWebApi(config);
        }

        private static string GetXmlCommentsPath()
        {
            // 未生成 XML 文档时 Swashbuckle 会抛错；返回不存在路径前先判断，缺失则不挂（见 csproj 注释）
            var path = System.IO.Path.Combine(
                System.AppDomain.CurrentDomain.BaseDirectory, "U8InterfaceService.xml");
            return System.IO.File.Exists(path) ? path : null;
        }
    }
}
