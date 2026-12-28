package org.dromara.mes.web;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.mes.domain.*;
import org.dromara.mes.model.MesCommands;
import org.dromara.mes.service.MesService;
import org.dromara.mes.u8.U8Data;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * MES + 供应商协同 REST 控制器（/mes/**）。
 * 权限码 mes:<资源>:<动作>；供应商隔离在服务层强制（MesScopeService）。
 */
@Tag(name = "MES - U8 Production Collaboration", description = "轻量MES工单+供应商协同（U8适配层模拟模式）")
@RestController
@RequestMapping("/mes")
public class MesController {

    private final MesService service;

    public MesController(MesService service) {
        this.service = service;
    }

    // ---------- 看板 ----------
    @Operation(summary = "生产看板")
    @SaCheckPermission("mes:dashboard:read")
    @GetMapping("/dashboard")
    public R<Map<String, Object>> dashboard() { return R.ok(service.dashboard()); }

    // ---------- 主数据 ----------
    @Operation(summary = "同步主数据（供应商/存货/仓库/现存量）")
    @SaCheckPermission("mes:master:sync")
    @Log(title = "MES-同步主数据", businessType = BusinessType.OTHER)
    @PostMapping("/master/sync")
    public R<Map<String, Integer>> syncMaster() { return R.ok(service.syncMasterData()); }

    @Operation(summary = "供应商列表")
    @SaCheckPermission("mes:supplier:read")
    @GetMapping("/suppliers")
    public R<List<Supplier>> suppliers() { return R.ok(service.listSuppliers()); }

    @Operation(summary = "绑定供应商账号")
    @SaCheckPermission("mes:supplier:write")
    @Log(title = "MES-绑定供应商账号", businessType = BusinessType.UPDATE)
    @PostMapping("/suppliers/bind-user")
    public R<Void> bindSupplierUser(@Valid @RequestBody MesCommands.BindSupplierUser cmd) {
        service.bindSupplierUser(cmd);
        return R.ok();
    }

    @Operation(summary = "存货档案")
    @SaCheckPermission("mes:material:read")
    @GetMapping("/materials")
    public R<List<Material>> materials(@RequestParam(required = false) String keyword) {
        return R.ok(service.listMaterials(keyword));
    }

    @Operation(summary = "仓库列表")
    @SaCheckPermission("mes:material:read")
    @GetMapping("/warehouses")
    public R<List<Warehouse>> warehouses() { return R.ok(service.listWarehouses()); }

    @Operation(summary = "U8现存量")
    @SaCheckPermission("mes:stock:read")
    @GetMapping("/stock")
    public R<List<StockSnapshot>> stock(@RequestParam(required = false) String keyword) {
        return R.ok(service.listStock(keyword));
    }

    // ---------- 采购订单 / 送货 ----------
    @Operation(summary = "同步采购订单")
    @SaCheckPermission("mes:purchase:sync")
    @Log(title = "MES-同步采购订单", businessType = BusinessType.OTHER)
    @PostMapping("/purchase-orders/sync")
    public R<Integer> syncPurchaseOrders() { return R.ok(service.syncPurchaseOrders()); }

    @Operation(summary = "采购订单列表")
    @SaCheckPermission("mes:purchase:read")
    @GetMapping("/purchase-orders")
    public R<List<PurchaseOrder>> purchaseOrders(@RequestParam(required = false) String acceptStatus,
                                                 @RequestParam(required = false) String keyword) {
        return R.ok(service.listPurchaseOrders(acceptStatus, keyword));
    }

    @Operation(summary = "采购订单详情")
    @SaCheckPermission("mes:purchase:read")
    @GetMapping("/purchase-orders/{id}")
    public R<Map<String, Object>> purchaseOrder(@PathVariable Long id) {
        return R.ok(service.getPurchaseOrder(id));
    }

    @Operation(summary = "供应商接单/拒单")
    @SaCheckPermission("mes:purchase:accept")
    @Log(title = "MES-供应商接单", businessType = BusinessType.UPDATE)
    @PostMapping("/purchase-orders/{id}/accept")
    public R<Void> accept(@PathVariable Long id, @Valid @RequestBody MesCommands.AcceptOrder cmd) {
        service.acceptPurchaseOrder(id, cmd.accepted());
        return R.ok();
    }

    @Operation(summary = "创建送货单（分批送货）")
    @SaCheckPermission("mes:delivery:write")
    @Log(title = "MES-创建送货单", businessType = BusinessType.INSERT)
    @PostMapping("/deliveries")
    public R<Delivery> createDelivery(@Valid @RequestBody MesCommands.CreateDelivery cmd) {
        return R.ok(service.createDelivery(cmd));
    }

    @Operation(summary = "送货单列表")
    @SaCheckPermission("mes:delivery:read")
    @GetMapping("/deliveries")
    public R<List<Delivery>> deliveries(@RequestParam(required = false) String status,
                                        @RequestParam(required = false) String keyword) {
        return R.ok(service.listDeliveries(status, keyword));
    }

    @Operation(summary = "送货单详情")
    @SaCheckPermission("mes:delivery:read")
    @GetMapping("/deliveries/{id}")
    public R<Map<String, Object>> delivery(@PathVariable Long id) {
        return R.ok(service.getDelivery(id));
    }

    @Operation(summary = "送货单/物料标签打印数据")
    @SaCheckPermission("mes:delivery:print")
    @GetMapping("/deliveries/{id}/print")
    public R<Map<String, Object>> printDelivery(@PathVariable Long id) {
        return R.ok(service.printDelivery(id));
    }

    @Operation(summary = "在途物料")
    @SaCheckPermission("mes:delivery:read")
    @GetMapping("/in-transit")
    public R<List<Map<String, Object>>> inTransit() { return R.ok(service.inTransit()); }

    // ---------- 收货 / 质检 / 入库 ----------
    @Operation(summary = "扫码收货")
    @SaCheckPermission("mes:receipt:write")
    @Log(title = "MES-扫码收货", businessType = BusinessType.INSERT)
    @PostMapping("/receipts")
    public R<Receipt> receive(@Valid @RequestBody MesCommands.Receive cmd) {
        return R.ok(service.receive(cmd));
    }

    @Operation(summary = "收货单列表")
    @SaCheckPermission("mes:receipt:read")
    @GetMapping("/receipts")
    public R<List<Receipt>> receipts(@RequestParam(required = false) String status) {
        return R.ok(service.listReceipts(status));
    }

    @Operation(summary = "收货单详情")
    @SaCheckPermission("mes:receipt:read")
    @GetMapping("/receipts/{id}")
    public R<Map<String, Object>> receipt(@PathVariable Long id) {
        return R.ok(service.getReceipt(id));
    }

    @Operation(summary = "来料质检")
    @SaCheckPermission("mes:quality:write")
    @Log(title = "MES-来料质检", businessType = BusinessType.UPDATE)
    @PostMapping("/quality/incoming")
    public R<QualityInspection> inspectIncoming(@Valid @RequestBody MesCommands.InspectIncoming cmd) {
        return R.ok(service.inspectIncoming(cmd));
    }

    @Operation(summary = "采购入库（分批）")
    @SaCheckPermission("mes:inbound:write")
    @Log(title = "MES-采购入库", businessType = BusinessType.INSERT)
    @PostMapping("/inbound/purchase")
    public R<InboundRecord> inboundPurchase(@Valid @RequestBody MesCommands.Inbound cmd) {
        return R.ok(service.inboundPurchase(cmd));
    }

    @Operation(summary = "到货台账")
    @SaCheckPermission("mes:ledger:read")
    @GetMapping("/ledger")
    public R<List<Map<String, Object>>> ledger() { return R.ok(service.ledger()); }

    @Operation(summary = "单据对账")
    @SaCheckPermission("mes:ledger:read")
    @GetMapping("/reconciliation")
    public R<Map<String, Object>> reconciliation() { return R.ok(service.reconciliation()); }

    // ---------- 回写队列 ----------
    @Operation(summary = "收货/回写队列")
    @SaCheckPermission("mes:queue:read")
    @GetMapping("/writeback-queue")
    public R<List<WritebackQueue>> queue(@RequestParam(required = false) String status) {
        return R.ok(service.listQueue(status));
    }

    @Operation(summary = "回写失败重试")
    @SaCheckPermission("mes:queue:write")
    @Log(title = "MES-回写重试", businessType = BusinessType.UPDATE)
    @PostMapping("/writeback-queue/{id}/retry")
    public R<Void> retry(@PathVariable Long id) {
        service.retryQueue(id);
        return R.ok();
    }

    @Operation(summary = "按送货单核对整单回写")
    @SaCheckPermission("mes:queue:write")
    @Log(title = "MES-核对整单回写", businessType = BusinessType.UPDATE)
    @PostMapping("/writeback-queue/reconcile")
    public R<Integer> reconcile(@RequestParam String deliveryNo) {
        return R.ok(service.reconcileDelivery(deliveryNo));
    }

    @Operation(summary = "立即处理回写队列")
    @SaCheckPermission("mes:queue:write")
    @PostMapping("/writeback-queue/process")
    public R<Integer> processQueue() { return R.ok(service.processQueue()); }

    // ---------- 工艺路线 / 工单 ----------
    @Operation(summary = "工艺路线列表")
    @SaCheckPermission("mes:route:read")
    @GetMapping("/process-routes")
    public R<List<ProcessRoute>> routes() { return R.ok(service.listRoutes()); }

    @Operation(summary = "工艺路线详情")
    @SaCheckPermission("mes:route:read")
    @GetMapping("/process-routes/{id}")
    public R<Map<String, Object>> route(@PathVariable Long id) {
        return R.ok(service.getRoute(id));
    }

    @Operation(summary = "维护工艺路线")
    @SaCheckPermission("mes:route:write")
    @Log(title = "MES-维护工艺路线", businessType = BusinessType.UPDATE)
    @PostMapping("/process-routes")
    public R<ProcessRoute> saveRoute(@Valid @RequestBody MesCommands.SaveRoute cmd) {
        return R.ok(service.saveRoute(cmd));
    }

    @Operation(summary = "从U8下发生产订单")
    @SaCheckPermission("mes:work-order:sync")
    @Log(title = "MES-U8下发工单", businessType = BusinessType.OTHER)
    @PostMapping("/work-orders/sync")
    public R<Integer> syncWorkOrders() { return R.ok(service.syncProductionOrders()); }

    @Operation(summary = "工单中心")
    @SaCheckPermission("mes:work-order:read")
    @GetMapping("/work-orders")
    public R<List<WorkOrder>> workOrders(@RequestParam(required = false) String status,
                                         @RequestParam(required = false) String keyword) {
        return R.ok(service.listWorkOrders(status, keyword));
    }

    @Operation(summary = "工单详情（工序/质检/追溯）")
    @SaCheckPermission("mes:work-order:read")
    @GetMapping("/work-orders/{id}")
    public R<Map<String, Object>> workOrder(@PathVariable Long id) {
        return R.ok(service.getWorkOrder(id));
    }

    @Operation(summary = "工序报工")
    @SaCheckPermission("mes:report:write")
    @Log(title = "MES-工序报工", businessType = BusinessType.INSERT)
    @PostMapping("/work-reports")
    public R<WorkReport> report(@Valid @RequestBody MesCommands.ReportWork cmd) {
        return R.ok(service.reportWork(cmd));
    }

    @Operation(summary = "过程质检")
    @SaCheckPermission("mes:quality:write")
    @Log(title = "MES-过程质检", businessType = BusinessType.INSERT)
    @PostMapping("/quality/process")
    public R<QualityInspection> inspectProcess(@Valid @RequestBody MesCommands.InspectProcess cmd) {
        return R.ok(service.inspectProcess(cmd));
    }

    @Operation(summary = "产成品分批入库")
    @SaCheckPermission("mes:inbound:write")
    @Log(title = "MES-产成品入库", businessType = BusinessType.INSERT)
    @PostMapping("/inbound/product")
    public R<InboundRecord> productInbound(@Valid @RequestBody MesCommands.ProductInbound cmd) {
        return R.ok(service.productInbound(cmd));
    }

    @Operation(summary = "工单加急/异常标记")
    @SaCheckPermission("mes:work-order:write")
    @Log(title = "MES-工单标记", businessType = BusinessType.UPDATE)
    @PostMapping("/work-orders/{id}/flags")
    public R<Void> flags(@PathVariable Long id,
                         @RequestParam(required = false) Boolean urgent,
                         @RequestParam(required = false) Boolean abnormal) {
        service.setWorkOrderFlags(id, urgent, abnormal);
        return R.ok();
    }

    @Operation(summary = "工单标签打印数据")
    @SaCheckPermission("mes:work-order:print")
    @GetMapping("/work-orders/{id}/label")
    public R<Map<String, Object>> label(@PathVariable Long id) {
        return R.ok(service.printWorkOrderLabel(id));
    }

    // ---------- U8 接口配置 ----------
    @Operation(summary = "U8接口配置列表")
    @SaCheckPermission("mes:u8-config:read")
    @GetMapping("/u8-interfaces")
    public R<List<U8InterfaceConfig>> interfaces() { return R.ok(service.listInterfaceConfigs()); }

    @Operation(summary = "保存U8接口配置")
    @SaCheckPermission("mes:u8-config:write")
    @Log(title = "MES-U8接口配置", businessType = BusinessType.UPDATE)
    @PutMapping("/u8-interfaces")
    public R<Void> saveInterface(@Valid @RequestBody MesCommands.SaveInterfaceConfig cmd) {
        service.saveInterfaceConfig(cmd);
        return R.ok();
    }

    @Operation(summary = "一键测试U8接口")
    @SaCheckPermission("mes:u8-config:write")
    @PostMapping("/u8-interfaces/{id}/test")
    public R<U8Data.WritebackResult> testInterface(@PathVariable Long id) {
        return R.ok(service.testInterface(id));
    }

    @Operation(summary = "U8调用日志")
    @SaCheckPermission("mes:u8-config:read")
    @GetMapping("/u8-call-logs")
    public R<List<U8CallLog>> callLogs() { return R.ok(service.listCallLogs()); }

    @Operation(summary = "操作追溯")
    @SaCheckPermission("mes:trace:read")
    @GetMapping("/traces")
    public R<List<Trace>> traces(@RequestParam(required = false) String bizType,
                                 @RequestParam(required = false) Long bizId) {
        return R.ok(service.listTraces(bizType, bizId));
    }
}
