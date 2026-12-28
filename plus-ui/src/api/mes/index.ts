import request from '@/utils/request';
import type {
  BindSupplierUserPayload,
  CreateDeliveryPayload,
  Dashboard,
  Delivery,
  DeliveryDetail,
  DeliveryPrint,
  InboundPayload,
  InboundRecord,
  InspectIncomingPayload,
  InspectProcessPayload,
  InTransitRow,
  LedgerRow,
  Material,
  MesId,
  ProcessRoute,
  ProcessRouteDetail,
  ProductInboundPayload,
  PurchaseOrder,
  PurchaseOrderDetail,
  QualityInspection,
  Receipt,
  ReceiptDetail,
  ReceivePayload,
  Reconciliation,
  ReportWorkPayload,
  SaveInterfaceConfigPayload,
  SaveRoutePayload,
  StockSnapshot,
  Supplier,
  Trace,
  U8CallLog,
  U8InterfaceConfig,
  Warehouse,
  WorkOrder,
  WorkOrderDetail,
  WorkOrderLabel,
  WorkReport,
  WritebackQueue,
  WritebackResult,
} from '@/api/mes/types';

/**
 * MES 接口封装（后端 ruoyi-mes，/mes/**，权限码 mes:<资源>:<动作>）。
 * 照考勤页口径：request 不解包，薄适配返回 data；clientid 由 request 包装统一带。
 */
const BASE = '/mes';

const http = {
  get: <T>(url: string, opts?: { params?: Record<string, unknown> }): Promise<T> =>
    request({ url, method: 'get', params: opts?.params }).then((r: any) => r.data as T),
  post: <T>(url: string, data?: unknown, opts?: { params?: Record<string, unknown> }): Promise<T> =>
    request({ url, method: 'post', data, params: opts?.params }).then((r: any) => r.data as T),
  put: <T>(url: string, data?: unknown): Promise<T> =>
    request({ url, method: 'put', data }).then((r: any) => r.data as T),
};

function cleanParams(params: Record<string, unknown>): Record<string, unknown> {
  return Object.fromEntries(Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== ''));
}

export const mesApi = {
  dashboard: () => http.get<Dashboard>(`${BASE}/dashboard`),

  // 主数据
  syncMaster: () => http.post<Record<string, number>>(`${BASE}/master/sync`),
  listSuppliers: () => http.get<Supplier[]>(`${BASE}/suppliers`),
  bindSupplierUser: (payload: BindSupplierUserPayload) => http.post<void>(`${BASE}/suppliers/bind-user`, payload),
  listMaterials: (keyword?: string) => http.get<Material[]>(`${BASE}/materials`, { params: cleanParams({ keyword }) }),
  listWarehouses: () => http.get<Warehouse[]>(`${BASE}/warehouses`),
  listStock: (keyword?: string) => http.get<StockSnapshot[]>(`${BASE}/stock`, { params: cleanParams({ keyword }) }),

  // 采购订单 / 送货
  syncPurchaseOrders: () => http.post<number>(`${BASE}/purchase-orders/sync`),
  listPurchaseOrders: (acceptStatus?: string, keyword?: string) =>
    http.get<PurchaseOrder[]>(`${BASE}/purchase-orders`, { params: cleanParams({ acceptStatus, keyword }) }),
  getPurchaseOrder: (id: MesId) => http.get<PurchaseOrderDetail>(`${BASE}/purchase-orders/${id}`),
  acceptPurchaseOrder: (id: MesId, accepted: boolean) =>
    http.post<void>(`${BASE}/purchase-orders/${id}/accept`, { accepted }),
  createDelivery: (payload: CreateDeliveryPayload) => http.post<Delivery>(`${BASE}/deliveries`, payload),
  listDeliveries: (status?: string, keyword?: string) =>
    http.get<Delivery[]>(`${BASE}/deliveries`, { params: cleanParams({ status, keyword }) }),
  getDelivery: (id: MesId) => http.get<DeliveryDetail>(`${BASE}/deliveries/${id}`),
  printDelivery: (id: MesId) => http.get<DeliveryPrint>(`${BASE}/deliveries/${id}/print`),
  inTransit: () => http.get<InTransitRow[]>(`${BASE}/in-transit`),

  // 收货 / 质检 / 入库
  receive: (payload: ReceivePayload) => http.post<Receipt>(`${BASE}/receipts`, payload),
  listReceipts: (status?: string) => http.get<Receipt[]>(`${BASE}/receipts`, { params: cleanParams({ status }) }),
  getReceipt: (id: MesId) => http.get<ReceiptDetail>(`${BASE}/receipts/${id}`),
  inspectIncoming: (payload: InspectIncomingPayload) => http.post<QualityInspection>(`${BASE}/quality/incoming`, payload),
  inboundPurchase: (payload: InboundPayload) => http.post<InboundRecord>(`${BASE}/inbound/purchase`, payload),
  ledger: () => http.get<LedgerRow[]>(`${BASE}/ledger`),
  reconciliation: () => http.get<Reconciliation>(`${BASE}/reconciliation`),

  // 回写队列
  listQueue: (status?: string) => http.get<WritebackQueue[]>(`${BASE}/writeback-queue`, { params: cleanParams({ status }) }),
  retryQueue: (id: MesId) => http.post<void>(`${BASE}/writeback-queue/${id}/retry`),
  reconcileDelivery: (deliveryNo: string) =>
    http.post<number>(`${BASE}/writeback-queue/reconcile`, undefined, { params: { deliveryNo } }),
  processQueue: () => http.post<number>(`${BASE}/writeback-queue/process`),

  // 工艺路线 / 工单
  listRoutes: () => http.get<ProcessRoute[]>(`${BASE}/process-routes`),
  getRoute: (id: MesId) => http.get<ProcessRouteDetail>(`${BASE}/process-routes/${id}`),
  saveRoute: (payload: SaveRoutePayload) => http.post<ProcessRoute>(`${BASE}/process-routes`, payload),
  syncWorkOrders: () => http.post<number>(`${BASE}/work-orders/sync`),
  listWorkOrders: (status?: string, keyword?: string) =>
    http.get<WorkOrder[]>(`${BASE}/work-orders`, { params: cleanParams({ status, keyword }) }),
  getWorkOrder: (id: MesId) => http.get<WorkOrderDetail>(`${BASE}/work-orders/${id}`),
  reportWork: (payload: ReportWorkPayload) => http.post<WorkReport>(`${BASE}/work-reports`, payload),
  inspectProcess: (payload: InspectProcessPayload) => http.post<QualityInspection>(`${BASE}/quality/process`, payload),
  productInbound: (payload: ProductInboundPayload) => http.post<InboundRecord>(`${BASE}/inbound/product`, payload),
  setWorkOrderFlags: (id: MesId, flags: { urgent?: boolean; abnormal?: boolean }) =>
    http.post<void>(`${BASE}/work-orders/${id}/flags`, undefined, { params: cleanParams(flags) }),
  workOrderLabel: (id: MesId) => http.get<WorkOrderLabel>(`${BASE}/work-orders/${id}/label`),

  // U8 接口配置
  listInterfaceConfigs: () => http.get<U8InterfaceConfig[]>(`${BASE}/u8-interfaces`),
  saveInterfaceConfig: (payload: SaveInterfaceConfigPayload) => http.put<void>(`${BASE}/u8-interfaces`, payload),
  testInterface: (id: MesId) => http.post<WritebackResult>(`${BASE}/u8-interfaces/${id}/test`),
  listCallLogs: () => http.get<U8CallLog[]>(`${BASE}/u8-call-logs`),
  listTraces: (bizType?: string, bizId?: MesId) =>
    http.get<Trace[]>(`${BASE}/traces`, { params: cleanParams({ bizType, bizId }) }),
};
