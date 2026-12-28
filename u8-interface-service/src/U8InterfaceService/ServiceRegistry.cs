using System;
using System.IO;
using U8InterfaceService.Com;
using U8InterfaceService.Infrastructure;
using U8InterfaceService.Options;
using U8InterfaceService.Services;

namespace U8InterfaceService
{
    /// <summary>
    /// 组合根（手工 DI）：net48 网关不引入 DI 容器，启动时一次性组装单例，控制器直接取。
    /// 组装顺序：配置 → 日志/WatchDog → COM 自动注册 → 映射表 → STA 线程池 → 读/写实现 → 幂等存储。
    /// </summary>
    public static class ServiceRegistry
    {
        public static U8Options Options { get; private set; }
        public static IU8ReadRepository ReadRepository { get; private set; }
        public static IU8VoucherWriter VoucherWriter { get; private set; }
        public static IIdempotencyStore Idempotency { get; private set; }
        public static StaThreadPool StaPool { get; private set; }
        public static Watchdog Watchdog { get; private set; }
        public static string BaseDir { get; private set; }

        public static void Init()
        {
            BaseDir = AppDomain.CurrentDomain.BaseDirectory;
            Options = U8Options.Load();
            SimpleLog.Init(BaseDir);
            Watchdog = new Watchdog(Resolve(Options.WatchdogDir), Options.SlowRequestMs);

            // COM 自动注册（失败只告警）；mock 模式不碰 COM
            if (!Options.MockMode) ComRegistrar.RegisterAll(Options.ComRegisterPaths);

            var mappings = new MappingRegistry(Resolve(Options.MappingDir));
            StaPool = new StaThreadPool(Options.StaThreadCount, Options.StaTimeoutSeconds);

            if (Options.MockMode)
            {
                ReadRepository = new MockU8ReadRepository();
                VoucherWriter = new MockU8VoucherWriter();
            }
            else
            {
                ReadRepository = new SqlU8ReadRepository(Options);
                VoucherWriter = new CoU8VoucherWriter(Options, StaPool, mappings);
            }
            Idempotency = new FileIdempotencyStore(
                string.IsNullOrEmpty(Options.IdempotencyFile) ? null : Resolve(Options.IdempotencyFile));

            SimpleLog.Info(string.Format(
                "U8 接口网关组装完成 mode={0} accountSet={1} coEnabled={2} authHeader={3} listen={4}",
                Options.MockMode ? "mock" : "real", Options.AccountSet, Options.CoEnabled,
                Options.AuthHeader, Options.ListenUrl));
            if (string.IsNullOrEmpty(Options.ApiKey) || Options.ApiKey.StartsWith("CHANGE_ME"))
                SimpleLog.Warn("ApiKey 未设置或仍为占位值：除健康检查外所有接口将拒绝请求，请用环境变量 U8__ApiKey 注入强随机值");
        }

        private static string Resolve(string path)
        {
            if (string.IsNullOrEmpty(path)) return path;
            return Path.IsPathRooted(path) ? path : Path.Combine(BaseDir, path);
        }

        public static void Shutdown()
        {
            if (StaPool != null) StaPool.Dispose();
            if (Watchdog != null) Watchdog.Dispose();
        }
    }
}
