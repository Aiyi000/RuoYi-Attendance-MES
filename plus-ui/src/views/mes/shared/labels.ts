import { computed, ref, type Ref } from 'vue';
import type { Qty } from '@/api/mes/types';

/** BigDecimal 数量后端输出为 string，统一转数（空值 0）。 */
export function num(v: Qty | undefined): number {
  const n = Number(v ?? 0);
  return Number.isFinite(n) ? n : 0;
}

/** 数量展示：去掉无意义尾随零。 */
export function fmtQty(v: Qty | undefined): string {
  const n = num(v);
  return Number.isInteger(n) ? String(n) : String(Math.round(n * 1000) / 1000);
}

export function fmtTime(v: string | null | undefined): string {
  return v ? v.replace('T', ' ').slice(0, 19) : '-';
}

type TagType = 'success' | 'warning' | 'danger' | 'info' | 'primary';
export interface StatusMeta {
  label: string;
  type: TagType;
}

const map = (entries: Record<string, StatusMeta>) => (status: string | null | undefined): StatusMeta =>
  (status && entries[status]) || { label: status || '-', type: 'info' };

/** 送货单状态（设计 §4）。 */
export const deliveryStatus = map({
  DRAFT: { label: '草稿', type: 'info' },
  IN_TRANSIT: { label: '在途', type: 'primary' },
  PART_RECEIVED: { label: '部分收货', type: 'warning' },
  RECEIVED: { label: '已收货', type: 'warning' },
  INBOUNDED: { label: '已入库', type: 'success' },
  REJECTED: { label: '已拒收', type: 'danger' },
});

/** 收货单状态。 */
export const receiptStatus = map({
  RECEIVED: { label: '待质检', type: 'warning' },
  INSPECTED: { label: '已质检', type: 'primary' },
  INBOUNDED: { label: '已入库', type: 'success' },
});

/** 工单状态。 */
export const workOrderStatus = map({
  PENDING: { label: '待执行', type: 'info' },
  RUNNING: { label: '执行中', type: 'primary' },
  DONE: { label: '已完成', type: 'success' },
  ABNORMAL: { label: '异常', type: 'danger' },
});

/** 工序状态。 */
export const processStatus = map({
  NOT_STARTED: { label: '未开始', type: 'info' },
  RUNNING: { label: '进行中', type: 'primary' },
  DONE: { label: '已完成', type: 'success' },
});

/** 回写队列状态。 */
export const queueStatus = map({
  PENDING: { label: '待处理', type: 'warning' },
  PROCESSING: { label: '处理中', type: 'primary' },
  DONE: { label: '已完成', type: 'success' },
  FAILED: { label: '失败待核对', type: 'danger' },
});

/** 采购订单接单状态。 */
export const acceptStatus = map({
  PENDING: { label: '待接单', type: 'warning' },
  ACCEPTED: { label: '已接单', type: 'success' },
  REJECTED: { label: '已拒单', type: 'danger' },
});

export const orderTypeLabel = (t: string | null | undefined): string =>
  t === 'OUTSOURCE' ? '委外订单' : t === 'PURCHASE' ? '采购订单' : t || '-';

export const queueBizLabel = (t: string | null | undefined): string =>
  ({
    ARRIVAL: '采购到货单',
    REJECT: '采购拒收单',
    PURCHASE_IN: '采购入库单',
    PRODUCT_IN: '产成品入库单',
  })[t || ''] || t || '-';

export const interfaceCategoryLabel = (t: string | null | undefined): string =>
  ({ SOURCE: '源单', MASTER: '主数据', WRITEBACK: '回写' })[t || ''] || t || '-';

/**
 * 客户端分页：后端列表接口返回全量（阶段 1 口径），前端筛选后分页展示。
 * 数据量上来后后端加分页参数时，只换数据来源即可。
 */
export function usePager<T>(rows: Ref<T[]>, pageSize = 20) {
  const page = ref(1);
  const size = ref(pageSize);
  const total = computed(() => rows.value.length);
  const paged = computed(() => rows.value.slice((page.value - 1) * size.value, page.value * size.value));
  function resetPage() {
    page.value = 1;
  }
  return { page, size, total, paged, resetPage };
}
