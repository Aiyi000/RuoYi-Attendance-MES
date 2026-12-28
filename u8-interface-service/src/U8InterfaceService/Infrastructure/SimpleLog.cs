using System;
using System.IO;

namespace U8InterfaceService.Infrastructure
{
    /// <summary>
    /// 极简日志：控制台 + logs/gateway-yyyyMMdd.log 追加。网关不引入日志框架，
    /// 请求级审计走 WatchDog JSONL；这里只记启动/注册/异常等运维事件。禁止记密钥与操作员密码。
    /// </summary>
    public static class SimpleLog
    {
        private static readonly object Lock = new object();
        private static string _dir;

        public static void Init(string baseDir)
        {
            _dir = Path.Combine(baseDir, "logs");
            try { Directory.CreateDirectory(_dir); } catch { /* 日志目录建不了不阻塞启动，退化为只打控制台 */ }
        }

        public static void Info(string message) { Write("INFO", message, null); }
        public static void Warn(string message) { Write("WARN", message, null); }
        public static void Error(string message, Exception ex = null) { Write("ERROR", message, ex); }

        private static void Write(string level, string message, Exception ex)
        {
            var line = string.Format("{0:yyyy-MM-dd HH:mm:ss.fff} [{1}] {2}{3}",
                DateTime.Now, level, message, ex == null ? "" : " | " + ex);
            lock (Lock)
            {
                try { Console.WriteLine(line); } catch { }
                if (_dir == null) return;
                try
                {
                    File.AppendAllText(Path.Combine(_dir, "gateway-" + DateTime.Now.ToString("yyyyMMdd") + ".log"),
                        line + Environment.NewLine);
                }
                catch { /* 落盘失败不影响业务 */ }
            }
        }
    }
}
