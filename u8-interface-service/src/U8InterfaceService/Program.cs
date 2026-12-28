using System;
using System.ServiceProcess;
using System.Threading;
using Microsoft.Owin.Hosting;
using U8InterfaceService.Infrastructure;

namespace U8InterfaceService
{
    /// <summary>
    /// 入口：OWIN 自宿主单 exe（.NET Framework 4.8 x86）。
    /// 用法：
    ///   U8InterfaceService.exe            控制台运行（调试/联调，回车退出）
    ///   U8InterfaceService.exe --service  Windows 服务运行（sc.exe create 注册，见 README）
    /// 监听地址 U8.ListenUrl（默认 http://+:8088）。+ 通配需管理员权限或先做 netsh urlacl 授权。
    /// </summary>
    internal static class Program
    {
        private static int Main(string[] args)
        {
            var asService = args.Length > 0 && args[0].Equals("--service", StringComparison.OrdinalIgnoreCase);
            if (asService)
            {
                ServiceBase.Run(new GatewayService());
                return 0;
            }
            try
            {
                using (StartGateway())
                {
                    Console.WriteLine("U8 接口网关已启动：" + ServiceRegistry.Options.ListenUrl);
                    Console.WriteLine("  健康检查  GET  /api/Sys/Health");
                    Console.WriteLine("  Swagger   GET  /swagger/ui/index");
                    Console.WriteLine("  WatchDog  GET  /watchdog（需鉴权头）");
                    Console.WriteLine("按回车退出。");
                    Console.ReadLine();
                }
                return 0;
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine("启动失败：" + ex);
                Console.Error.WriteLine("常见原因：端口被占用；http://+: 通配监听无权限" +
                    "（管理员运行，或 netsh http add urlacl url=http://+:8088/ user=Everyone）；" +
                    ".NET Framework 4.8 未安装。");
                return 1;
            }
            finally
            {
                ServiceRegistry.Shutdown();
            }
        }

        internal static IDisposable StartGateway()
        {
            ServiceRegistry.Init();
            var server = WebApp.Start<Startup>(ServiceRegistry.Options.ListenUrl);
            SimpleLog.Info("U8 接口网关监听 " + ServiceRegistry.Options.ListenUrl);
            return server;
        }
    }

    /// <summary>Windows 服务宿主：sc.exe create U8InterfaceService binPath= "...exe --service" start= auto。</summary>
    internal sealed class GatewayService : ServiceBase
    {
        private IDisposable _server;

        public GatewayService() { ServiceName = "U8InterfaceService"; }

        protected override void OnStart(string[] args)
        {
            // 服务启动不能阻塞：OWIN 自宿主在后台线程监听
            ThreadPool.QueueUserWorkItem(delegate
            {
                try { _server = Program.StartGateway(); }
                catch (Exception ex) { SimpleLog.Error("Windows 服务内网关启动失败", ex); }
            });
        }

        protected override void OnStop()
        {
            if (_server != null) _server.Dispose();
            ServiceRegistry.Shutdown();
        }
    }
}
