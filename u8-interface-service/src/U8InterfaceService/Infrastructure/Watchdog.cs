using System;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.IO;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using Newtonsoft.Json;
using Newtonsoft.Json.Linq;

namespace U8InterfaceService.Infrastructure
{
    /// <summary>一条审计记录：请求/响应/耗时/异常/账套上下文。JSONL 一行一条，/watchdog 返回最近 N 条。</summary>
    public sealed class WatchdogEntry
    {
        public string Time { get; set; }
        public string Method { get; set; }
        public string Path { get; set; }
        public int Status { get; set; }
        public long ElapsedMs { get; set; }
        public bool Slow { get; set; }
        public string RemoteIp { get; set; }
        public string AccountSet { get; set; }
        public string InterfaceCode { get; set; }
        public string IdempotencyKey { get; set; }
        public string RequestBody { get; set; }
        public string ResponseBody { get; set; }
        public string Error { get; set; }
    }

    /// <summary>
    /// WatchDog 审计：请求经中间件采集后入队，后台单线程异步追加 JSONL（按天分文件），
    /// 不阻塞请求线程（商用网关的「零数据库本地审计」同思路：不建库、文件即账）。
    /// 敏感字段脱敏（apiKey/token/password 等），body 截断 4KB；内存保留最近 200 条供 /watchdog 查询。
    /// </summary>
    public sealed class Watchdog : IDisposable
    {
        private const int RecentCapacity = 200;
        private const int BodyLimit = 4096;

        private static readonly Regex Sensitive = new Regex(
            "(\"(?:apiKey|token|password|operatorPassword|authorization)\"\\s*:\\s*\")[^\"]*(\")",
            RegexOptions.IgnoreCase | RegexOptions.Compiled);

        private readonly BlockingCollection<WatchdogEntry> _queue = new BlockingCollection<WatchdogEntry>();
        private readonly ConcurrentQueue<WatchdogEntry> _recent = new ConcurrentQueue<WatchdogEntry>();
        private readonly string _dir;
        private readonly int _slowMs;
        private readonly Thread _writer;

        public Watchdog(string dir, int slowRequestMs)
        {
            _dir = dir;
            _slowMs = slowRequestMs > 0 ? slowRequestMs : 3000;
            try { Directory.CreateDirectory(_dir); }
            catch (Exception ex) { SimpleLog.Warn("WatchDog 目录创建失败，审计只留内存：" + ex.Message); }
            _writer = new Thread(WriteLoop) { Name = "U8-Watchdog", IsBackground = true };
            _writer.Start();
        }

        public void Record(WatchdogEntry entry)
        {
            entry.Slow = entry.ElapsedMs >= _slowMs;
            entry.RequestBody = Sanitize(entry.RequestBody);
            entry.ResponseBody = Sanitize(entry.ResponseBody);
            _recent.Enqueue(entry);
            WatchdogEntry dropped;
            while (_recent.Count > RecentCapacity) _recent.TryDequeue(out dropped);
            try { _queue.Add(entry); } catch { /* 关闭中，丢弃 */ }
        }

        /// <summary>最近记录（新到旧），limit 上限 200。slowOnly=true 只看慢请求。</summary>
        public List<WatchdogEntry> Recent(int limit, bool slowOnly)
        {
            var all = _recent.ToArray();
            var list = new List<WatchdogEntry>();
            for (var i = all.Length - 1; i >= 0 && list.Count < Math.Min(limit, RecentCapacity); i--)
            {
                if (slowOnly && !all[i].Slow) continue;
                list.Add(all[i]);
            }
            return list;
        }

        private void WriteLoop()
        {
            foreach (var entry in _queue.GetConsumingEnumerable())
            {
                try
                {
                    var file = Path.Combine(_dir, "watchdog-" + DateTime.Now.ToString("yyyyMMdd") + ".jsonl");
                    File.AppendAllText(file, JsonConvert.SerializeObject(entry) + Environment.NewLine, Encoding.UTF8);
                }
                catch (Exception ex)
                {
                    SimpleLog.Warn("WatchDog 落盘失败（忽略）：" + ex.Message);
                }
            }
        }

        /// <summary>脱敏 + 截断。入参里的密钥类字段一律打码，绝不落盘明文。</summary>
        public static string Sanitize(string body)
        {
            if (string.IsNullOrEmpty(body)) return body;
            var s = Sensitive.Replace(body, "$1***$2");
            return s.Length <= BodyLimit ? s : s.Substring(0, BodyLimit) + "...(截断)";
        }

        /// <summary>从请求 JSON 里摘账套/接口编码做审计上下文（解析失败返回空，不影响业务）。</summary>
        public static void ExtractContext(string body, out string accountSet, out string interfaceCode)
        {
            accountSet = null;
            interfaceCode = null;
            if (string.IsNullOrEmpty(body)) return;
            try
            {
                var obj = JObject.Parse(body);
                accountSet = (string)obj["accountSet"];
                interfaceCode = (string)obj["interfaceCode"];
            }
            catch { /* 非 JSON body，忽略 */ }
        }

        public void Dispose()
        {
            _queue.CompleteAdding();
            _writer.Join(TimeSpan.FromSeconds(3));
            _queue.Dispose();
        }
    }
}
