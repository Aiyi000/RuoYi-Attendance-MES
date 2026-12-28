package org.dromara.mes.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.dromara.mes.config.MesProperties;
import org.dromara.mes.domain.*;
import org.dromara.mes.mapper.*;
import org.dromara.mes.model.MesCommands;
import org.dromara.mes.u8.U8Client;
import org.dromara.mes.u8.U8Data;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * MES 业务主服务：主数据/订单同步、供应商送货、收货质检入库、回写队列、
 * 工单下发/报工/完工入库、看板与对账。数量守恒与状态机在服务端强制（设计文档 §4/§5）。
 */
@Service
public class MesService {

    private final MesProperties properties;
    private final MesScopeService scope;
    private final U8Client u8;
    private final SupplierMapper supplierMapper;
    private final MaterialMapper materialMapper;
    private final WarehouseMapper warehouseMapper;
    private final StockSnapshotMapper stockMapper;
    private final SupplierUserMapper supplierUserMapper;
    private final PurchaseOrderMapper purchaseOrderMapper;
    private final PurchaseOrderItemMapper purchaseOrderItemMapper;
    private final DeliveryMapper deliveryMapper;
    private final DeliveryItemMapper deliveryItemMapper;
    private final ReceiptMapper receiptMapper;
    private final ReceiptItemMapper receiptItemMapper;
    private final QualityInspectionMapper inspectionMapper;
    private final InboundRecordMapper inboundMapper;
    private final WritebackQueueMapper queueMapper;
    private final U8InterfaceConfigMapper interfaceConfigMapper;
    private final U8CallLogMapper callLogMapper;
    private final ProcessRouteMapper routeMapper;
    private final ProcessRouteStepMapper routeStepMapper;
    private final WorkOrderMapper workOrderMapper;
    private final WorkOrderProcessMapper processMapper;
    private final WorkReportMapper reportMapper;
    private final TraceMapper traceMapper;

    public MesService(MesProperties properties, MesScopeService scope, U8Client u8,
                      SupplierMapper supplierMapper, MaterialMapper materialMapper,
                      WarehouseMapper warehouseMapper, StockSnapshotMapper stockMapper,
                      SupplierUserMapper supplierUserMapper, PurchaseOrderMapper purchaseOrderMapper,
                      PurchaseOrderItemMapper purchaseOrderItemMapper, DeliveryMapper deliveryMapper,
                      DeliveryItemMapper deliveryItemMapper, ReceiptMapper receiptMapper,
                      ReceiptItemMapper receiptItemMapper, QualityInspectionMapper inspectionMapper,
                      InboundRecordMapper inboundMapper, WritebackQueueMapper queueMapper,
                      U8InterfaceConfigMapper interfaceConfigMapper, U8CallLogMapper callLogMapper,
                      ProcessRouteMapper routeMapper, ProcessRouteStepMapper routeStepMapper,
                      WorkOrderMapper workOrderMapper, WorkOrderProcessMapper processMapper,
                      WorkReportMapper reportMapper, TraceMapper traceMapper) {
        this.properties = properties; this.scope = scope; this.u8 = u8;
        this.supplierMapper = supplierMapper; this.materialMapper = materialMapper;
        this.warehouseMapper = warehouseMapper; this.stockMapper = stockMapper;
        this.supplierUserMapper = supplierUserMapper; this.purchaseOrderMapper = purchaseOrderMapper;
        this.purchaseOrderItemMapper = purchaseOrderItemMapper; this.deliveryMapper = deliveryMapper;
        this.deliveryItemMapper = deliveryItemMapper; this.receiptMapper = receiptMapper;
        this.receiptItemMapper = receiptItemMapper; this.inspectionMapper = inspectionMapper;
        this.inboundMapper = inboundMapper; this.queueMapper = queueMapper;
        this.interfaceConfigMapper = interfaceConfigMapper; this.callLogMapper = callLogMapper;
        this.routeMapper = routeMapper; this.routeStepMapper = routeStepMapper;
        this.workOrderMapper = workOrderMapper; this.processMapper = processMapper;
        this.reportMapper = reportMapper; this.traceMapper = traceMapper;
    }

    // ---------- 工具 ----------
    private static BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }
    private static void require(boolean cond, String msg) { if (!cond) throw new MesException(msg); }
    private static String no(String prefix) {
        return prefix + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMddHHmmss"))
            + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
    private void trace(String bizType, Long bizId, String bizNo, String action, String detail) {
        Trace t = new Trace();
        t.setBizType(bizType); t.setBizId(bizId); t.setBizNo(bizNo);
        t.setAction(action); t.setDetail(detail);
        try { t.setOperatorName(scope.myName()); } catch (Exception e) { t.setOperatorName("system"); }
        traceMapper.insert(t);
    }
    private void callLog(String code, String direction, String req, String resp, boolean ok, long costMs) {
        U8CallLog log = new U8CallLog();
        log.setInterfaceCode(code); log.setDirection(direction);
        log.setRequestSummary(req); log.setResponseSummary(resp);
        log.setSuccess(ok); log.setCostMs(costMs);
        callLogMapper.insert(log);
    }
    private boolean interfaceEnabled(String code) {
        U8InterfaceConfig cfg = interfaceConfigMapper.selectOne(new LambdaQueryWrapper<U8InterfaceConfig>()
            .eq(U8InterfaceConfig::getInterfaceCode, code).last("LIMIT 1"));
        return cfg == null || Boolean.TRUE.equals(cfg.getEnabled());
    }

    // ---------- 主数据同步 ----------
    @Transactional
    public Map<String, Integer> syncMasterData() {
        long start = System.currentTimeMillis();
        int vendors = 0, materials = 0, warehouses = 0, stocks = 0;
        if (interfaceEnabled("MASTER_VENDOR")) {
            for (U8Data.Vendor v : u8.fetchVendors()) {
                Supplier s = supplierMapper.selectOne(new LambdaQueryWrapper<Supplier>()
                    .eq(Supplier::getVendorCode, v.vendorCode()).last("LIMIT 1"));
                if (s == null) { s = new Supplier(); s.setVendorCode(v.vendorCode()); s.setEnabled(true); }
                s.setName(v.name()); s.setContact(v.contact()); s.setPhone(v.phone());
                s.setU8SyncedAt(LocalDateTime.now());
                if (s.getId() == null) supplierMapper.insert(s); else supplierMapper.updateById(s);
                vendors++;
            }
        }
        if (interfaceEnabled("MASTER_MATERIAL")) {
            for (U8Data.Material m : u8.fetchMaterials()) {
                Material e = materialMapper.selectOne(new LambdaQueryWrapper<Material>()
                    .eq(Material::getInvCode, m.invCode()).last("LIMIT 1"));
                if (e == null) { e = new Material(); e.setInvCode(m.invCode()); e.setEnabled(true); }
                e.setName(m.name()); e.setSpec(m.spec()); e.setUnit(m.unit());
                e.setU8SyncedAt(LocalDateTime.now());
                if (e.getId() == null) materialMapper.insert(e); else materialMapper.updateById(e);
                materials++;
            }
        }
        if (interfaceEnabled("MASTER_WAREHOUSE")) {
            for (U8Data.Warehouse w : u8.fetchWarehouses()) {
                Warehouse e = warehouseMapper.selectOne(new LambdaQueryWrapper<Warehouse>()
                    .eq(Warehouse::getWhCode, w.whCode()).last("LIMIT 1"));
                if (e == null) { e = new Warehouse(); e.setWhCode(w.whCode()); e.setEnabled(true); }
                e.setName(w.name()); e.setU8SyncedAt(LocalDateTime.now());
                if (e.getId() == null) warehouseMapper.insert(e); else warehouseMapper.updateById(e);
                warehouses++;
            }
        }
        if (interfaceEnabled("INVENTORY_CURRENT")) {
            for (U8Data.Stock st : u8.fetchStock()) {
                StockSnapshot e = stockMapper.selectOne(new LambdaQueryWrapper<StockSnapshot>()
                    .eq(StockSnapshot::getInvCode, st.invCode()).eq(StockSnapshot::getWhCode, st.whCode())
                    .last("LIMIT 1"));
                if (e == null) { e = new StockSnapshot(); e.setInvCode(st.invCode()); e.setWhCode(st.whCode()); }
                e.setQty(st.qty()); e.setSnapshotAt(LocalDateTime.now());
                if (e.getId() == null) stockMapper.insert(e); else stockMapper.updateById(e);
                stocks++;
            }
        }
        callLog("MASTER_SYNC", "READ", "mode=" + u8.mode(),
            "vendors=" + vendors + ",materials=" + materials + ",warehouses=" + warehouses + ",stocks=" + stocks,
            true, System.currentTimeMillis() - start);
        return Map.of("vendors", vendors, "materials", materials, "warehouses", warehouses, "stocks", stocks);
    }

    public List<Supplier> listSuppliers() {
        String mine = scope.myVendorCode();
        return supplierMapper.selectList(new LambdaQueryWrapper<Supplier>()
            .eq(mine != null, Supplier::getVendorCode, mine)
            .orderByAsc(Supplier::getVendorCode));
    }
    public List<Material> listMaterials(String keyword) {
        return materialMapper.selectList(new LambdaQueryWrapper<Material>()
            .and(keyword != null && !keyword.isBlank(), w -> w.like(Material::getInvCode, keyword)
                .or().like(Material::getName, keyword))
            .orderByAsc(Material::getInvCode));
    }
    public List<Warehouse> listWarehouses() {
        return warehouseMapper.selectList(new LambdaQueryWrapper<Warehouse>().orderByAsc(Warehouse::getWhCode));
    }
    public List<StockSnapshot> listStock(String keyword) {
        return stockMapper.selectList(new LambdaQueryWrapper<StockSnapshot>()
            .like(keyword != null && !keyword.isBlank(), StockSnapshot::getInvCode, keyword)
            .orderByAsc(StockSnapshot::getInvCode));
    }

    @Transactional
    public void bindSupplierUser(MesCommands.BindSupplierUser cmd) {
        SupplierUser old = supplierUserMapper.selectOne(new LambdaQueryWrapper<SupplierUser>()
            .eq(SupplierUser::getUserId, cmd.userId()).last("LIMIT 1"));
        if (old == null) {
            SupplierUser b = new SupplierUser();
            b.setUserId(cmd.userId()); b.setVendorCode(cmd.vendorCode());
            supplierUserMapper.insert(b);
        } else {
            old.setVendorCode(cmd.vendorCode());
            supplierUserMapper.updateById(old);
        }
    }

    // ---------- 采购订单 ----------
    @Transactional
    public int syncPurchaseOrders() {
        long start = System.currentTimeMillis();
        int count = 0;
        for (U8Data.PurchaseOrder po : u8.fetchPurchaseOrders()) {
            PurchaseOrder order = purchaseOrderMapper.selectOne(new LambdaQueryWrapper<PurchaseOrder>()
                .eq(PurchaseOrder::getU8OrderNo, po.u8OrderNo()).last("LIMIT 1"));
            if (order == null) {
                order = new PurchaseOrder();
                order.setU8OrderNo(po.u8OrderNo());
                order.setStatus("SYNCED");
                order.setAcceptStatus("PENDING");
            }
            order.setOrderType(po.orderType()); order.setVendorCode(po.vendorCode());
            order.setVendorName(po.vendorName()); order.setOrderDate(po.orderDate());
            if (order.getId() == null) purchaseOrderMapper.insert(order); else purchaseOrderMapper.updateById(order);
            for (U8Data.PurchaseOrderLine line : po.lines()) {
                PurchaseOrderItem item = purchaseOrderItemMapper.selectOne(
                    new LambdaQueryWrapper<PurchaseOrderItem>()
                        .eq(PurchaseOrderItem::getOrderId, order.getId())
                        .eq(PurchaseOrderItem::getLineNo, line.lineNo()).last("LIMIT 1"));
                if (item == null) {
                    item = new PurchaseOrderItem();
                    item.setOrderId(order.getId()); item.setLineNo(line.lineNo());
                    item.setDeliveredQty(BigDecimal.ZERO); item.setReceivedQty(BigDecimal.ZERO);
                    item.setInboundQty(BigDecimal.ZERO);
                }
                item.setInvCode(line.invCode()); item.setInvName(line.invName());
                item.setSpec(line.spec()); item.setUnit(line.unit());
                item.setQty(line.qty()); item.setPlanDate(line.planDate());
                if (item.getId() == null) purchaseOrderItemMapper.insert(item);
                else purchaseOrderItemMapper.updateById(item);
            }
            count++;
        }
        callLog("PURCHASE_ORDER_QUERY", "READ", "mode=" + u8.mode(), "orders=" + count,
            true, System.currentTimeMillis() - start);
        return count;
    }

    public List<PurchaseOrder> listPurchaseOrders(String acceptStatus, String keyword) {
        String mine = scope.myVendorCode();
        return purchaseOrderMapper.selectList(new LambdaQueryWrapper<PurchaseOrder>()
            .eq(mine != null, PurchaseOrder::getVendorCode, mine)
            .eq(acceptStatus != null && !acceptStatus.isBlank(), PurchaseOrder::getAcceptStatus, acceptStatus)
            .like(keyword != null && !keyword.isBlank(), PurchaseOrder::getU8OrderNo, keyword)
            .orderByDesc(PurchaseOrder::getOrderDate));
    }

    public Map<String, Object> getPurchaseOrder(Long id) {
        PurchaseOrder order = purchaseOrderMapper.selectById(id);
        require(order != null, "采购订单不存在");
        scope.assertVendorOwns(order.getVendorCode());
        return Map.of("order", order, "items", purchaseOrderItemMapper.selectList(
            new LambdaQueryWrapper<PurchaseOrderItem>().eq(PurchaseOrderItem::getOrderId, id)
                .orderByAsc(PurchaseOrderItem::getLineNo)));
    }

    @Transactional
    public void acceptPurchaseOrder(Long id, boolean accepted) {
        PurchaseOrder order = purchaseOrderMapper.selectById(id);
        require(order != null, "采购订单不存在");
        scope.assertVendorOwns(order.getVendorCode());
        order.setAcceptStatus(accepted ? "ACCEPTED" : "REJECTED");
        purchaseOrderMapper.updateById(order);
        trace("PURCHASE_ORDER", id, order.getU8OrderNo(), accepted ? "接单" : "拒单", "");
    }

    // ---------- 送货单 / 在途 ----------
    @Transactional
    public Delivery createDelivery(MesCommands.CreateDelivery cmd) {
        String mine = scope.myVendorCode();
        Delivery delivery = new Delivery();
        delivery.setDeliveryNo(no("SH"));
        delivery.setStatus("IN_TRANSIT");
        delivery.setPlanDate(cmd.planDate());
        delivery.setRemark(cmd.remark());
        delivery.setQrToken(UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        List<DeliveryItem> items = new ArrayList<>();
        String vendorCode = null, vendorName = null;
        for (MesCommands.DeliveryLine line : cmd.lines()) {
            require(line.qty() != null && line.qty().signum() > 0, "送货数量必须大于 0");
            PurchaseOrderItem oi = purchaseOrderItemMapper.selectById(line.orderItemId());
            require(oi != null, "采购订单行不存在");
            PurchaseOrder order = purchaseOrderMapper.selectById(oi.getOrderId());
            require(order != null, "采购订单不存在");
            scope.assertVendorOwns(order.getVendorCode());
            require("ACCEPTED".equals(order.getAcceptStatus()), "订单未接单，不能送货：" + order.getU8OrderNo());
            if (vendorCode == null) { vendorCode = order.getVendorCode(); vendorName = order.getVendorName(); }
            require(vendorCode.equals(order.getVendorCode()), "一张送货单只能包含同一供应商的订单行");
            BigDecimal remain = nz(oi.getQty()).subtract(nz(oi.getDeliveredQty()));
            require(line.qty().compareTo(remain) <= 0,
                "送货数量超过订单未送量：" + oi.getInvCode() + " 未送 " + remain);
            oi.setDeliveredQty(nz(oi.getDeliveredQty()).add(line.qty()));
            purchaseOrderItemMapper.updateById(oi);
            DeliveryItem di = new DeliveryItem();
            di.setOrderItemId(oi.getId()); di.setU8OrderNo(order.getU8OrderNo());
            di.setInvCode(oi.getInvCode()); di.setInvName(oi.getInvName());
            di.setSpec(oi.getSpec()); di.setUnit(oi.getUnit());
            di.setDeliveryQty(line.qty());
            di.setReceivedQty(BigDecimal.ZERO); di.setQualifiedQty(BigDecimal.ZERO);
            di.setUnqualifiedQty(BigDecimal.ZERO); di.setInboundQty(BigDecimal.ZERO);
            items.add(di);
        }
        require(mine == null || mine.equals(vendorCode), "供应商只能为自己的订单创建送货单");
        delivery.setVendorCode(vendorCode); delivery.setVendorName(vendorName);
        deliveryMapper.insert(delivery);
        for (DeliveryItem di : items) { di.setDeliveryId(delivery.getId()); deliveryItemMapper.insert(di); }
        trace("DELIVERY", delivery.getId(), delivery.getDeliveryNo(), "创建送货单",
            "行数=" + items.size() + "，计划到货=" + cmd.planDate());
        return delivery;
    }

    public List<Delivery> listDeliveries(String status, String keyword) {
        String mine = scope.myVendorCode();
        return deliveryMapper.selectList(new LambdaQueryWrapper<Delivery>()
            .eq(mine != null, Delivery::getVendorCode, mine)
            .eq(status != null && !status.isBlank(), Delivery::getStatus, status)
            .like(keyword != null && !keyword.isBlank(), Delivery::getDeliveryNo, keyword)
            .orderByDesc(Delivery::getCreateTime));
    }

    public Map<String, Object> getDelivery(Long id) {
        Delivery delivery = deliveryMapper.selectById(id);
        require(delivery != null, "送货单不存在");
        scope.assertVendorOwns(delivery.getVendorCode());
        return Map.of("delivery", delivery, "items", deliveryItems(id));
    }

    private List<DeliveryItem> deliveryItems(Long deliveryId) {
        return deliveryItemMapper.selectList(new LambdaQueryWrapper<DeliveryItem>()
            .eq(DeliveryItem::getDeliveryId, deliveryId).orderByAsc(DeliveryItem::getId));
    }

    /** 打印数据：送货单 + 二维码内容 + 物料标签行。 */
    @Transactional
    public Map<String, Object> printDelivery(Long id) {
        Map<String, Object> detail = getDelivery(id);
        Delivery delivery = (Delivery) detail.get("delivery");
        if (delivery.getPrintedAt() == null) {
            delivery.setPrintedAt(LocalDateTime.now());
            deliveryMapper.updateById(delivery);
        }
        Map<String, Object> result = new LinkedHashMap<>(detail);
        result.put("qrContent", delivery.getDeliveryNo() + ":" + delivery.getQrToken());
        result.put("labels", deliveryItems(id).stream().map(di -> Map.of(
            "deliveryNo", delivery.getDeliveryNo(), "invCode", di.getInvCode(),
            "invName", di.getInvName(), "spec", di.getSpec() == null ? "" : di.getSpec(),
            "qty", di.getDeliveryQty(), "unit", di.getUnit() == null ? "" : di.getUnit(),
            "qrContent", delivery.getDeliveryNo() + ":" + delivery.getQrToken() + ":" + di.getId())).toList());
        return result;
    }

    /** 在途物料：未收完的送货行。 */
    public List<Map<String, Object>> inTransit() {
        String mine = scope.myVendorCode();
        List<Delivery> deliveries = deliveryMapper.selectList(new LambdaQueryWrapper<Delivery>()
            .eq(mine != null, Delivery::getVendorCode, mine)
            .in(Delivery::getStatus, List.of("IN_TRANSIT", "PART_RECEIVED"))
            .orderByAsc(Delivery::getPlanDate));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Delivery d : deliveries) {
            for (DeliveryItem di : deliveryItems(d.getId())) {
                BigDecimal remain = nz(di.getDeliveryQty()).subtract(nz(di.getReceivedQty()));
                if (remain.signum() <= 0) continue;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("deliveryNo", d.getDeliveryNo()); row.put("vendorCode", d.getVendorCode());
                row.put("vendorName", d.getVendorName()); row.put("planDate", d.getPlanDate());
                row.put("u8OrderNo", di.getU8OrderNo()); row.put("invCode", di.getInvCode());
                row.put("invName", di.getInvName()); row.put("spec", di.getSpec());
                row.put("deliveryQty", di.getDeliveryQty()); row.put("receivedQty", di.getReceivedQty());
                row.put("remainQty", remain); row.put("unit", di.getUnit()); row.put("status", d.getStatus());
                rows.add(row);
            }
        }
        return rows;
    }

    // ---------- 收货 / 质检 / 入库 ----------
    @Transactional
    public Receipt receive(MesCommands.Receive cmd) {
        Delivery delivery = deliveryMapper.selectOne(new LambdaQueryWrapper<Delivery>()
            .eq(Delivery::getDeliveryNo, cmd.deliveryNo()).last("LIMIT 1"));
        require(delivery != null, "送货单不存在：" + cmd.deliveryNo());
        if (cmd.qrToken() != null && !cmd.qrToken().isBlank()) {
            require(delivery.getQrToken().equals(cmd.qrToken()), "送货单二维码校验失败");
        }
        require(List.of("IN_TRANSIT", "PART_RECEIVED").contains(delivery.getStatus()),
            "送货单状态不允许收货：" + delivery.getStatus());
        Receipt receipt = new Receipt();
        receipt.setReceiptNo(no("RC"));
        receipt.setDeliveryId(delivery.getId()); receipt.setDeliveryNo(delivery.getDeliveryNo());
        receipt.setVendorCode(delivery.getVendorCode());
        receipt.setStatus("RECEIVED"); receipt.setReceivedAt(LocalDateTime.now());
        receipt.setOperatorName(scope.myName());
        receiptMapper.insert(receipt);
        for (MesCommands.ReceiveLine line : cmd.lines()) {
            require(line.receivedQty() != null && line.receivedQty().signum() > 0, "实收数量必须大于 0");
            DeliveryItem di = deliveryItemMapper.selectById(line.deliveryItemId());
            require(di != null && di.getDeliveryId().equals(delivery.getId()), "送货单行不存在");
            BigDecimal remain = nz(di.getDeliveryQty()).subtract(nz(di.getReceivedQty()));
            require(line.receivedQty().compareTo(remain) <= 0,
                "实收超过送货未收量：" + di.getInvCode() + " 未收 " + remain);
            di.setReceivedQty(nz(di.getReceivedQty()).add(line.receivedQty()));
            deliveryItemMapper.updateById(di);
            PurchaseOrderItem oi = purchaseOrderItemMapper.selectById(di.getOrderItemId());
            if (oi != null) {
                oi.setReceivedQty(nz(oi.getReceivedQty()).add(line.receivedQty()));
                purchaseOrderItemMapper.updateById(oi);
            }
            ReceiptItem ri = new ReceiptItem();
            ri.setReceiptId(receipt.getId()); ri.setDeliveryItemId(di.getId());
            ri.setInvCode(di.getInvCode()); ri.setReceivedQty(line.receivedQty());
            ri.setQualifiedQty(BigDecimal.ZERO); ri.setUnqualifiedQty(BigDecimal.ZERO);
            ri.setInboundQty(BigDecimal.ZERO);
            receiptItemMapper.insert(ri);
        }
        refreshDeliveryStatus(delivery);
        enqueue("ARRIVAL", receipt.getId(), receipt.getReceiptNo());
        trace("RECEIPT", receipt.getId(), receipt.getReceiptNo(), "扫码收货",
            "送货单=" + delivery.getDeliveryNo());
        return receipt;
    }

    private void refreshDeliveryStatus(Delivery delivery) {
        List<DeliveryItem> items = deliveryItems(delivery.getId());
        boolean allReceived = items.stream().allMatch(di ->
            nz(di.getReceivedQty()).compareTo(nz(di.getDeliveryQty())) >= 0);
        boolean anyReceived = items.stream().anyMatch(di -> nz(di.getReceivedQty()).signum() > 0);
        boolean allInbound = items.stream().allMatch(di ->
            nz(di.getInboundQty()).compareTo(nz(di.getQualifiedQty())) >= 0
                && nz(di.getQualifiedQty()).add(nz(di.getUnqualifiedQty()))
                    .compareTo(nz(di.getReceivedQty())) >= 0);
        boolean allRejected = allReceived && items.stream()
            .allMatch(di -> nz(di.getQualifiedQty()).signum() == 0 && nz(di.getUnqualifiedQty()).signum() > 0);
        delivery.setStatus(allRejected ? "REJECTED"
            : allReceived && allInbound ? "INBOUNDED"
            : allReceived ? "RECEIVED"
            : anyReceived ? "PART_RECEIVED" : "IN_TRANSIT");
        deliveryMapper.updateById(delivery);
    }

    public List<Receipt> listReceipts(String status) {
        String mine = scope.myVendorCode();
        return receiptMapper.selectList(new LambdaQueryWrapper<Receipt>()
            .eq(mine != null, Receipt::getVendorCode, mine)
            .eq(status != null && !status.isBlank(), Receipt::getStatus, status)
            .orderByDesc(Receipt::getReceivedAt));
    }

    public Map<String, Object> getReceipt(Long id) {
        Receipt receipt = receiptMapper.selectById(id);
        require(receipt != null, "收货单不存在");
        scope.assertVendorOwns(receipt.getVendorCode());
        return Map.of("receipt", receipt, "items", receiptItemMapper.selectList(
            new LambdaQueryWrapper<ReceiptItem>().eq(ReceiptItem::getReceiptId, id)));
    }

    @Transactional
    public QualityInspection inspectIncoming(MesCommands.InspectIncoming cmd) {
        Receipt receipt = receiptMapper.selectById(cmd.receiptId());
        require(receipt != null, "收货单不存在");
        require("RECEIVED".equals(receipt.getStatus()), "收货单状态不允许质检：" + receipt.getStatus());
        BigDecimal totalQ = BigDecimal.ZERO, totalU = BigDecimal.ZERO;
        QualityInspection inspection = new QualityInspection();
        inspection.setBizType("INCOMING"); inspection.setBizId(receipt.getId());
        inspection.setBizNo(receipt.getReceiptNo());
        inspection.setInspectorName(scope.myName()); inspection.setInspectedAt(LocalDateTime.now());
        inspection.setPhotoUrls(cmd.photoUrls()); inspection.setRemark(cmd.remark());
        for (MesCommands.InspectLine line : cmd.lines()) {
            ReceiptItem ri = receiptItemMapper.selectById(line.receiptItemId());
            require(ri != null && ri.getReceiptId().equals(receipt.getId()), "收货行不存在");
            BigDecimal q = nz(line.qualifiedQty()), u = nz(line.unqualifiedQty());
            require(q.signum() >= 0 && u.signum() >= 0, "合格/不合格数量不能为负");
            require(q.add(u).compareTo(nz(ri.getReceivedQty())) == 0,
                "合格+不合格必须等于实收：" + ri.getInvCode() + " 实收 " + ri.getReceivedQty());
            ri.setQualifiedQty(q); ri.setUnqualifiedQty(u);
            receiptItemMapper.updateById(ri);
            DeliveryItem di = deliveryItemMapper.selectById(ri.getDeliveryItemId());
            if (di != null) {
                di.setQualifiedQty(nz(di.getQualifiedQty()).add(q));
                di.setUnqualifiedQty(nz(di.getUnqualifiedQty()).add(u));
                deliveryItemMapper.updateById(di);
            }
            totalQ = totalQ.add(q); totalU = totalU.add(u);
            inspection.setInvCode(ri.getInvCode());
        }
        inspection.setQualifiedQty(totalQ); inspection.setUnqualifiedQty(totalU);
        inspection.setResult(totalU.signum() == 0 ? "PASS" : totalQ.signum() == 0 ? "FAIL" : "PARTIAL");
        inspectionMapper.insert(inspection);
        receipt.setStatus("INSPECTED");
        receiptMapper.updateById(receipt);
        if (totalU.signum() > 0) {
            enqueue("REJECT", inspection.getId(), receipt.getReceiptNo());
        }
        Delivery delivery = deliveryMapper.selectById(receipt.getDeliveryId());
        if (delivery != null) refreshDeliveryStatus(delivery);
        trace("RECEIPT", receipt.getId(), receipt.getReceiptNo(), "来料质检",
            "合格=" + totalQ + " 不合格=" + totalU);
        return inspection;
    }

    @Transactional
    public InboundRecord inboundPurchase(MesCommands.Inbound cmd) {
        ReceiptItem ri = receiptItemMapper.selectById(cmd.receiptItemId());
        require(ri != null, "收货行不存在");
        Receipt receipt = receiptMapper.selectById(ri.getReceiptId());
        require(receipt != null && List.of("INSPECTED", "INBOUNDED").contains(receipt.getStatus()),
            "收货单未质检，不能入库");
        require(cmd.qty() != null && cmd.qty().signum() > 0, "入库数量必须大于 0");
        BigDecimal remain = nz(ri.getQualifiedQty()).subtract(nz(ri.getInboundQty()));
        require(cmd.qty().compareTo(remain) <= 0, "入库超过合格未入量：" + remain);
        ri.setInboundQty(nz(ri.getInboundQty()).add(cmd.qty()));
        receiptItemMapper.updateById(ri);
        DeliveryItem di = deliveryItemMapper.selectById(ri.getDeliveryItemId());
        if (di != null) {
            di.setInboundQty(nz(di.getInboundQty()).add(cmd.qty()));
            deliveryItemMapper.updateById(di);
            PurchaseOrderItem oi = purchaseOrderItemMapper.selectById(di.getOrderItemId());
            if (oi != null) {
                oi.setInboundQty(nz(oi.getInboundQty()).add(cmd.qty()));
                purchaseOrderItemMapper.updateById(oi);
            }
        }
        InboundRecord record = new InboundRecord();
        record.setBizType("PURCHASE"); record.setBizId(ri.getId());
        record.setBizNo(receipt.getReceiptNo()); record.setInvCode(ri.getInvCode());
        record.setQty(cmd.qty()); record.setWhCode(cmd.whCode()); record.setStatus("PENDING");
        inboundMapper.insert(record);
        boolean allInbound = receiptItemMapper.selectList(new LambdaQueryWrapper<ReceiptItem>()
                .eq(ReceiptItem::getReceiptId, receipt.getId())).stream()
            .allMatch(x -> nz(x.getInboundQty()).compareTo(nz(x.getQualifiedQty())) >= 0);
        if (allInbound) { receipt.setStatus("INBOUNDED"); receiptMapper.updateById(receipt); }
        Delivery delivery = deliveryMapper.selectById(receipt.getDeliveryId());
        if (delivery != null) refreshDeliveryStatus(delivery);
        enqueue("PURCHASE_IN", record.getId(), receipt.getReceiptNo());
        trace("RECEIPT", receipt.getId(), receipt.getReceiptNo(), "采购入库",
            ri.getInvCode() + " x " + cmd.qty() + " -> " + cmd.whCode());
        return record;
    }

    // ---------- 回写队列 ----------
    private void enqueue(String bizType, Long bizId, String bizNo) {
        String key = bizType + ":" + bizId;
        WritebackQueue exist = queueMapper.selectOne(new LambdaQueryWrapper<WritebackQueue>()
            .eq(WritebackQueue::getIdempotentKey, key)
            .in(WritebackQueue::getStatus, List.of("PENDING", "PROCESSING", "DONE"))
            .last("LIMIT 1"));
        if (exist != null) return;
        WritebackQueue q = new WritebackQueue();
        q.setBizType(bizType); q.setBizId(bizId); q.setBizNo(bizNo);
        q.setIdempotentKey(key); q.setStatus("PENDING"); q.setRetryCount(0);
        q.setPayload("{\"bizType\":\"" + bizType + "\",\"bizId\":" + bizId + ",\"bizNo\":\"" + bizNo + "\"}");
        queueMapper.insert(q);
    }

    public List<WritebackQueue> listQueue(String status) {
        return queueMapper.selectList(new LambdaQueryWrapper<WritebackQueue>()
            .eq(status != null && !status.isBlank(), WritebackQueue::getStatus, status)
            .orderByDesc(WritebackQueue::getCreateTime));
    }

    @Transactional
    public void retryQueue(Long id) {
        WritebackQueue q = queueMapper.selectById(id);
        require(q != null, "回写记录不存在");
        require("FAILED".equals(q.getStatus()), "只有失败待核对的回写可重试");
        q.setStatus("PENDING"); q.setNextRetryAt(null); q.setErrorMsg(null);
        queueMapper.updateById(q);
    }

    /** 核对整单：按送货单批量重试其全部失败回写。 */
    @Transactional
    public int reconcileDelivery(String deliveryNo) {
        Delivery delivery = deliveryMapper.selectOne(new LambdaQueryWrapper<Delivery>()
            .eq(Delivery::getDeliveryNo, deliveryNo).last("LIMIT 1"));
        require(delivery != null, "送货单不存在：" + deliveryNo);
        scope.assertVendorOwns(delivery.getVendorCode());
        List<Receipt> receipts = receiptMapper.selectList(new LambdaQueryWrapper<Receipt>()
            .eq(Receipt::getDeliveryId, delivery.getId()));
        Set<String> bizNos = new HashSet<>();
        receipts.forEach(r -> bizNos.add(r.getReceiptNo()));
        int count = 0;
        for (WritebackQueue q : queueMapper.selectList(new LambdaQueryWrapper<WritebackQueue>()
                .eq(WritebackQueue::getStatus, "FAILED"))) {
            if (bizNos.contains(q.getBizNo())) {
                q.setStatus("PENDING"); q.setNextRetryAt(null); q.setErrorMsg(null);
                queueMapper.updateById(q);
                count++;
            }
        }
        return count;
    }

    /** 处理回写队列（定时任务与手动触发共用）。返回成功条数。 */
    public int processQueue() {
        List<WritebackQueue> pending = queueMapper.selectList(new LambdaQueryWrapper<WritebackQueue>()
            .eq(WritebackQueue::getStatus, "PENDING")
            .and(w -> w.isNull(WritebackQueue::getNextRetryAt)
                .or().le(WritebackQueue::getNextRetryAt, LocalDateTime.now()))
            .orderByAsc(WritebackQueue::getCreateTime).last("LIMIT 50"));
        int done = 0;
        for (WritebackQueue q : pending) {
            if (processOne(q)) done++;
        }
        return done;
    }

    @Transactional
    public boolean processOne(WritebackQueue q) {
        String interfaceCode = switch (q.getBizType()) {
            case "ARRIVAL" -> "PURCHASE_ARRIVAL_ADD";
            case "REJECT" -> "PURCHASE_REJECT_ADD";
            case "PURCHASE_IN" -> "PURCHASE_IN_ADD";
            case "PRODUCT_IN" -> "PRODUCT_IN_ADD";
            default -> null;
        };
        if (interfaceCode == null || !interfaceEnabled(interfaceCode)) {
            q.setStatus("FAILED"); q.setErrorMsg("接口未启用：" + interfaceCode);
            queueMapper.updateById(q);
            return false;
        }
        q.setStatus("PROCESSING");
        queueMapper.updateById(q);
        U8Data.WritebackRequest request = buildRequest(q, interfaceCode);
        long start = System.currentTimeMillis();
        U8Data.WritebackResult result = u8.writeback(request);
        callLog(interfaceCode, "WRITE", "key=" + q.getIdempotentKey(),
            result.success() ? "voucherNo=" + result.voucherNo() : result.message(),
            result.success(), System.currentTimeMillis() - start);
        if (result.success()) {
            q.setStatus("DONE"); q.setU8VoucherNo(result.voucherNo()); q.setErrorMsg(null);
            queueMapper.updateById(q);
            if (List.of("PURCHASE_IN", "PRODUCT_IN").contains(q.getBizType())) {
                InboundRecord record = inboundMapper.selectById(q.getBizId());
                if (record != null) {
                    record.setStatus("DONE"); record.setU8VoucherNo(result.voucherNo());
                    inboundMapper.updateById(record);
                }
            }
            trace("WRITEBACK", q.getId(), q.getBizNo(), "回写U8成功",
                interfaceCode + " -> " + result.voucherNo());
            return true;
        }
        int retry = (q.getRetryCount() == null ? 0 : q.getRetryCount()) + 1;
        q.setRetryCount(retry);
        q.setErrorMsg(result.message());
        if (retry >= properties.getU8().getMaxRetry()) {
            q.setStatus("FAILED"); q.setNextRetryAt(null);
        } else {
            q.setStatus("PENDING");
            q.setNextRetryAt(LocalDateTime.now().plusMinutes((long) retry * retry));
        }
        queueMapper.updateById(q);
        if (List.of("PURCHASE_IN", "PRODUCT_IN").contains(q.getBizType())
                && "FAILED".equals(q.getStatus())) {
            InboundRecord record = inboundMapper.selectById(q.getBizId());
            if (record != null) { record.setStatus("FAILED"); inboundMapper.updateById(record); }
        }
        return false;
    }

    private U8Data.WritebackRequest buildRequest(WritebackQueue q, String interfaceCode) {
        List<U8Data.WritebackLine> lines = new ArrayList<>();
        String vendorCode = null, whCode = null;
        switch (q.getBizType()) {
            case "ARRIVAL" -> {
                Receipt receipt = receiptMapper.selectById(q.getBizId());
                if (receipt != null) {
                    vendorCode = receipt.getVendorCode();
                    for (ReceiptItem ri : receiptItemMapper.selectList(new LambdaQueryWrapper<ReceiptItem>()
                            .eq(ReceiptItem::getReceiptId, receipt.getId()))) {
                        DeliveryItem di = deliveryItemMapper.selectById(ri.getDeliveryItemId());
                        lines.add(new U8Data.WritebackLine(ri.getInvCode(), ri.getReceivedQty(),
                            di == null ? null : di.getU8OrderNo(), null));
                    }
                }
            }
            case "REJECT" -> {
                QualityInspection ins = inspectionMapper.selectById(q.getBizId());
                if (ins != null) {
                    lines.add(new U8Data.WritebackLine(ins.getInvCode(), ins.getUnqualifiedQty(), null, null));
                }
            }
            case "PURCHASE_IN", "PRODUCT_IN" -> {
                InboundRecord record = inboundMapper.selectById(q.getBizId());
                if (record != null) {
                    whCode = record.getWhCode();
                    lines.add(new U8Data.WritebackLine(record.getInvCode(), record.getQty(), null, null));
                }
            }
            default -> { }
        }
        return new U8Data.WritebackRequest(interfaceCode, q.getIdempotentKey(), q.getBizNo(),
            vendorCode, whCode, lines);
    }

    // ---------- 台账与对账 ----------
    public List<Map<String, Object>> ledger() {
        String mine = scope.myVendorCode();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Receipt receipt : listReceipts(null)) {
            for (ReceiptItem ri : receiptItemMapper.selectList(new LambdaQueryWrapper<ReceiptItem>()
                    .eq(ReceiptItem::getReceiptId, receipt.getId()))) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("receiptNo", receipt.getReceiptNo());
                row.put("deliveryNo", receipt.getDeliveryNo());
                row.put("vendorCode", receipt.getVendorCode());
                row.put("invCode", ri.getInvCode());
                row.put("receivedQty", ri.getReceivedQty());
                row.put("qualifiedQty", ri.getQualifiedQty());
                row.put("unqualifiedQty", ri.getUnqualifiedQty());
                row.put("inboundQty", ri.getInboundQty());
                row.put("status", receipt.getStatus());
                row.put("receivedAt", receipt.getReceivedAt());
                rows.add(row);
            }
        }
        if (mine != null) rows.removeIf(r -> !mine.equals(r.get("vendorCode")));
        return rows;
    }

    public Map<String, Object> reconciliation() {
        List<WritebackQueue> all = queueMapper.selectList(new LambdaQueryWrapper<>());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("queueTotal", all.size());
        result.put("queueDone", all.stream().filter(q -> "DONE".equals(q.getStatus())).count());
        result.put("queuePending", all.stream().filter(q -> "PENDING".equals(q.getStatus())).count());
        result.put("queueFailed", all.stream().filter(q -> "FAILED".equals(q.getStatus())).count());
        result.put("inboundRecords", inboundMapper.selectList(new LambdaQueryWrapper<InboundRecord>()
            .orderByDesc(InboundRecord::getCreateTime).last("LIMIT 100")));
        result.put("failedQueue", all.stream().filter(q -> "FAILED".equals(q.getStatus())).toList());
        return result;
    }

    // ---------- 工艺路线 / 工单 ----------
    public List<ProcessRoute> listRoutes() {
        return routeMapper.selectList(new LambdaQueryWrapper<ProcessRoute>()
            .orderByAsc(ProcessRoute::getInvCode));
    }

    public Map<String, Object> getRoute(Long id) {
        ProcessRoute route = routeMapper.selectById(id);
        require(route != null, "工艺路线不存在");
        return Map.of("route", route, "steps", routeStepMapper.selectList(
            new LambdaQueryWrapper<ProcessRouteStep>().eq(ProcessRouteStep::getRouteId, id)
                .orderByAsc(ProcessRouteStep::getSeq)));
    }

    @Transactional
    public ProcessRoute saveRoute(MesCommands.SaveRoute cmd) {
        require(cmd.invCode() != null && !cmd.invCode().isBlank(), "产品存货编码不能为空");
        ProcessRoute route = routeMapper.selectOne(new LambdaQueryWrapper<ProcessRoute>()
            .eq(ProcessRoute::getInvCode, cmd.invCode()).eq(ProcessRoute::getEnabled, true).last("LIMIT 1"));
        if (route == null) {
            route = new ProcessRoute();
            route.setInvCode(cmd.invCode()); route.setVersionNo(1); route.setEnabled(true);
        } else {
            route.setVersionNo((route.getVersionNo() == null ? 1 : route.getVersionNo()) + 1);
            routeStepMapper.delete(new LambdaQueryWrapper<ProcessRouteStep>()
                .eq(ProcessRouteStep::getRouteId, route.getId()));
        }
        route.setInvName(cmd.invName());
        route.setName(cmd.name() == null ? cmd.invName() + "工艺路线" : cmd.name());
        if (route.getId() == null) routeMapper.insert(route); else routeMapper.updateById(route);
        int seq = 1;
        for (MesCommands.RouteStep step : cmd.steps()) {
            ProcessRouteStep s = new ProcessRouteStep();
            s.setRouteId(route.getId()); s.setSeq(seq++);
            s.setProcessName(step.processName());
            s.setNeedInspection(Boolean.TRUE.equals(step.needInspection()));
            s.setAllowParallel(Boolean.TRUE.equals(step.allowParallel()));
            routeStepMapper.insert(s);
        }
        return route;
    }

    @Transactional
    public int syncProductionOrders() {
        long start = System.currentTimeMillis();
        int created = 0;
        for (U8Data.ProductionOrder po : u8.fetchProductionOrders()) {
            WorkOrder exist = workOrderMapper.selectOne(new LambdaQueryWrapper<WorkOrder>()
                .eq(WorkOrder::getU8OrderNo, po.u8OrderNo()).last("LIMIT 1"));
            if (exist != null) continue;
            WorkOrder wo = new WorkOrder();
            wo.setWorkOrderNo(no("WO"));
            wo.setU8OrderNo(po.u8OrderNo()); wo.setInvCode(po.invCode());
            wo.setInvName(po.invName()); wo.setSpec(po.spec()); wo.setUnit(po.unit());
            wo.setPlanQty(po.planQty());
            wo.setQualifiedQty(BigDecimal.ZERO); wo.setUnqualifiedQty(BigDecimal.ZERO);
            wo.setInboundQty(BigDecimal.ZERO);
            wo.setWhCode(po.whCode()); wo.setStatus("PENDING"); wo.setUrgent(false);
            wo.setPlanStartDate(po.planStartDate()); wo.setPlanFinishDate(po.planFinishDate());
            wo.setRemark("从 U8 生产订单自动下发");
            workOrderMapper.insert(wo);
            ProcessRoute route = routeMapper.selectOne(new LambdaQueryWrapper<ProcessRoute>()
                .eq(ProcessRoute::getInvCode, po.invCode()).eq(ProcessRoute::getEnabled, true)
                .last("LIMIT 1"));
            List<ProcessRouteStep> steps = route == null ? List.of()
                : routeStepMapper.selectList(new LambdaQueryWrapper<ProcessRouteStep>()
                    .eq(ProcessRouteStep::getRouteId, route.getId())
                    .orderByAsc(ProcessRouteStep::getSeq));
            if (steps.isEmpty()) {
                ProcessRouteStep def = new ProcessRouteStep();
                def.setSeq(1); def.setProcessName("生产");
                def.setNeedInspection(false); def.setAllowParallel(false);
                steps = List.of(def);
            }
            for (ProcessRouteStep step : steps) {
                WorkOrderProcess p = new WorkOrderProcess();
                p.setWorkOrderId(wo.getId()); p.setSeq(step.getSeq());
                p.setProcessName(step.getProcessName());
                p.setNeedInspection(step.getNeedInspection());
                p.setAllowParallel(step.getAllowParallel());
                p.setInputQty(po.planQty());
                p.setQualifiedQty(BigDecimal.ZERO); p.setUnqualifiedQty(BigDecimal.ZERO);
                p.setStatus("NOT_STARTED");
                processMapper.insert(p);
            }
            wo.setCurrentProcess(steps.get(0).getProcessName());
            workOrderMapper.updateById(wo);
            trace("WORK_ORDER", wo.getId(), wo.getWorkOrderNo(), "U8下发工单",
                "来源=" + po.u8OrderNo() + " 工序数=" + steps.size());
            created++;
        }
        callLog("PRODUCTION_ORDER_QUERY", "READ", "mode=" + u8.mode(), "created=" + created,
            true, System.currentTimeMillis() - start);
        return created;
    }

    public List<WorkOrder> listWorkOrders(String status, String keyword) {
        return workOrderMapper.selectList(new LambdaQueryWrapper<WorkOrder>()
            .eq(status != null && !status.isBlank(), WorkOrder::getStatus, status)
            .and(keyword != null && !keyword.isBlank(), w -> w.like(WorkOrder::getWorkOrderNo, keyword)
                .or().like(WorkOrder::getInvName, keyword).or().like(WorkOrder::getU8OrderNo, keyword))
            .orderByDesc(WorkOrder::getCreateTime));
    }

    public Map<String, Object> getWorkOrder(Long id) {
        WorkOrder wo = workOrderMapper.selectById(id);
        require(wo != null, "工单不存在");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("workOrder", wo);
        result.put("processes", processes(id));
        result.put("reports", reportMapper.selectList(new LambdaQueryWrapper<WorkReport>()
            .eq(WorkReport::getWorkOrderId, id).orderByDesc(WorkReport::getReportedAt)));
        result.put("inspections", inspectionMapper.selectList(new LambdaQueryWrapper<QualityInspection>()
            .eq(QualityInspection::getBizType, "PROCESS")
            .in(QualityInspection::getBizId, processes(id).stream().map(WorkOrderProcess::getId).toList())
            .orderByDesc(QualityInspection::getInspectedAt)));
        result.put("inboundRecords", inboundMapper.selectList(new LambdaQueryWrapper<InboundRecord>()
            .eq(InboundRecord::getBizType, "PRODUCT").eq(InboundRecord::getBizId, id)
            .orderByDesc(InboundRecord::getCreateTime)));
        result.put("traces", traceMapper.selectList(new LambdaQueryWrapper<Trace>()
            .eq(Trace::getBizType, "WORK_ORDER").eq(Trace::getBizId, id)
            .orderByDesc(Trace::getCreateTime)));
        return result;
    }

    private List<WorkOrderProcess> processes(Long workOrderId) {
        return processMapper.selectList(new LambdaQueryWrapper<WorkOrderProcess>()
            .eq(WorkOrderProcess::getWorkOrderId, workOrderId)
            .orderByAsc(WorkOrderProcess::getSeq));
    }

    @Transactional
    public WorkReport reportWork(MesCommands.ReportWork cmd) {
        WorkOrderProcess process = processMapper.selectById(cmd.processId());
        require(process != null, "工序任务不存在");
        WorkOrder wo = workOrderMapper.selectById(process.getWorkOrderId());
        require(wo != null, "工单不存在");
        require(!"DONE".equals(wo.getStatus()), "工单已完成，不能报工");
        BigDecimal q = nz(cmd.qualifiedQty()), u = nz(cmd.unqualifiedQty());
        require(q.signum() >= 0 && u.signum() >= 0 && q.add(u).signum() > 0,
            "报工数量必须大于 0");
        if (!Boolean.TRUE.equals(process.getAllowParallel()) && process.getSeq() > 1) {
            WorkOrderProcess prev = processes(wo.getId()).stream()
                .filter(p -> p.getSeq() == process.getSeq() - 1).findFirst().orElse(null);
            require(prev == null || !"NOT_STARTED".equals(prev.getStatus()),
                "前序工序未开始，不允许跳序报工：" + (prev == null ? "" : prev.getProcessName()));
        }
        BigDecimal newTotal = nz(process.getQualifiedQty()).add(nz(process.getUnqualifiedQty())).add(q).add(u);
        if (!properties.isAllowOverReport()) {
            require(newTotal.compareTo(nz(wo.getPlanQty())) <= 0,
                "报工累计超过计划量：" + wo.getPlanQty());
        }
        process.setQualifiedQty(nz(process.getQualifiedQty()).add(q));
        process.setUnqualifiedQty(nz(process.getUnqualifiedQty()).add(u));
        if ("NOT_STARTED".equals(process.getStatus())) {
            process.setStatus("RUNNING"); process.setStartedAt(LocalDateTime.now());
        }
        if (newTotal.compareTo(nz(wo.getPlanQty())) >= 0) {
            process.setStatus("DONE"); process.setFinishedAt(LocalDateTime.now());
        }
        process.setLastOperator(scope.myName());
        processMapper.updateById(process);
        WorkReport report = new WorkReport();
        report.setWorkOrderId(wo.getId()); report.setProcessId(process.getId());
        report.setProcessName(process.getProcessName());
        report.setQualifiedQty(q); report.setUnqualifiedQty(u);
        report.setReporterName(scope.myName()); report.setReportedAt(LocalDateTime.now());
        report.setRemark(cmd.remark());
        reportMapper.insert(report);
        refreshWorkOrder(wo);
        trace("WORK_ORDER", wo.getId(), wo.getWorkOrderNo(), "工序报工",
            process.getProcessName() + " 合格=" + q + " 不合格=" + u);
        return report;
    }

    private void refreshWorkOrder(WorkOrder wo) {
        List<WorkOrderProcess> ps = processes(wo.getId());
        WorkOrderProcess last = ps.get(ps.size() - 1);
        wo.setQualifiedQty(nz(last.getQualifiedQty()));
        wo.setUnqualifiedQty(ps.stream().map(p -> nz(p.getUnqualifiedQty()))
            .reduce(BigDecimal.ZERO, BigDecimal::add));
        WorkOrderProcess current = ps.stream()
            .filter(p -> !"DONE".equals(p.getStatus())).findFirst().orElse(last);
        wo.setCurrentProcess(current.getProcessName());
        if (!"ABNORMAL".equals(wo.getStatus())) {
            wo.setStatus(ps.stream().allMatch(p -> "DONE".equals(p.getStatus())) ? "DONE"
                : ps.stream().anyMatch(p -> !"NOT_STARTED".equals(p.getStatus())) ? "RUNNING" : "PENDING");
        }
        workOrderMapper.updateById(wo);
    }

    @Transactional
    public QualityInspection inspectProcess(MesCommands.InspectProcess cmd) {
        WorkOrderProcess process = processMapper.selectById(cmd.processId());
        require(process != null, "工序任务不存在");
        WorkOrder wo = workOrderMapper.selectById(process.getWorkOrderId());
        QualityInspection ins = new QualityInspection();
        ins.setBizType("PROCESS"); ins.setBizId(process.getId());
        ins.setBizNo(wo == null ? "" : wo.getWorkOrderNo());
        ins.setInvCode(wo == null ? null : wo.getInvCode());
        ins.setQualifiedQty(nz(cmd.qualifiedQty())); ins.setUnqualifiedQty(nz(cmd.unqualifiedQty()));
        ins.setResult(nz(cmd.unqualifiedQty()).signum() == 0 ? "PASS"
            : nz(cmd.qualifiedQty()).signum() == 0 ? "FAIL" : "PARTIAL");
        ins.setInspectorName(scope.myName()); ins.setInspectedAt(LocalDateTime.now());
        ins.setPhotoUrls(cmd.photoUrls()); ins.setRemark(cmd.remark());
        inspectionMapper.insert(ins);
        if (wo != null) {
            trace("WORK_ORDER", wo.getId(), wo.getWorkOrderNo(), "过程质检",
                process.getProcessName() + " 合格=" + ins.getQualifiedQty()
                    + " 不合格=" + ins.getUnqualifiedQty());
        }
        return ins;
    }

    @Transactional
    public InboundRecord productInbound(MesCommands.ProductInbound cmd) {
        WorkOrder wo = workOrderMapper.selectById(cmd.workOrderId());
        require(wo != null, "工单不存在");
        require(cmd.qty() != null && cmd.qty().signum() > 0, "入库数量必须大于 0");
        BigDecimal remain = nz(wo.getQualifiedQty()).subtract(nz(wo.getInboundQty()));
        require(cmd.qty().compareTo(remain) <= 0, "入库超过合格未入量：" + remain);
        wo.setInboundQty(nz(wo.getInboundQty()).add(cmd.qty()));
        workOrderMapper.updateById(wo);
        InboundRecord record = new InboundRecord();
        record.setBizType("PRODUCT"); record.setBizId(wo.getId()); record.setBizNo(wo.getWorkOrderNo());
        record.setInvCode(wo.getInvCode()); record.setQty(cmd.qty());
        record.setWhCode(cmd.whCode()); record.setStatus("PENDING");
        inboundMapper.insert(record);
        enqueue("PRODUCT_IN", record.getId(), wo.getWorkOrderNo());
        trace("WORK_ORDER", wo.getId(), wo.getWorkOrderNo(), "产成品入库",
            wo.getInvCode() + " x " + cmd.qty() + " -> " + cmd.whCode());
        return record;
    }

    @Transactional
    public void setWorkOrderFlags(Long id, Boolean urgent, Boolean abnormal) {
        WorkOrder wo = workOrderMapper.selectById(id);
        require(wo != null, "工单不存在");
        if (urgent != null) wo.setUrgent(urgent);
        if (abnormal != null) {
            wo.setStatus(abnormal ? "ABNORMAL" : "RUNNING");
            if (!abnormal) { workOrderMapper.updateById(wo); refreshWorkOrder(wo); return; }
        }
        workOrderMapper.updateById(wo);
    }

    /** 工单标签打印数据。 */
    public Map<String, Object> printWorkOrderLabel(Long id) {
        WorkOrder wo = workOrderMapper.selectById(id);
        require(wo != null, "工单不存在");
        Map<String, Object> label = new LinkedHashMap<>();
        label.put("workOrderNo", wo.getWorkOrderNo());
        label.put("u8OrderNo", wo.getU8OrderNo());
        label.put("invCode", wo.getInvCode()); label.put("invName", wo.getInvName());
        label.put("spec", wo.getSpec()); label.put("planQty", wo.getPlanQty());
        label.put("unit", wo.getUnit()); label.put("currentProcess", wo.getCurrentProcess());
        label.put("qrContent", wo.getWorkOrderNo());
        return label;
    }

    // ---------- 看板 / 接口配置 ----------
    public Map<String, Object> dashboard() {
        List<WorkOrder> orders = workOrderMapper.selectList(new LambdaQueryWrapper<>());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("workOrderTotal", orders.size());
        result.put("pending", orders.stream().filter(o -> "PENDING".equals(o.getStatus())).count());
        result.put("running", orders.stream().filter(o -> "RUNNING".equals(o.getStatus())).count());
        result.put("done", orders.stream().filter(o -> "DONE".equals(o.getStatus())).count());
        result.put("abnormal", orders.stream().filter(o -> "ABNORMAL".equals(o.getStatus())).count());
        Map<String, Map<String, Object>> processTasks = new LinkedHashMap<>();
        for (WorkOrderProcess p : processMapper.selectList(new LambdaQueryWrapper<>())) {
            Map<String, Object> task = processTasks.computeIfAbsent(p.getProcessName(), k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("processName", k); m.put("planQty", BigDecimal.ZERO);
                m.put("qualifiedQty", BigDecimal.ZERO); m.put("unqualifiedQty", BigDecimal.ZERO);
                m.put("taskCount", 0);
                return m;
            });
            task.put("planQty", ((BigDecimal) task.get("planQty")).add(nz(p.getInputQty())));
            task.put("qualifiedQty", ((BigDecimal) task.get("qualifiedQty")).add(nz(p.getQualifiedQty())));
            task.put("unqualifiedQty", ((BigDecimal) task.get("unqualifiedQty")).add(nz(p.getUnqualifiedQty())));
            task.put("taskCount", (Integer) task.get("taskCount") + 1);
        }
        result.put("processTasks", processTasks.values());
        List<Map<String, Object>> trend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = LocalDate.now().minusDays(i);
            long created = orders.stream()
                .filter(o -> o.getCreateTime() != null && o.getCreateTime().toLocalDate().equals(day)).count();
            trend.add(Map.of("date", day.toString(), "created", created));
        }
        result.put("trend7d", trend);
        result.put("todoWorkOrders", orders.stream()
            .filter(o -> List.of("PENDING", "RUNNING", "ABNORMAL").contains(o.getStatus()))
            .limit(10).toList());
        result.put("inTransitCount", inTransit().size());
        result.put("queueFailed", queueMapper.selectCount(new LambdaQueryWrapper<WritebackQueue>()
            .eq(WritebackQueue::getStatus, "FAILED")));
        result.put("u8Mode", u8.mode());
        return result;
    }

    public List<U8InterfaceConfig> listInterfaceConfigs() {
        return interfaceConfigMapper.selectList(new LambdaQueryWrapper<U8InterfaceConfig>()
            .orderByAsc(U8InterfaceConfig::getCategory).orderByAsc(U8InterfaceConfig::getId));
    }

    @Transactional
    public void saveInterfaceConfig(MesCommands.SaveInterfaceConfig cmd) {
        U8InterfaceConfig cfg = interfaceConfigMapper.selectById(cmd.id());
        require(cfg != null, "接口配置不存在");
        if (cmd.enabled() != null) cfg.setEnabled(cmd.enabled());
        if (cmd.accountSet() != null) cfg.setAccountSet(cmd.accountSet());
        if (cmd.u8Account() != null) cfg.setU8Account(cmd.u8Account());
        interfaceConfigMapper.updateById(cfg);
    }

    @Transactional
    public U8Data.WritebackResult testInterface(Long id) {
        U8InterfaceConfig cfg = interfaceConfigMapper.selectById(id);
        require(cfg != null, "接口配置不存在");
        long start = System.currentTimeMillis();
        U8Data.WritebackResult result = u8.test(cfg.getInterfaceCode());
        cfg.setLastTestAt(LocalDateTime.now());
        cfg.setLastTestResult(result.success() ? "通过（" + u8.mode() + "）" : result.message());
        interfaceConfigMapper.updateById(cfg);
        callLog(cfg.getInterfaceCode(), "READ", "test", cfg.getLastTestResult(),
            result.success(), System.currentTimeMillis() - start);
        return result;
    }

    public List<U8CallLog> listCallLogs() {
        return callLogMapper.selectList(new LambdaQueryWrapper<U8CallLog>()
            .orderByDesc(U8CallLog::getCreateTime).last("LIMIT 200"));
    }

    public List<Trace> listTraces(String bizType, Long bizId) {
        return traceMapper.selectList(new LambdaQueryWrapper<Trace>()
            .eq(bizType != null && !bizType.isBlank(), Trace::getBizType, bizType)
            .eq(bizId != null, Trace::getBizId, bizId)
            .orderByDesc(Trace::getCreateTime).last("LIMIT 200"));
    }
}
