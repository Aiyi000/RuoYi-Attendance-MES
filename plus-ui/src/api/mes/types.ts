/**
 * MES 前端契约类型（阶段 2）。
 * 对齐后端 ruoyi-mes 的 domain 实体与 model/MesCommands：
 * 雪花 id 经 BigNumberSerializer 输出为 string；BigDecimal 数量输出为 string，
 * 前端统一用 shared/labels 的 num() 转数。日期为 ISO 字符串。
 */
export type MesId = string;
export type Qty = number | string | null;

export interface Supplier {
  id: MesId;
  vendorCode: string;
  name: string;
  contact: string | null;
  phone: string | null;
  enabled: boolean | null;
  u8SyncedAt: string | null;
}

export interface Material {
  id: MesId;
  invCode: string;
  name: string;
  spec: string | null;
  unit: string | null;
  enabled: boolean | null;
  u8SyncedAt: string | null;
}

export interface Warehouse {
  id: MesId;
  whCode: string;
  name: string;
  enabled: boolean | null;
  u8SyncedAt: string | null;
}

export interface StockSnapshot {
  id: MesId;
  invCode: string;
  whCode: string;
  qty: Qty;
  snapshotAt: string | null;
}

export interface PurchaseOrder {
  id: MesId;
  u8OrderNo: string;
  orderType: string;
  vendorCode: string;
  vendorName: string | null;
  orderDate: string | null;
  status: string;
  acceptStatus: string;
  remark: string | null;
}

export interface PurchaseOrderItem {
  id: MesId;
  orderId: MesId;
  lineNo: number;
  invCode: string;
  invName: string | null;
  spec: string | null;
  unit: string | null;
  qty: Qty;
  deliveredQty: Qty;
  receivedQty: Qty;
  inboundQty: Qty;
  planDate: string | null;
}

export interface PurchaseOrderDetail {
  order: PurchaseOrder;
  items: PurchaseOrderItem[];
}

export interface Delivery {
  id: MesId;
  deliveryNo: string;
  vendorCode: string;
  vendorName: string | null;
  status: string;
  planDate: string | null;
  qrToken: string;
  printedAt: string | null;
  remark: string | null;
  createTime?: string | null;
}

export interface DeliveryItem {
  id: MesId;
  deliveryId: MesId;
  orderItemId: MesId;
  u8OrderNo: string | null;
  invCode: string;
  invName: string | null;
  spec: string | null;
  unit: string | null;
  deliveryQty: Qty;
  receivedQty: Qty;
  qualifiedQty: Qty;
  unqualifiedQty: Qty;
  inboundQty: Qty;
}

export interface DeliveryDetail {
  delivery: Delivery;
  items: DeliveryItem[];
}

export interface DeliveryLabel {
  deliveryNo: string;
  invCode: string;
  invName: string | null;
  spec: string;
  qty: Qty;
  unit: string;
  qrContent: string;
}

export interface DeliveryPrint extends DeliveryDetail {
  qrContent: string;
  labels: DeliveryLabel[];
}

export interface InTransitRow {
  deliveryNo: string;
  vendorCode: string;
  vendorName: string | null;
  planDate: string | null;
  u8OrderNo: string | null;
  invCode: string;
  invName: string | null;
  spec: string | null;
  deliveryQty: Qty;
  receivedQty: Qty;
  remainQty: Qty;
  unit: string | null;
  status: string;
}

export interface Receipt {
  id: MesId;
  receiptNo: string;
  deliveryId: MesId;
  deliveryNo: string;
  vendorCode: string;
  status: string;
  receivedAt: string | null;
  operatorName: string | null;
}

export interface ReceiptItem {
  id: MesId;
  receiptId: MesId;
  deliveryItemId: MesId;
  invCode: string;
  receivedQty: Qty;
  qualifiedQty: Qty;
  unqualifiedQty: Qty;
  inboundQty: Qty;
}

export interface ReceiptDetail {
  receipt: Receipt;
  items: ReceiptItem[];
}

export interface QualityInspection {
  id: MesId;
  bizType: string;
  bizId: MesId;
  bizNo: string | null;
  invCode: string | null;
  qualifiedQty: Qty;
  unqualifiedQty: Qty;
  result: string | null;
  inspectorName: string | null;
  inspectedAt: string | null;
  photoUrls: string | null;
  remark: string | null;
}

export interface InboundRecord {
  id: MesId;
  bizType: string;
  bizId: MesId;
  bizNo: string | null;
  invCode: string | null;
  qty: Qty;
  whCode: string | null;
  status: string;
  u8VoucherNo: string | null;
  createTime?: string | null;
}

export interface WritebackQueue {
  id: MesId;
  bizType: string;
  bizId: MesId;
  bizNo: string | null;
  idempotentKey: string;
  status: string;
  retryCount: number;
  nextRetryAt: string | null;
  u8VoucherNo: string | null;
  errorMsg: string | null;
  createTime?: string | null;
}

export interface LedgerRow {
  receiptNo: string;
  deliveryNo: string;
  vendorCode: string;
  invCode: string;
  receivedQty: Qty;
  qualifiedQty: Qty;
  unqualifiedQty: Qty;
  inboundQty: Qty;
  status: string;
  receivedAt: string | null;
}

export interface Reconciliation {
  queueTotal: number;
  queueDone: number;
  queuePending: number;
  queueFailed: number;
  inboundRecords: InboundRecord[];
  failedQueue: WritebackQueue[];
}

export interface ProcessRoute {
  id: MesId;
  invCode: string | null;
  invName: string | null;
  name: string;
  versionNo: number | null;
  enabled: boolean | null;
}

export interface ProcessRouteStep {
  id: MesId;
  routeId: MesId;
  seq: number;
  processName: string;
  needInspection: boolean | null;
  allowParallel: boolean | null;
}

export interface ProcessRouteDetail {
  route: ProcessRoute;
  steps: ProcessRouteStep[];
}

export interface WorkOrder {
  id: MesId;
  workOrderNo: string;
  u8OrderNo: string | null;
  invCode: string;
  invName: string | null;
  spec: string | null;
  unit: string | null;
  planQty: Qty;
  qualifiedQty: Qty;
  unqualifiedQty: Qty;
  inboundQty: Qty;
  whCode: string | null;
  status: string;
  urgent: boolean | null;
  currentProcess: string | null;
  planStartDate: string | null;
  planFinishDate: string | null;
  remark: string | null;
}

export interface WorkOrderProcess {
  id: MesId;
  workOrderId: MesId;
  seq: number;
  processName: string;
  needInspection: boolean | null;
  allowParallel: boolean | null;
  inputQty: Qty;
  qualifiedQty: Qty;
  unqualifiedQty: Qty;
  status: string;
  startedAt: string | null;
  finishedAt: string | null;
  lastOperator: string | null;
}

export interface WorkReport {
  id: MesId;
  workOrderId: MesId;
  processId: MesId;
  processName: string | null;
  qualifiedQty: Qty;
  unqualifiedQty: Qty;
  reporterName: string | null;
  reportedAt: string | null;
  remark: string | null;
}

export interface Trace {
  id: MesId;
  bizType: string;
  bizId: MesId;
  bizNo: string | null;
  action: string;
  detail: string | null;
  operatorName: string | null;
  createTime?: string | null;
}

export interface WorkOrderDetail {
  workOrder: WorkOrder;
  processes: WorkOrderProcess[];
  reports: WorkReport[];
  inspections: QualityInspection[];
  inboundRecords: InboundRecord[];
  traces: Trace[];
}

export interface WorkOrderLabel {
  workOrderNo: string;
  u8OrderNo: string | null;
  invCode: string;
  invName: string | null;
  spec: string | null;
  planQty: Qty;
  unit: string | null;
  currentProcess: string | null;
  qrContent: string;
}

export interface ProcessTask {
  processName: string;
  planQty: Qty;
  qualifiedQty: Qty;
  unqualifiedQty: Qty;
  taskCount: number;
}

export interface Dashboard {
  workOrderTotal: number;
  pending: number;
  running: number;
  done: number;
  abnormal: number;
  processTasks: ProcessTask[];
  trend7d: { date: string; created: number }[];
  todoWorkOrders: WorkOrder[];
  inTransitCount: number;
  queueFailed: number;
  u8Mode: string;
}

export interface U8InterfaceConfig {
  id: MesId;
  interfaceCode: string;
  interfaceName: string;
  category: string;
  method: string;
  path: string;
  accountSet: string | null;
  u8Account: string | null;
  enabled: boolean | null;
  lastTestAt: string | null;
  lastTestResult: string | null;
}

export interface U8CallLog {
  id: MesId;
  interfaceCode: string;
  direction: string;
  requestSummary: string | null;
  responseSummary: string | null;
  success: boolean | null;
  costMs: number | null;
  createTime?: string | null;
}

export interface WritebackResult {
  success: boolean;
  voucherNo: string | null;
  message: string;
}

// ---- 命令 DTO（MesCommands） ----
export interface BindSupplierUserPayload {
  // 雪花 Long 以 string 传输（后端 Jackson 可解析），禁止 number 丢精度
  userId: string;
  vendorCode: string;
}
export interface CreateDeliveryPayload {
  planDate: string;
  remark?: string;
  lines: { orderItemId: MesId; qty: number }[];
}
export interface ReceivePayload {
  deliveryNo: string;
  qrToken?: string;
  lines: { deliveryItemId: MesId; receivedQty: number }[];
}
export interface InspectIncomingPayload {
  receiptId: MesId;
  lines: { receiptItemId: MesId; qualifiedQty: number; unqualifiedQty: number }[];
  photoUrls?: string;
  remark?: string;
}
export interface InboundPayload {
  receiptItemId: MesId;
  qty: number;
  whCode: string;
}
export interface SaveRoutePayload {
  invCode?: string;
  invName?: string;
  name?: string;
  steps: { processName: string; needInspection: boolean; allowParallel: boolean }[];
}
export interface ReportWorkPayload {
  processId: MesId;
  qualifiedQty: number;
  unqualifiedQty: number;
  remark?: string;
}
export interface InspectProcessPayload {
  processId: MesId;
  qualifiedQty: number;
  unqualifiedQty: number;
  photoUrls?: string;
  remark?: string;
}
export interface ProductInboundPayload {
  workOrderId: MesId;
  qty: number;
  whCode: string;
}
export interface SaveInterfaceConfigPayload {
  id: MesId;
  enabled?: boolean;
  accountSet?: string;
  u8Account?: string;
}
