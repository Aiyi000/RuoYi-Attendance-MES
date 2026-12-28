using System;
using System.Collections.Concurrent;
using System.IO;
using System.Text;
using Newtonsoft.Json;
using Newtonsoft.Json.Linq;
using U8InterfaceService.Infrastructure;

namespace U8InterfaceService.Services
{
    /// <summary>
    /// 幂等存储实现：内存字典 + JSONL 文件追加（每行 {key, voucherNo, time}），启动时回放恢复。
    /// 写文件失败只告警不阻断生单（内存里仍有记录）；但生产要监控该文件所在磁盘，
    /// 文件丢失意味着重启后同键重发可能重复生单——最终保险是按 BizNo 查 U8 单据备注（联调项）。
    /// </summary>
    public sealed class FileIdempotencyStore : IIdempotencyStore
    {
        private readonly ConcurrentDictionary<string, string> _map = new ConcurrentDictionary<string, string>();
        private readonly string _file;
        private readonly object _writeLock = new object();

        public FileIdempotencyStore(string file)
        {
            _file = string.IsNullOrEmpty(file) ? null : file;
            if (_file == null)
            {
                SimpleLog.Warn("幂等存储为纯内存模式（U8.IdempotencyFile 为空），重启后记录丢失");
                return;
            }
            try
            {
                var dir = Path.GetDirectoryName(_file);
                if (!string.IsNullOrEmpty(dir)) Directory.CreateDirectory(dir);
                if (File.Exists(_file))
                {
                    var count = 0;
                    foreach (var line in File.ReadAllLines(_file, Encoding.UTF8))
                    {
                        if (string.IsNullOrWhiteSpace(line)) continue;
                        try
                        {
                            var obj = JObject.Parse(line);
                            var key = (string)obj["key"];
                            var no = (string)obj["voucherNo"];
                            if (!string.IsNullOrEmpty(key) && !string.IsNullOrEmpty(no))
                            {
                                _map[key] = no;
                                count++;
                            }
                        }
                        catch { /* 坏行跳过，不阻塞启动 */ }
                    }
                    SimpleLog.Info("幂等记录已恢复 " + count + " 条：" + _file);
                }
            }
            catch (Exception ex)
            {
                SimpleLog.Warn("幂等文件读取失败，退化为内存模式：" + ex.Message);
            }
        }

        public bool TryGet(string key, out string voucherNo)
        {
            return _map.TryGetValue(key, out voucherNo);
        }

        public void Save(string key, string voucherNo)
        {
            _map[key] = voucherNo;
            if (_file == null) return;
            lock (_writeLock)
            {
                try
                {
                    var line = JsonConvert.SerializeObject(new
                    {
                        key = key,
                        voucherNo = voucherNo,
                        time = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss"),
                    });
                    File.AppendAllText(_file, line + Environment.NewLine, Encoding.UTF8);
                }
                catch (Exception ex)
                {
                    SimpleLog.Error("幂等记录落盘失败 key=" + key + "（内存中已保存，重启可能重复生单）", ex);
                }
            }
        }
    }
}
