using System;
using System.Collections.Generic;
using System.Configuration;

namespace U8InterfaceService.Options
{
    /// <summary>
    /// U8 接口网关配置：App.config 的 appSettings（键 U8.*），环境变量 U8__* 优先覆盖
    /// （沿用阶段 4 的 U8__ApiKey 等命名，Java 侧对照见 README）。真实密钥只放服务器本地/环境变量。
    /// </summary>
    public sealed class U8Options
    {
        /// <summary>OWIN 自宿主监听地址，如 http://+:8088（+ 表示所有网卡，需管理员或 netsh urlacl，见 README）。</summary>
        public string ListenUrl { get; set; }
        /// <summary>true=模拟模式：读演示数据、写 MOCK- 单号、信封 code=MOCK。生产必须 false。</summary>
        public bool MockMode { get; set; }
        /// <summary>接口密钥，与 Java 侧 MES_U8_API_KEY 同值。</summary>
        public string ApiKey { get; set; }
        /// <summary>鉴权头模式：Any（X-U8-Token / X-Api-Key 任一匹配）/ X-U8-Token / X-Api-Key。</summary>
        public string AuthHeader { get; set; }
        /// <summary>账套标识（与 Java MES_U8_ACCOUNT_SET 一致，仅核对，不一致拒绝，防串账套）。</summary>
        public string AccountSet { get; set; }
        /// <summary>U8 操作员账号：CO 写单以此身份登录，单据制单人即此人。</summary>
        public string OperatorAccount { get; set; }
        public string OperatorPassword { get; set; }
        /// <summary>账套库只读连接串（专用只读账号，只授 SELECT；写单绝不走 SQL）。</summary>
        public string ReadOnlyConnectionString { get; set; }
        /// <summary>生单后是否自动审核（与工厂审核策略一致，默认人工审核）。</summary>
        public bool AutoAudit { get; set; }
        /// <summary>CO 写单总开关。false（默认）时回写返回 501 NOT_IMPLEMENTED，绝不假装成功。</summary>
        public bool CoEnabled { get; set; }
        /// <summary>各单据 CO 组件 ProgID（键 PurchaseArrival/PurchaseReject/PurchaseIn/ProductIn），联调核实后填。</summary>
        public Dictionary<string, string> CoProgIds { get; set; }
        /// <summary>启动时自动 regsvr32 的 COM 组件路径（分号分隔，可空）。</summary>
        public string ComRegisterPaths { get; set; }
        /// <summary>STA 线程池线程数（COM 调用专用）。</summary>
        public int StaThreadCount { get; set; }
        /// <summary>单次 COM 调用超时秒数（超时只放弃等待，COM 调用本身无法强杀，见 StaThreadPool 注释）。</summary>
        public int StaTimeoutSeconds { get; set; }
        /// <summary>WatchDog JSONL 落盘目录（相对 exe 目录）。</summary>
        public string WatchdogDir { get; set; }
        /// <summary>慢请求阈值毫秒，超过在审计记录标 slow=true。</summary>
        public int SlowRequestMs { get; set; }
        /// <summary>幂等记录文件（JSONL）；空=纯内存。</summary>
        public string IdempotencyFile { get; set; }
        /// <summary>单据字段映射目录（相对 exe 目录）。</summary>
        public string MappingDir { get; set; }

        public static U8Options Load()
        {
            var o = new U8Options
            {
                ListenUrl = Get("ListenUrl", "http://+:8088"),
                MockMode = GetBool("MockMode", true),
                ApiKey = Get("ApiKey", ""),
                AuthHeader = Get("AuthHeader", "Any"),
                AccountSet = Get("AccountSet", ""),
                OperatorAccount = Get("OperatorAccount", ""),
                OperatorPassword = Get("OperatorPassword", ""),
                ReadOnlyConnectionString = Get("ReadOnlyConnectionString", ""),
                AutoAudit = GetBool("AutoAudit", false),
                CoEnabled = GetBool("CoEnabled", false),
                ComRegisterPaths = Get("ComRegisterPaths", ""),
                StaThreadCount = GetInt("StaThreadCount", 4),
                StaTimeoutSeconds = GetInt("StaTimeoutSeconds", 120),
                WatchdogDir = Get("WatchdogDir", "logs/watchdog"),
                SlowRequestMs = GetInt("SlowRequestMs", 3000),
                IdempotencyFile = Get("IdempotencyFile", "data/idempotency.jsonl"),
                MappingDir = Get("MappingDir", "mappings"),
                CoProgIds = new Dictionary<string, string>(),
            };
            foreach (var key in new[] { "PurchaseArrival", "PurchaseReject", "PurchaseIn", "ProductIn" })
                o.CoProgIds[key] = Get("CoProgId." + key, "");
            return o;
        }

        /// <summary>环境变量 U8__Xxx 优先，其次 App.config 的 U8.Xxx，最后默认值。</summary>
        private static string Get(string name, string def)
        {
            var env = Environment.GetEnvironmentVariable("U8__" + name.Replace(".", "__"));
            if (!string.IsNullOrEmpty(env)) return env;
            var cfg = ConfigurationManager.AppSettings["U8." + name];
            return string.IsNullOrEmpty(cfg) ? def : cfg;
        }

        private static bool GetBool(string name, bool def)
        {
            bool v;
            return bool.TryParse(Get(name, null), out v) ? v : def;
        }

        private static int GetInt(string name, int def)
        {
            int v;
            return int.TryParse(Get(name, null), out v) && v > 0 ? v : def;
        }
    }
}
