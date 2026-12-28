using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using Newtonsoft.Json.Linq;
using U8InterfaceService.Infrastructure;
using U8InterfaceService.Models;
using U8InterfaceService.Options;
using U8InterfaceService.Services;

namespace U8InterfaceService.Com
{
    /// <summary>
    /// U8 单据 DOM 的中立表示：表头字段字典 + 表体行字典列表。
    /// 真实 CO 组件吃的是 VB6 DOM 对象（表头/表体结构），ConvertVBDom 先把 Java 的 JSON 请求
    /// 按映射表转成这个中立 DOM，CoU8VoucherWriter 再在 STA 线程上把它灌进组件对象——
    /// 映射逻辑与 COM 调用解耦，映射可在没有 U8 的机器上单测/核对。
    /// </summary>
    public sealed class VbDomDocument
    {
        public string InterfaceCode { get; set; }
        public Dictionary<string, object> Head { get; set; }
        public List<Dictionary<string, object>> Body { get; set; }

        public VbDomDocument()
        {
            Head = new Dictionary<string, object>();
            Body = new List<Dictionary<string, object>>();
        }
    }

    /// <summary>一条字段映射：来源（请求字段/常量）→ U8 单据字段。</summary>
    public sealed class FieldMapping
    {
        /// <summary>来源：vendorCode/whCode/bizNo/idempotentKey/accountSet/operator/today（表头）或 invCode/qty/sourceOrderNo/sourceLineNo（表体）；以 const: 开头为常量。</summary>
        public string Source { get; set; }
        /// <summary>U8 单据字段名（如 cVenCode/cWhCode/cInvCode/iQuantity），联调时按单据模板核实。</summary>
        public string Target { get; set; }
        /// <summary>string / decimal / int / date / bool。</summary>
        public string Type { get; set; }
        public bool Required { get; set; }
        /// <summary>来源为空时填的默认值（可空）。</summary>
        public string Default { get; set; }
    }

    /// <summary>一份单据映射配置（mappings/*.json 一单据一文件）。</summary>
    public sealed class VoucherMapping
    {
        public string InterfaceCode { get; set; }
        /// <summary>App.config 中 ProgID 的键名（PurchaseArrival 等）。</summary>
        public string ProgIdKey { get; set; }
        /// <summary>CO 组件登录/保存/审核方法名（晚绑定），联调时按组件文档核实。</summary>
        public string LoginMethod { get; set; }
        public string AddMethod { get; set; }
        public string AuditMethod { get; set; }
        /// <summary>保存成功后从组件对象取单号的属性名（联调核实）。</summary>
        public string VoucherNoProperty { get; set; }
        public List<FieldMapping> Head { get; set; }
        public List<FieldMapping> Body { get; set; }

        public VoucherMapping()
        {
            LoginMethod = "Login";
            AddMethod = "Add";
            AuditMethod = "Audit";
            VoucherNoProperty = "VoucherNo";
            Head = new List<FieldMapping>();
            Body = new List<FieldMapping>();
        }
    }

    /// <summary>
    /// 映射表加载：启动时读 MappingDir 下 *.json（每单据一份），按 interfaceCode 索引。
    /// 文件缺失/解析失败只告警——对应单据回写时明确报 NOT_IMPLEMENTED，不带病生单。
    /// </summary>
    public sealed class MappingRegistry
    {
        private readonly Dictionary<string, VoucherMapping> _byCode =
            new Dictionary<string, VoucherMapping>(StringComparer.OrdinalIgnoreCase);

        public MappingRegistry(string mappingDir)
        {
            if (!Directory.Exists(mappingDir))
            {
                SimpleLog.Warn("单据映射目录不存在：" + mappingDir + "（CO 写单将全部返回 NOT_IMPLEMENTED）");
                return;
            }
            foreach (var file in Directory.GetFiles(mappingDir, "*.json"))
            {
                try
                {
                    var m = Parse(File.ReadAllText(file));
                    if (string.IsNullOrEmpty(m.InterfaceCode))
                    {
                        SimpleLog.Warn("映射文件缺 interfaceCode，已跳过：" + file);
                        continue;
                    }
                    _byCode[m.InterfaceCode] = m;
                    SimpleLog.Info(string.Format("单据映射已加载 {0}（表头 {1} 字段/表体 {2} 字段）{3}",
                        m.InterfaceCode, m.Head.Count, m.Body.Count, Path.GetFileName(file)));
                }
                catch (Exception ex)
                {
                    SimpleLog.Error("单据映射解析失败，已跳过：" + file, ex);
                }
            }
        }

        public bool TryGet(string interfaceCode, out VoucherMapping mapping)
        {
            return _byCode.TryGetValue(interfaceCode ?? "", out mapping);
        }

        private static VoucherMapping Parse(string json)
        {
            var obj = JObject.Parse(json);
            var m = new VoucherMapping
            {
                InterfaceCode = (string)obj["interfaceCode"],
                ProgIdKey = (string)obj["progIdKey"],
                LoginMethod = (string)obj["loginMethod"] ?? "Login",
                AddMethod = (string)obj["addMethod"] ?? "Add",
                AuditMethod = (string)obj["auditMethod"] ?? "Audit",
                VoucherNoProperty = (string)obj["voucherNoProperty"] ?? "VoucherNo",
                Head = ParseFields(obj["head"] as JArray),
                Body = ParseFields(obj["body"] as JArray),
            };
            return m;
        }

        private static List<FieldMapping> ParseFields(JArray arr)
        {
            var list = new List<FieldMapping>();
            if (arr == null) return list;
            foreach (var item in arr.OfType<JObject>())
            {
                list.Add(new FieldMapping
                {
                    Source = (string)item["source"],
                    Target = (string)item["target"],
                    Type = (string)item["type"] ?? "string",
                    Required = (bool?)item["required"] ?? false,
                    Default = (string)item["default"],
                });
            }
            return list;
        }
    }

    /// <summary>
    /// ConvertVBDom：JSON 请求 → U8 单据 DOM（映射表驱动）。
    /// 必填校验与类型转换在这里完成，校验不过抛 U8BusinessException（Java 队列置 FAILED 且原因可读），
    /// 不把坏数据喂给 COM 组件。字段名/必填口径以 mappings/*.json 为准，联调时按单据模板改 JSON 不改代码。
    /// </summary>
    public static class ConvertVbDom
    {
        public static VbDomDocument ToDom(WritebackRequest req, VoucherMapping mapping, U8Options opt)
        {
            var doc = new VbDomDocument { InterfaceCode = req.InterfaceCode };
            foreach (var f in mapping.Head)
            {
                var value = ConvertValue(HeadSource(req, opt, f.Source), f);
                if (value != null) doc.Head[f.Target] = value;
            }
            for (var i = 0; i < req.Lines.Count; i++)
            {
                var row = new Dictionary<string, object>();
                foreach (var f in mapping.Body)
                {
                    var value = ConvertValue(LineSource(req.Lines[i], f.Source), f);
                    if (value != null) row[f.Target] = value;
                }
                doc.Body.Add(row);
            }
            return doc;
        }

        private static object HeadSource(WritebackRequest req, U8Options opt, string source)
        {
            if (source == null) return null;
            if (source.StartsWith("const:", StringComparison.Ordinal)) return source.Substring(6);
            switch (source)
            {
                case "vendorCode": return req.VendorCode;
                case "whCode": return req.WhCode;
                case "bizNo": return req.BizNo;
                case "idempotentKey": return req.IdempotentKey;
                case "accountSet": return req.AccountSet;
                case "operator": return opt.OperatorAccount;
                case "today": return DateTime.Now.ToString("yyyy-MM-dd");
                default:
                    throw new U8BusinessException("映射表头来源未知：" + source + "（检查 mappings 配置）");
            }
        }

        private static object LineSource(WritebackLine line, string source)
        {
            if (source == null) return null;
            if (source.StartsWith("const:", StringComparison.Ordinal)) return source.Substring(6);
            switch (source)
            {
                case "invCode": return line.InvCode;
                case "qty": return line.Qty;
                case "sourceOrderNo": return line.SourceOrderNo;
                case "sourceLineNo": return line.SourceLineNo;
                default:
                    throw new U8BusinessException("映射表体来源未知：" + source + "（检查 mappings 配置）");
            }
        }

        private static object ConvertValue(object raw, FieldMapping f)
        {
            var empty = raw == null || (raw is string && string.IsNullOrWhiteSpace((string)raw));
            if (empty && !string.IsNullOrEmpty(f.Default)) { raw = f.Default; empty = false; }
            if (empty)
            {
                if (f.Required)
                    throw new U8BusinessException(string.Format(
                        "单据必填字段缺失：{0}（来源 {1}），请核对协同平台数据与 mappings 配置", f.Target, f.Source));
                return null;
            }
            try
            {
                switch ((f.Type ?? "string").ToLowerInvariant())
                {
                    case "decimal": return Convert.ToDecimal(raw);
                    case "int": return Convert.ToInt32(raw);
                    case "bool": return Convert.ToBoolean(raw);
                    case "date": return Convert.ToDateTime(raw);
                    default: return Convert.ToString(raw);
                }
            }
            catch (Exception ex)
            {
                throw new U8BusinessException(string.Format(
                    "字段 {0} 类型转换失败（值={1}，目标类型={2}）：{3}", f.Target, raw, f.Type, ex.Message));
            }
        }
    }
}
