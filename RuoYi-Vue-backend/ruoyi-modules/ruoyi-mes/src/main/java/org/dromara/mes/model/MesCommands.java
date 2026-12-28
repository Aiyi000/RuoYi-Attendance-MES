package org.dromara.mes.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** MES 接口命令 DTO 集合。 */
public final class MesCommands {
    private MesCommands() {}

    public record BindSupplierUser(@NotNull Long userId, @NotBlank String vendorCode) {}

    public record AcceptOrder(@NotNull Boolean accepted) {}

    public record CreateDelivery(@NotNull LocalDate planDate, String remark,
                                 @NotEmpty List<DeliveryLine> lines) {}
    public record DeliveryLine(@NotNull Long orderItemId, @NotNull BigDecimal qty) {}

    public record Receive(@NotBlank String deliveryNo, String qrToken,
                          @NotEmpty List<ReceiveLine> lines) {}
    public record ReceiveLine(@NotNull Long deliveryItemId, @NotNull BigDecimal receivedQty) {}

    public record InspectIncoming(@NotNull Long receiptId, @NotEmpty List<InspectLine> lines,
                                  String photoUrls, String remark) {}
    public record InspectLine(@NotNull Long receiptItemId, @NotNull BigDecimal qualifiedQty,
                              @NotNull BigDecimal unqualifiedQty) {}

    public record Inbound(@NotNull Long receiptItemId, @NotNull BigDecimal qty, @NotBlank String whCode) {}

    public record SaveRoute(String invCode, String invName, String name,
                            @NotEmpty List<RouteStep> steps) {}
    public record RouteStep(@NotBlank String processName, Boolean needInspection, Boolean allowParallel) {}

    public record ReportWork(@NotNull Long processId, @NotNull BigDecimal qualifiedQty,
                             @NotNull BigDecimal unqualifiedQty, String remark) {}

    public record InspectProcess(@NotNull Long processId, @NotNull BigDecimal qualifiedQty,
                                 @NotNull BigDecimal unqualifiedQty, String photoUrls, String remark) {}

    public record ProductInbound(@NotNull Long workOrderId, @NotNull BigDecimal qty, @NotBlank String whCode) {}

    public record SaveInterfaceConfig(@NotNull Long id, Boolean enabled, String accountSet, String u8Account) {}
}
