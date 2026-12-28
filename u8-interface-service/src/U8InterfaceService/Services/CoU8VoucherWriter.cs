using System;
using System.Collections.Generic;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Threading;
using System.Threading.Tasks;
using U8InterfaceService.Com;
using U8InterfaceService.Infrastructure;
using U8InterfaceService.Models;
using U8InterfaceService.Options;

namespace U8InterfaceService.Services
{
    /// <summary>
    /// 真实写单：经 STA 线程池调用 U8 CO/UBAPI 组件生单（到货/拒收/采购入库/产成品入库），
    /// 由 U8 自身做校验、编码、审核流转。绝不直写 U8 表。
    ///
    /// 链路：REST 入口校验 → ConvertVbDom 按映射表转中立 DOM（请求线程，纯计算）
    ///      → 投递 STA 线程 → ProgID 晚绑定创建 COM 对象 → 登录 → 灌表头/表体 → 保存 → 取单号
    ///      → （AutoAudit 时）审核 → 释放 COM 对象。
    ///
    /// ⚠️ 未联调状态：U8.CoEnabled=false（默认）或 ProgID 未核实填写时，明确抛
    /// U8NotImplementedException，控制器返回 501，Java 回写队列置 FAILED 待核对——绝不假装成功。
    /// 联调时在测试账套逐单据核实：ProgID、登录/保存/审核方法签名、DOM 灌值方式
    /// （不同版本组件有属性赋值/集合 Add/数组传参等形态，见 FillDom 的 TODO）、单号取法，
    /// 核实后改 mappings/*.json 与本文件 FillDom/Invoke 段，再把 CoEnabled 改 true。
    /// </summary>
    public sealed class CoU8VoucherWriter : IU8VoucherWriter
    {
        private readonly U8Options _opt;
        private readonly StaThreadPool _sta;
        private readonly MappingRegistry _mappings;

        public CoU8VoucherWriter(U8Options opt, StaThreadPool sta, MappingRegistry mappings)
        {
            _opt = opt;
            _sta = sta;
            _mappings = mappings;
        }

        public async Task<string> WriteAsync(WritebackRequest req, CancellationToken ct)
        {
            VoucherMapping mapping;
            if (!_mappings.TryGet(req.InterfaceCode, out mapping))
                throw new U8NotImplementedException(
                    "单据映射未配置（" + req.InterfaceCode + "）：检查 mappings 目录，未生成任何 U8 单据");

            string progId;
            _opt.CoProgIds.TryGetValue(mapping.ProgIdKey ?? "", out progId);
            if (!_opt.CoEnabled || string.IsNullOrEmpty(progId) || progId.StartsWith("TODO", StringComparison.Ordinal))
            {
                SimpleLog.Warn(string.Format("CO 写单未联调 interface={0} bizNo={1} key={2} coEnabled={3} progId={4}",
                    req.InterfaceCode, req.BizNo, req.IdempotentKey, _opt.CoEnabled, progId));
                throw new U8NotImplementedException(string.Format(
                    "CO 写单尚未联调（{0}）：需在 U8 测试账套核实组件 ProgID 与字段映射后启用（U8.CoEnabled=true），当前未生成任何 U8 单据",
                    req.InterfaceCode));
            }

            // 纯计算在请求线程完成（必填/类型校验），坏数据不占用 STA 线程
            var dom = ConvertVbDom.ToDom(req, mapping, _opt);

            // COM 调用全部在 STA 线程：创建、灌值、保存、释放同线程
            return await _sta.ExecuteAsync("CO:" + req.InterfaceCode,
                delegate { return WriteOnSta(req, mapping, progId, dom); }).ConfigureAwait(false);
        }

        /// <summary>在 STA 线程上执行。任何 COM 对象在本方法内创建并释放。</summary>
        private string WriteOnSta(WritebackRequest req, VoucherMapping mapping, string progId, VbDomDocument dom)
        {
            object component = null;
            try
            {
                var type = Type.GetTypeFromProgID(progId, false);
                if (type == null)
                    throw new U8BusinessException(
                        "CO 组件未注册或 ProgID 不正确：" + progId + "（检查 U8 安装与 ComRegisterPaths 自动注册日志）");
                component = Activator.CreateInstance(type);
                dynamic co = component;

                // 登录：账套/操作员/密码。方法签名联调核实（常见 Login(accountSet, user, password) 形态）
                Invoke(co, mapping.LoginMethod, _opt.AccountSet, _opt.OperatorAccount, _opt.OperatorPassword);

                FillDom(co, dom);

                // 保存：返回单号或布尔，形态联调核实；失败信息透传不吞错
                var result = Invoke(co, mapping.AddMethod);
                var voucherNo = ExtractVoucherNo(co, mapping, result);
                if (string.IsNullOrEmpty(voucherNo))
                    throw new U8BusinessException("CO 保存未返回单号（" + req.InterfaceCode + " bizNo=" + req.BizNo +
                        "），请在 U8 中按备注核查是否已生单后再决定重试");

                if (_opt.AutoAudit)
                    Invoke(co, mapping.AuditMethod, voucherNo);

                SimpleLog.Info(string.Format("CO 生单成功 interface={0} bizNo={1} voucherNo={2} autoAudit={3}",
                    req.InterfaceCode, req.BizNo, voucherNo, _opt.AutoAudit));
                return voucherNo;
            }
            catch (U8BusinessException) { throw; }
            catch (COMException ex)
            {
                throw new U8BusinessException(string.Format(
                    "U8 CO 组件调用失败（{0}，HRESULT=0x{1:X8}）：{2}", req.InterfaceCode, ex.ErrorCode, ex.Message));
            }
            catch (TargetInvocationException ex)
            {
                var inner = ex.InnerException ?? ex;
                throw new U8BusinessException("U8 CO 组件业务错误（" + req.InterfaceCode + "）：" + inner.Message);
            }
            finally
            {
                ComUtil.Release(component);
            }
        }

        /// <summary>
        /// 把中立 DOM 灌进组件对象。
        /// TODO(联调核实)：不同 U8 版本/单据组件的灌值形态不同，常见三种——
        /// 1) 表头属性直接赋值 + 表体集合 Add 行对象逐字段赋值；
        /// 2) 构造 VB6 DOM 对象（表头/表体 Dictionary 形态）整体传入保存方法；
        /// 3) 数组/Recordset 传参。
        /// 当前实现按形态 1 的通用晚绑定写法占位（Head/Body 集合属性名联调核实），
        /// CoEnabled 打开前必须在测试账套逐单据验证，验证不过不要开开关。
        /// </summary>
        private static void FillDom(dynamic co, VbDomDocument dom)
        {
            foreach (var kv in dom.Head)
                SetProperty(co, kv.Key, kv.Value);

            dynamic body = GetProperty(co, "Body");
            if (body == null)
                throw new U8BusinessException("CO 组件无 Body 表体集合（灌值形态与占位实现不符，联调时改 FillDom）");
            foreach (var row in dom.Body)
            {
                dynamic line = body.Add();
                foreach (var kv in row)
                    SetProperty(line, kv.Key, kv.Value);
                ComUtil.Release(line);
            }
            ComUtil.Release(body);
        }

        private static string ExtractVoucherNo(dynamic co, VoucherMapping mapping, object addResult)
        {
            var s = addResult as string;
            if (!string.IsNullOrEmpty(s)) return s;
            var prop = GetProperty(co, mapping.VoucherNoProperty);
            return prop == null ? null : Convert.ToString(prop);
        }

        // ---- 晚绑定辅助（dynamic 调用失败时给出可读错误）----
        private static object Invoke(dynamic target, string method, params object[] args)
        {
            try
            {
                return ((object)target).GetType().InvokeMember(method,
                    BindingFlags.InvokeMethod, null, target, args);
            }
            catch (MissingMethodException)
            {
                throw new U8BusinessException("CO 组件无方法 " + method + "（方法名联调核实，改 mappings 配置）");
            }
        }

        private static object GetProperty(dynamic target, string name)
        {
            try
            {
                return ((object)target).GetType().InvokeMember(name,
                    BindingFlags.GetProperty, null, target, null);
            }
            catch (MissingMemberException) { return null; }
        }

        private static void SetProperty(dynamic target, string name, object value)
        {
            try
            {
                ((object)target).GetType().InvokeMember(name,
                    BindingFlags.SetProperty, null, target, new[] { value });
            }
            catch (MissingMemberException)
            {
                throw new U8BusinessException("CO 组件无字段 " + name + "（字段映射联调核实，改 mappings 配置）");
            }
        }
    }
}
