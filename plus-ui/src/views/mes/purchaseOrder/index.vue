<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Download, RefreshCw } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { PurchaseOrder, PurchaseOrderDetail } from '@/api/mes/types';
import { acceptStatus, fmtQty, num, orderTypeLabel, usePager } from '../shared/labels';

defineOptions({ name: 'MesPurchaseOrder' });

const loading = ref(false);
const syncing = ref(false);
const rows = ref<PurchaseOrder[]>([]);
const query = reactive({ acceptStatus: '', keyword: '' });
const { page, size, total, paged, resetPage } = usePager(rows);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<PurchaseOrderDetail | null>(null);

// 建送货单（分批）：每行填本次送货量，≤ 未送量（服务端校验）
const deliveryForm = reactive({ planDate: '', remark: '', qtys: {} as Record<string, number> });
const deliverySaving = ref(false);

async function load(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await mesApi.listPurchaseOrders(query.acceptStatus || undefined, query.keyword || undefined);
    resetPage();
  } finally {
    loading.value = false;
  }
}

async function sync(): Promise<void> {
  syncing.value = true;
  try {
    const n = await mesApi.syncPurchaseOrders();
    ElMessage.success(`已同步 ${n} 张采购/委外订单`);
    await load();
  } finally {
    syncing.value = false;
  }
}

async function accept(row: PurchaseOrder, accepted: boolean): Promise<void> {
  await ElMessageBox.confirm(
    accepted ? `确认接单 ${row.u8OrderNo}？` : `确认拒单 ${row.u8OrderNo}？拒单后需采购重新协调。`,
    accepted ? '供应商接单' : '供应商拒单',
    { type: accepted ? 'info' : 'warning' },
  );
  await mesApi.acceptPurchaseOrder(row.id, accepted);
  ElMessage.success(accepted ? '已接单' : '已拒单');
  await load();
  if (detailVisible.value && detail.value?.order.id === row.id) await openDetail(row);
}

async function openDetail(row: PurchaseOrder): Promise<void> {
  detailVisible.value = true;
  detailLoading.value = true;
  try {
    detail.value = await mesApi.getPurchaseOrder(row.id as any);
    deliveryForm.planDate = new Date().toISOString().slice(0, 10);
    deliveryForm.remark = '';
    deliveryForm.qtys = Object.fromEntries(
      detail.value.items.map((it) => [it.id, Math.max(0, num(it.qty) - num(it.deliveredQty))]),
    );
  } finally {
    detailLoading.value = false;
  }
}

function remain(it: PurchaseOrderDetail['items'][number]): number {
  return num(it.qty) - num(it.deliveredQty);
}

async function submitDelivery(): Promise<void> {
  if (!detail.value) return;
  if (!deliveryForm.planDate) { ElMessage.warning('请选择计划到货日期'); return; }
  const lines = detail.value.items
    .map((it) => ({ orderItemId: it.id, qty: deliveryForm.qtys[it.id] ?? 0, remain: remain(it), name: it.invName }))
    .filter((l) => l.qty > 0);
  if (!lines.length) { ElMessage.warning('至少填写一行送货数量'); return; }
  const over = lines.find((l) => l.qty > l.remain);
  if (over) { ElMessage.warning(`${over.name} 送货量超过未送量 ${fmtQty(over.remain)}`); return; }
  deliverySaving.value = true;
  try {
    const delivery = await mesApi.createDelivery({
      planDate: deliveryForm.planDate,
      remark: deliveryForm.remark || undefined,
      lines: lines.map(({ orderItemId, qty }) => ({ orderItemId, qty })),
    });
    ElMessage.success(`送货单 ${delivery.deliveryNo} 已创建，请到送货单页打印`);
    detailVisible.value = false;
    await load();
  } finally {
    deliverySaving.value = false;
  }
}

onMounted(() => void load());
</script>

<template>
  <div class="space-y-5">
    <section class="bf-page-header">
      <div>
        <h1 class="text-xl font-bold tracking-tight">采购订单</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          U8 采购/委外订单同步下发，供应商线上接单并分批创建送货单
        </p>
      </div>
      <div class="flex items-center gap-2">
        <el-button :loading="loading" @click="load"><RefreshCw class="w-4 h-4 mr-1.5" />刷新</el-button>
        <el-button v-has-permi="['mes:purchase:sync']" type="primary" :loading="syncing" @click="sync">
          <Download class="w-4 h-4 mr-1.5" />同步 U8 订单
        </el-button>
      </div>
    </section>

    <section class="bf-card p-5 space-y-4">
      <div class="flex flex-wrap items-center gap-3">
        <el-select v-model="query.acceptStatus" placeholder="全部接单状态" clearable style="width: 160px" @change="load">
          <el-option label="待接单" value="PENDING" />
          <el-option label="已接单" value="ACCEPTED" />
          <el-option label="已拒单" value="REJECTED" />
        </el-select>
        <el-input
          v-model="query.keyword"
          placeholder="U8订单号 / 供应商"
          clearable
          style="width: 240px"
          @keyup.enter="load"
          @clear="load"
        />
        <el-button type="primary" @click="load">查询</el-button>
      </div>

      <el-table v-loading="loading" :data="paged" row-key="id" class="w-full">
        <el-table-column prop="u8OrderNo" label="U8订单号" width="160" />
        <el-table-column label="类型" width="100">
          <template #default="{ row }">{{ orderTypeLabel(row.orderType) }}</template>
        </el-table-column>
        <el-table-column label="供应商" min-width="200">
          <template #default="{ row }">{{ row.vendorName }}（{{ row.vendorCode }}）</template>
        </el-table-column>
        <el-table-column prop="orderDate" label="订单日期" width="115" />
        <el-table-column label="接单状态" width="110">
          <template #default="{ row }">
            <el-tag :type="acceptStatus(row.acceptStatus).type" effect="light">
              {{ acceptStatus(row.acceptStatus).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row as any)">详情/送货</el-button>
            <el-button
              v-if="row.acceptStatus === 'PENDING'"
              v-has-permi="['mes:purchase:accept']"
              link
              type="success"
              size="small"
              @click="accept(row as any, true)"
            >
              接单
            </el-button>
            <el-button
              v-if="row.acceptStatus === 'PENDING'"
              v-has-permi="['mes:purchase:accept']"
              link
              type="danger"
              size="small"
              @click="accept(row as any, false)"
            >
              拒单
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        layout="total, sizes, prev, pager, next"
        background
      />
    </section>

    <el-drawer v-model="detailVisible" title="采购订单详情" size="820px" append-to-body>
      <div v-loading="detailLoading" class="space-y-5">
        <template v-if="detail">
          <el-descriptions :column="3" border>
            <el-descriptions-item label="U8订单号">{{ detail.order.u8OrderNo }}</el-descriptions-item>
            <el-descriptions-item label="类型">{{ orderTypeLabel(detail.order.orderType) }}</el-descriptions-item>
            <el-descriptions-item label="接单状态">
              <el-tag :type="acceptStatus(detail.order.acceptStatus).type" effect="light">
                {{ acceptStatus(detail.order.acceptStatus).label }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="供应商">
              {{ detail.order.vendorName }}（{{ detail.order.vendorCode }}）
            </el-descriptions-item>
            <el-descriptions-item label="订单日期">{{ detail.order.orderDate || '-' }}</el-descriptions-item>
            <el-descriptions-item label="备注">{{ detail.order.remark || '-' }}</el-descriptions-item>
          </el-descriptions>

          <el-table :data="detail.items" row-key="id" class="w-full">
            <el-table-column prop="lineNo" label="行" width="45" />
            <el-table-column label="存货" min-width="190">
              <template #default="{ row }">
                {{ row.invName }}<span style="color: var(--bf-text-secondary)">（{{ row.invCode }} {{ row.spec || '' }}）</span>
              </template>
            </el-table-column>
            <el-table-column label="订单/已送/已收/入库" width="190">
              <template #default="{ row }">
                {{ fmtQty(row.qty) }} / {{ fmtQty(row.deliveredQty) }} / {{ fmtQty(row.receivedQty) }} /
                {{ fmtQty(row.inboundQty) }} {{ row.unit || '' }}
              </template>
            </el-table-column>
            <el-table-column prop="planDate" label="计划日期" width="110" />
            <el-table-column label="本次送货" width="170">
              <template #default="{ row }">
                <el-input-number
                  v-model="deliveryForm.qtys[row.id]"
                  :min="0"
                  :max="Math.max(0, remain(row as any))"
                  :precision="3"
                  size="small"
                  style="width: 140px"
                />
              </template>
            </el-table-column>
          </el-table>

          <div v-has-permi="['mes:delivery:write']" class="space-y-3">
            <div class="flex flex-wrap items-center gap-3">
              <span>计划到货</span>
              <el-date-picker v-model="deliveryForm.planDate" type="date" value-format="YYYY-MM-DD" style="width: 170px" />
              <el-input v-model="deliveryForm.remark" placeholder="备注（可选）" style="width: 240px" />
              <el-button type="primary" :loading="deliverySaving" @click="submitDelivery">创建送货单</el-button>
            </div>
            <p class="text-xs" style="color: var(--bf-text-secondary)">
              分批送货：本次送货量不能超过未送量（服务端校验）；创建后到「送货单」页打印送货单与物料标签随货发出。
            </p>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>
