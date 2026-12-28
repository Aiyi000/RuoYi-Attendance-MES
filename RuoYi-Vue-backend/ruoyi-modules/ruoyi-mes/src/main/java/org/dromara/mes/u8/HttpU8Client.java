package org.dromara.mes.u8;

import org.dromara.mes.config.MesProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * U8 真接口客户端骨架：对接部署在 U8 应用服务器上的 C# 接口服务（读 SQL 封装 / 写 CO 组件）。
 * 默认关闭（mes.u8.mode=http 才启用）；地址与密钥经配置/环境变量注入。
 * 接口路径与字段口径见设计文档 §6，真实联调时按接口服务实现逐项对齐。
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
                      : U8Data.WritebackResult.fail("接口服务返回失败：" + resp);
        } catch (Exception e) {
            return U8Data.WritebackResult.fail("接口服务不可达：" + e.getMessage());
        }
    }

    // 读同步：真实联调时按接口服务响应结构解析（当前骨架返回空，避免误把未联调当已同步）
    @Override public List<U8Data.Vendor> fetchVendors() { throw notReady("MASTER_VENDOR"); }
    @Override public List<U8Data.Material> fetchMaterials() { throw notReady("MASTER_MATERIAL"); }
    @Override public List<U8Data.Warehouse> fetchWarehouses() { throw notReady("MASTER_WAREHOUSE"); }
    @Override public List<U8Data.Stock> fetchStock() { throw notReady("INVENTORY_CURRENT"); }
    @Override public List<U8Data.PurchaseOrder> fetchPurchaseOrders() { throw notReady("PURCHASE_ORDER_QUERY"); }
    @Override public List<U8Data.ProductionOrder> fetchProductionOrders() { throw notReady("PRODUCTION_ORDER_QUERY"); }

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
                .body(Map.of(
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
            return U8Data.WritebackResult.fail("U8 回写失败：" + resp);
        } catch (Exception e) {
            return U8Data.WritebackResult.fail("U8 接口服务不可达：" + e.getMessage());
        }
    }

    private UnsupportedOperationException notReady(String code) {
        return new UnsupportedOperationException(
            "HttpU8Client 读接口 " + code + " 尚未联调（需 C# 接口服务与测试账套），请先用 mock 模式");
    }
}
