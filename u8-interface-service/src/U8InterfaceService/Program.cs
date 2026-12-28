using U8InterfaceService.Options;
using U8InterfaceService.Security;
using U8InterfaceService.Services;

var builder = WebApplication.CreateBuilder(args);

// 以 Windows 服务运行：安装 Microsoft.Extensions.Hosting.WindowsServices 包后取消下一行注释
// builder.Host.UseWindowsService();

builder.Services.Configure<U8Options>(builder.Configuration.GetSection("U8"));
builder.Services.AddControllers()
    .AddJsonOptions(o => o.JsonSerializerOptions.PropertyNamingPolicy =
        System.Text.Json.JsonNamingPolicy.CamelCase); // 与 Java 侧字段 camelCase 对齐

var u8 = builder.Configuration.GetSection("U8").Get<U8Options>() ?? new U8Options();
if (u8.MockMode)
{
    // 模拟模式：不碰真实 U8，读演示数据、写 MOCK- 单号（信封 code=MOCK 明示）
    builder.Services.AddSingleton<IU8ReadRepository, MockU8ReadRepository>();
    builder.Services.AddSingleton<IU8VoucherWriter, MockU8VoucherWriter>();
}
else
{
    // 真实模式：读走只读 SQL；写走 CO 组件（骨架未联调，明确返回 NOT_IMPLEMENTED）
    builder.Services.AddSingleton<IU8ReadRepository, SqlU8ReadRepository>();
    builder.Services.AddSingleton<IU8VoucherWriter, CoU8VoucherWriter>();
}
builder.Services.AddSingleton<IIdempotencyStore, InMemoryIdempotencyStore>();

var app = builder.Build();
app.UseMiddleware<ApiKeyMiddleware>();
app.MapControllers();
app.Logger.LogInformation("U8接口服务启动 mode={Mode} accountSet={AccountSet}",
    u8.MockMode ? "mock" : "real", u8.AccountSet);
app.Run();
