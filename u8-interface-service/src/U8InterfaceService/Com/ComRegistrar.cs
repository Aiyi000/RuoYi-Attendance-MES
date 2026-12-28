using System;
using System.Diagnostics;
using System.IO;
using U8InterfaceService.Infrastructure;

namespace U8InterfaceService.Com
{
    /// <summary>
    /// 启动时自动注册 COM 组件：对 App.config U8.ComRegisterPaths（分号分隔）逐个 regsvr32 /s。
    /// U8 组件是 32 位，必须用 SysWOW64 下的 regsvr32，且进程需管理员权限。
    /// 失败只告警不崩溃——组件可能已由 U8 安装程序注册过，注册失败不等于不可用，
    /// 真正可用性以回写时 GetTypeFromProgID 为准，日志里留痕供排障。
    /// </summary>
    public static class ComRegistrar
    {
        public static void RegisterAll(string pathsConfig)
        {
            if (string.IsNullOrWhiteSpace(pathsConfig))
            {
                SimpleLog.Info("未配置 ComRegisterPaths，跳过 COM 自动注册（组件由 U8 安装程序注册）");
                return;
            }
            var regsvr = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.Windows), "SysWOW64", "regsvr32.exe");
            if (!File.Exists(regsvr))
                regsvr = "regsvr32.exe"; // 非 64 位系统兜底

            foreach (var raw in pathsConfig.Split(new[] { ';' }, StringSplitOptions.RemoveEmptyEntries))
            {
                var path = raw.Trim();
                if (!File.Exists(path))
                {
                    SimpleLog.Warn("COM 组件文件不存在，跳过注册：" + path);
                    continue;
                }
                try
                {
                    var psi = new ProcessStartInfo(regsvr, "/s \"" + path + "\"")
                    {
                        UseShellExecute = false,
                        CreateNoWindow = true,
                    };
                    using (var p = Process.Start(psi))
                    {
                        if (!p.WaitForExit(30000))
                        {
                            SimpleLog.Warn("COM 注册超时（30s），继续启动：" + path);
                            continue;
                        }
                        if (p.ExitCode == 0)
                            SimpleLog.Info("COM 组件注册成功：" + path);
                        else
                            SimpleLog.Warn(string.Format(
                                "COM 组件注册返回 {0}（可能已注册或无管理员权限，不阻塞启动）：{1}", p.ExitCode, path));
                    }
                }
                catch (Exception ex)
                {
                    SimpleLog.Warn("COM 组件注册异常（不阻塞启动）：" + path + " | " + ex.Message);
                }
            }
        }
    }
}
