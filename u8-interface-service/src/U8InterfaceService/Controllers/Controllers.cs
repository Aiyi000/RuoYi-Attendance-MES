using System;
using System.Collections.Generic;
using System.Net;
using System.Net.Http;
using System.Threading;
using System.Threading.Tasks;
using System.Web.Http;
using U8InterfaceService.Infrastructure;
using U8InterfaceService.Models;
using U8InterfaceService.Options;
using U8InterfaceService.Services;

namespace U8InterfaceService.Controllers
{
    /// <summary>控制器基类：账套核对、异常到信封/状态码映射、mock 标注。契约与阶段 4 一致，未改路径与信封。</summary>
    public abstract class U8ControllerBase : ApiController
    {
        protected U8Options Opt { get { return ServiceRegistry.Options; } }

        /// <summary>请求账套与网关配置账套不一致时拒绝（防串账套生单）；配置为空时不核对（联调初期）。</summary>
        protected IHttpActionResult CheckAccountSet(string requested)
        {
            if (!string.IsNullOrEmpty(Opt.AccountSet) && !string.IsNullOrEmpty(requested)
                && !string.Equals(Opt.AccountSet, requested, StringComparison.OrdinalIgnoreCase))
                return Envelope(HttpStatusCode.BadRequest, ApiEnvelope.Fail("BAD_REQUEST",
                    string.Format("账套不一致：请求 {0}，接口网关配置 {1}", requested, Opt.AccountSet)));
            return null;
        }

        protected IHttpActionResult Wrap(object data)
        {
            return Envelope(HttpStatusCode.OK, Opt.MockMode ? ApiEnvelope.Mock(data) : ApiEnvelope.Ok(data));
        }

        protected IHttpActionResult Handle(Exception ex)
        {
            if (ex is U8NotImplementedException)
                return Envelope((HttpStatusCode)501, ApiEnvelope.Fail("NOT_IMPLEMENTED", ex.Message));
            if (ex is U8BusinessException)
                return Envelope(HttpStatusCode.BadGateway, ApiEnvelope.Fail("U8_ERROR", ex.Message));
            if (ex is TimeoutException)
                return Envelope(HttpStatusCode.GatewayTimeout, ApiEnvelope.Fail("U8_ERROR", ex.Message));
            SimpleLog.Error("接口内部错误", ex);
            return Envelope(HttpStatusCode.InternalServerError, ApiEnvelope.Fail("INTERNAL", ex.Message));
        }

        protected IHttpActionResult Envelope(HttpStatusCode status, ApiEnvelope envelope)
        {
            return ResponseMessage(Request.CreateResponse(status, envelope));
        }
    }

    /// <summary>系统类：健康检查、接口一键测试、源单查询（SQL 封装入口，interfaceCode 区分）。</summary>
    [RoutePrefix("api/Sys")]
    public sealed class SysController : U8ControllerBase
    {
        /// <summary>健康检查（免密钥，只返回状态/模式/账套/STA 队列）。</summary>
        [HttpGet, Route("Health")]
        public IHttpActionResult Health()
        {
            return Envelope(HttpStatusCode.OK, ApiEnvelope.Ok(new Dictionary<string, object>
            {
                { "status", "UP" },
                { "mode", Opt.MockMode ? "mock" : "real" },
                { "accountSet", Opt.AccountSet },
                { "coEnabled", Opt.CoEnabled },
                { "staThreads", ServiceRegistry.StaPool.ThreadCount },
                { "staQueue", ServiceRegistry.StaPool.QueueLength },
                { "time", DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss") },
            }));
        }

        /// <summary>接口配置页一键测试：Java HttpU8Client.test 调用。mock 恒通；真实模式探活只读连接。</summary>
        [HttpPost, Route("Test")]
        public async Task<IHttpActionResult> Test([FromBody] SysRequest req)
        {
            if (req == null) req = new SysRequest();
            var bad = CheckAccountSet(req.AccountSet);
            if (bad != null) return bad;
            try
            {
                var ok = await ServiceRegistry.ReadRepository.PingAsync(CancellationToken.None).ConfigureAwait(false);
                SimpleLog.Info(string.Format("接口测试 {0} 结果={1} mock={2}", req.InterfaceCode, ok, Opt.MockMode));
                return ok
                    ? Wrap(new Dictionary<string, object> { { "interfaceCode", req.InterfaceCode }, { "reachable", true } })
                    : Envelope(HttpStatusCode.BadGateway, ApiEnvelope.Fail("U8_ERROR", "只读连接探活失败"));
            }
            catch (Exception ex) { return Handle(ex); }
        }

        /// <summary>源单查询：PURCHASE_ORDER_QUERY 采购订单 / PRODUCTION_ORDER_QUERY 生产订单；销售订单二期预留 501。</summary>
        [HttpPost, Route("SqlQuery")]
        public async Task<IHttpActionResult> SqlQuery([FromBody] SysRequest req)
        {
            if (req == null) req = new SysRequest();
            var bad = CheckAccountSet(req.AccountSet);
            if (bad != null) return bad;
            try
            {
                object data;
                switch (req.InterfaceCode)
                {
                    case "PURCHASE_ORDER_QUERY":
                        data = await ServiceRegistry.ReadRepository.GetPurchaseOrdersAsync(req, CancellationToken.None).ConfigureAwait(false);
                        break;
                    case "PRODUCTION_ORDER_QUERY":
                        data = await ServiceRegistry.ReadRepository.GetProductionOrdersAsync(req, CancellationToken.None).ConfigureAwait(false);
                        break;
                    case "SALES_ORDER_QUERY":
                        throw new U8NotImplementedException("销售订单查询为二期预留，尚未实现");
                    default:
                        throw new U8BusinessException("未知源单接口编码：" + req.InterfaceCode);
                }
                return Wrap(data);
            }
            catch (Exception ex) { return Handle(ex); }
        }
    }

    /// <summary>主数据读：供应商/存货/仓库/部门/现存量（路径与 mes.sql 接口配置种子一致）。</summary>
    [RoutePrefix("api")]
    public sealed class MasterDataController : U8ControllerBase
    {
        [HttpGet, Route("Vendor/Get")]
        public Task<IHttpActionResult> Vendors(string accountSet = null)
        {
            return Guard(accountSet, async delegate
            {
                return Wrap(await ServiceRegistry.ReadRepository.GetVendorsAsync(CancellationToken.None).ConfigureAwait(false));
            });
        }

        [HttpGet, Route("Inventory/Get")]
        public Task<IHttpActionResult> Materials(string accountSet = null)
        {
            return Guard(accountSet, async delegate
            {
                return Wrap(await ServiceRegistry.ReadRepository.GetMaterialsAsync(CancellationToken.None).ConfigureAwait(false));
            });
        }

        [HttpGet, Route("Warehouse/Get")]
        public Task<IHttpActionResult> Warehouses(string accountSet = null)
        {
            return Guard(accountSet, async delegate
            {
                return Wrap(await ServiceRegistry.ReadRepository.GetWarehousesAsync(CancellationToken.None).ConfigureAwait(false));
            });
        }

        [HttpGet, Route("Department/Get")]
        public Task<IHttpActionResult> Departments(string accountSet = null)
        {
            return Guard(accountSet, async delegate
            {
                return Wrap(await ServiceRegistry.ReadRepository.GetDepartmentsAsync(CancellationToken.None).ConfigureAwait(false));
            });
        }

        [HttpGet, Route("Inventory/GetCurrentStock")]
        public Task<IHttpActionResult> CurrentStock(string accountSet = null, string invCode = null, string whCode = null)
        {
            return Guard(accountSet, async delegate
            {
                return Wrap(await ServiceRegistry.ReadRepository
                    .GetCurrentStockAsync(invCode, whCode, CancellationToken.None).ConfigureAwait(false));
            });
        }

        private async Task<IHttpActionResult> Guard(string accountSet, Func<Task<IHttpActionResult>> body)
        {
            var bad = CheckAccountSet(accountSet);
            if (bad != null) return bad;
            try { return await body().ConfigureAwait(false); }
            catch (Exception ex) { return Handle(ex); }
        }
    }

    /// <summary>
    /// 回写生单：到货/拒收/采购入库/产成品入库（销售出库二期 501）。
    /// 幂等：X-Idempotency-Key 头优先、body idempotentKey 兜底；同键已生成直接返回原单号。
    /// REST 入口只做参数校验，COM 调用经 STA 线程池（见 CoU8VoucherWriter）。
    /// </summary>
    [RoutePrefix("api")]
    public sealed class WritebackController : U8ControllerBase
    {
        [HttpPost, Route("PurchaseArrivalVoucher/Add")]
        public Task<IHttpActionResult> Arrival([FromBody] WritebackRequest req) { return Write(req); }

        [HttpPost, Route("PurchaseRejectVoucher/Add")]
        public Task<IHttpActionResult> Reject([FromBody] WritebackRequest req) { return Write(req); }

        [HttpPost, Route("PurchaseInVoucher/Add")]
        public Task<IHttpActionResult> PurchaseIn([FromBody] WritebackRequest req) { return Write(req); }

        [HttpPost, Route("ProductInVoucher/Add")]
        public Task<IHttpActionResult> ProductIn([FromBody] WritebackRequest req) { return Write(req); }

        [HttpPost, Route("SaleOutVoucher/Add")]
        public IHttpActionResult SaleOut()
        {
            return Envelope((HttpStatusCode)501,
                ApiEnvelope.Fail("NOT_IMPLEMENTED", "销售出库回写为二期预留，尚未实现"));
        }

        private async Task<IHttpActionResult> Write(WritebackRequest req)
        {
            if (req == null) req = new WritebackRequest();
            var bad = CheckAccountSet(req.AccountSet);
            if (bad != null) return bad;

            // 幂等键双通道：头优先（商用网关惯例），body 兜底兼容旧 Java
            IEnumerable<string> headerValues;
            var headerKey = Request.Headers.TryGetValues("X-Idempotency-Key", out headerValues)
                ? string.Join("", headerValues) : null;
            var key = !string.IsNullOrWhiteSpace(headerKey) ? headerKey.Trim() : req.IdempotentKey;
            if (!string.IsNullOrWhiteSpace(headerKey) && !string.IsNullOrWhiteSpace(req.IdempotentKey)
                && headerKey.Trim() != req.IdempotentKey)
                SimpleLog.Warn("幂等键头与 body 不一致，以头为准 header=" + headerKey + " body=" + req.IdempotentKey);
            req.IdempotentKey = key;

            if (string.IsNullOrWhiteSpace(key) || req.Lines == null || req.Lines.Count == 0)
                return Envelope(HttpStatusCode.BadRequest,
                    ApiEnvelope.Fail("BAD_REQUEST", "幂等键（X-Idempotency-Key 头或 idempotentKey）与 lines 必填"));

            string existed;
            if (ServiceRegistry.Idempotency.TryGet(key, out existed))
            {
                SimpleLog.Info("幂等命中 key=" + key + " voucherNo=" + existed);
                return Envelope(HttpStatusCode.OK,
                    Opt.MockMode ? ApiEnvelope.Mock(null, existed) : ApiEnvelope.Ok(null, existed));
            }
            try
            {
                SimpleLog.Info(string.Format("回写生单 interface={0} bizNo={1} key={2} lines={3} mock={4}",
                    req.InterfaceCode, req.BizNo, key, req.Lines.Count, Opt.MockMode));
                var voucherNo = await ServiceRegistry.VoucherWriter
                    .WriteAsync(req, CancellationToken.None).ConfigureAwait(false);
                ServiceRegistry.Idempotency.Save(key, voucherNo);
                return Envelope(HttpStatusCode.OK,
                    Opt.MockMode ? ApiEnvelope.Mock(null, voucherNo) : ApiEnvelope.Ok(null, voucherNo));
            }
            catch (Exception ex)
            {
                SimpleLog.Error(string.Format("回写失败 interface={0} bizNo={1} key={2}",
                    req.InterfaceCode, req.BizNo, key), ex);
                return Handle(ex);
            }
        }
    }

    /// <summary>WatchDog 监控：最近请求审计（需鉴权）。?limit=50&amp;slowOnly=true。完整账在 logs/watchdog/*.jsonl。</summary>
    public sealed class WatchdogController : U8ControllerBase
    {
        [HttpGet, Route("watchdog")]
        public IHttpActionResult Recent(int limit = 50, bool slowOnly = false)
        {
            var entries = ServiceRegistry.Watchdog.Recent(limit, slowOnly);
            return Envelope(HttpStatusCode.OK, ApiEnvelope.Ok(new Dictionary<string, object>
            {
                { "count", entries.Count },
                { "staQueue", ServiceRegistry.StaPool.QueueLength },
                { "entries", entries },
            }));
        }
    }
}
