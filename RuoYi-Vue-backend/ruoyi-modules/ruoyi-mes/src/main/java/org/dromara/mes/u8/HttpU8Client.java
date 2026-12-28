package org.dromara.mes.u8;

import org.dromara.mes.config.MesProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * U8 真接口客户端骨架：对接部署在 U8 应用服务器上的 C# 接口服务（读 SQL 封装 / 写 CO 组件）。
 * 默认关闭（mes.u8.mode=http 才启用）；地址与密钥经配置/环境变量注入。
 * 接口路径与字段口径见设计文档 §6，与 C# 接口服务（u8-interface-service/）三方对齐：
 * 统一信封 {success, code, message, data, voucherNo}；code 取值 OK/MOCK/UNAUTHORIZED/
 * BAD_REQUEST/NOT_IMPLEMENTED/U8_ERROR/INTERNAL。读：源单 POST /api/Sys/SqlQuery（body 带
 * interfaceCode 区分采购/生产订单），主数据 GET /api/Vendor|Inventory|Warehouse/Get、
 * 现存量 GET /api/Inventory/GetCurrentStock（query 带 accountSet/u8Account）；
 * 写：POST /api/*Voucher/Add。鉴权头 X-Api-Key（网关亦接受 X-U8-Token），
 * 回写另带幂等头 X-Idempotency-Key（body idempotentKey 同值兜底）。
 * 网关为 .NET Framework 4.8 x86 OWIN 自宿主（U8 VB6 COM 为 32 位 STA 组件）。
 */
@Component
@ConditionalOnProperty(prefix = "mes.u8", name = "mode", havingValue = "http")
public class HttpU8Client implements U8Client {

    private final MesProperties properties;
    private final RestClient restClient;

    public HttpU8Client(MesProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder()
            .baseUrl(properties.getU8().getBaseUrl())
            .defaultHeader("X-Api-Key", properties.getU8().getApiKey())
            .build();
    }

    @Override public String mode() { return "http"; }

    @Override
    public U8Data.WritebackResult test(String interfaceCode) {
        try {
            Map<?, ?> resp = restClient.post().uri("/api/Sys/Test")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("interfaceCode", interfaceCode,
                    "accountSet", properties.getU8().getAccountSet(),
                    "u8Account", properties.getU8().getAccount()))
                .retrieve().body(Map.class);
            boolean ok = resp != null && Boolean.TRUE.equals(resp.get("success"));
            return ok ? U8Data.WritebackResult.ok("OK")
                      : U8Data.WritebackResult.fail("接口服务返回失败 code="
                + (resp == null ? "NO_RESPONSE" : resp.get("code"))
                + " message=" + (resp == null ? "" : resp.get("message")));
        } catch (Exception e) {
            return U8Data.WritebackResult.fail("接口服务不可达：" + e.getMessage());
        }
    }

    // ---- 读同步：解析接口服务统一信封 data 数组；失败抛错（同步任务记日志），绝不返回空冒充已同步 ----
    @Override public List<U8Data.Vendor> fetchVendors() {
        return rows(getData("/api/Vendor/Get")).stream()
            .map(r -> new U8Data.Vendor(str(r, "vendorCode"), str(r, "name"), str(r, "contact"), str(r, "phone")))
            .toList();
    }
    @Override public List<U8Data.Material> fetchMaterials() {
        return rows(getData("/api/Inventory/Get")).stream()
            .map(r -> new U8Data.Material(str(r, "invCode"), str(r, "name"), str(r, "spec"), str(r, "unit")))
            .toList();
    }
    @Override public List<U8Data.Warehouse> fetchWarehouses() {
        return rows(getData("/api/Warehouse/Get")).stream()
            .map(r -> new U8Data.Warehouse(str(r, "whCode"), str(r, "name")))
            .toList();
    }
    @Override public List<U8Data.Stock> fetchStock() {
        return rows(getData("/api/Inventory/GetCurrentStock")).stream()
            .map(r -> new U8Data.Stock(str(r, "invCode"), str(r, "whCode"), dec(r, "qty")))
            .toList();
    }
    @Override public List<U8Data.PurchaseOrder> fetchPurchaseOrders() {
        return rows(sqlQuery("PURCHASE_ORDER_QUERY")).stream().map(r -> new U8Data.PurchaseOrder(
            str(r, "u8OrderNo"), str(r, "orderType"), str(r, "vendorCode"), str(r, "vendorName"),
            date(r, "orderDate"),
            rows(r.get("lines")).stream().map(l -> new U8Data.PurchaseOrderLine(
                integer(l, "lineNo"), str(l, "invCode"), str(l, "invName"), str(l, "spec"), str(l, "unit"),
                dec(l, "qty"), date(l, "planDate"))).toList())).toList();
    }
    @Override public List<U8Data.ProductionOrder> fetchProductionOrders() {
        return rows(sqlQuery("PRODUCTION_ORDER_QUERY")).stream().map(r -> new U8Data.ProductionOrder(
            str(r, "u8OrderNo"), str(r, "invCode"), str(r, "invName"), str(r, "spec"), str(r, "unit"),
            dec(r, "planQty"), str(r, "whCode"), date(r, "planStartDate"), date(r, "planFinishDate"))).toList();
    }

    private Object getData(String path) {
        Map<?, ?> resp = restClient.get()
            .uri(b -> b.path(path)
                .queryParam("accountSet", properties.getU8().getAccountSet())
                .queryParam("u8Account", properties.getU8().getAccount()).build())
            .retrieve().body(Map.class);
        return unwrap(resp, path);
    }

    private Object sqlQuery(String interfaceCode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("interfaceCode", interfaceCode);
        body.put("accountSet", properties.getU8().getAccountSet());
        body.put("u8Account", properties.getU8().getAccount());
        Map<?, ?> resp = restClient.post().uri("/api/Sys/SqlQuery")
            .contentType(MediaType.APPLICATION_JSON).body(body)
            .retrieve().body(Map.class);
        return unwrap(resp, interfaceCode);
    }

    private Object unwrap(Map<?, ?> resp, String what) {
        if (resp == null || !Boolean.TRUE.equals(resp.get("success"))) {
            throw new IllegalStateException("U8 接口服务读失败[" + what + "] code="
                + (resp == null ? "NO_RESPONSE" : resp.get("code"))
                + " message=" + (resp == null ? "" : resp.get("message")));
        }
        return resp.get("data");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> rows(Object data) {
        if (!(data instanceof List<?> list)) return List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object o : list) if (o instanceof Map<?, ?> m) out.add((Map<String, Object>) m);
        return out;
    }
    private String str(Map<String, Object> r, String k) { Object v = r.get(k); return v == null ? null : String.valueOf(v); }
    private BigDecimal dec(Map<String, Object> r, String k) { Object v = r.get(k); return v == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(v)); }
    private int integer(Map<String, Object> r, String k) { Object v = r.get(k); return v == null ? 0 : new BigDecimal(String.valueOf(v)).intValue(); }
    private LocalDate date(Map<String, Object> r, String k) { String v = str(r, k); return (v == null || v.isBlank()) ? null : LocalDate.parse(v.substring(0, 10)); }

    @Override
    public U8Data.WritebackResult writeback(U8Data.WritebackRequest request) {
        String path = switch (request.interfaceCode()) {
            case "PURCHASE_ARRIVAL_ADD" -> "/api/PurchaseArrivalVoucher/Add";
            case "PURCHASE_REJECT_ADD" -> "/api/PurchaseRejectVoucher/Add";
            case "PURCHASE_IN_ADD" -> "/api/PurchaseInVoucher/Add";
            case "PRODUCT_IN_ADD" -> "/api/ProductInVoucher/Add";
            default -> throw new IllegalArgumentException("未知回写接口：" + request.interfaceCode());
        };
        try {
            Map<?, ?> resp = restClient.post().uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                // 幂等键双通道：头 X-Idempotency-Key（网关优先）+ body idempotentKey（兜底兼容）
                .header("X-Idempotency-Key", request.idempotentKey())
                .body(Map.of(
                    "interfaceCode", request.interfaceCode(),
                    "idempotentKey", request.idempotentKey(),
                    "accountSet", properties.getU8().getAccountSet(),
                    "u8Account", properties.getU8().getAccount(),
                    "bizNo", request.bizNo(),
                    "vendorCode", request.vendorCode() == null ? "" : request.vendorCode(),
                    "whCode", request.whCode() == null ? "" : request.whCode(),
                    "lines", request.lines()))
                .retrieve().body(Map.class);
            if (resp != null && Boolean.TRUE.equals(resp.get("success"))) {
                return U8Data.WritebackResult.ok(String.valueOf(resp.get("voucherNo")));
            }
            return U8Data.WritebackResult.fail("U8 回写失败 code="
                + (resp == null ? "NO_RESPONSE" : resp.get("code"))
                + " message=" + (resp == null ? "" : resp.get("message")));
        } catch (Exception e) {
            return U8Data.WritebackResult.fail("U8 接口服务不可达：" + e.getMessage());
        }
    }

}
