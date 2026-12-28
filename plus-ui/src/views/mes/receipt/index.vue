<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { Play, RefreshCw, ScanLine } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { DeliveryDetail, Receipt, ReceiptDetail, Warehouse, WritebackQueue } from '@/api/mes/types';
import { fmtQty, fmtTime, num, queueBizLabel, queueStatus, receiptStatus, usePager } from '../shared/labels';

defineOptions({ name: 'MesReceipt' });

const tab = ref<'receipts' | 'queue'>('receipts');
const warehouses = ref<Warehouse[]>([]);

// ---- 收货单列表 ----
const loading = ref(false);
const rows = ref<Receipt[]>([]);
const statusFilter = ref('');
const pager = usePager(rows);

async function loadReceipts(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await mesApi.listReceipts(statusFilter.value || undefined);
    pager.resetPage();
  } finally {
    loading.value = false;
  }
}

// ---- 扫码收货 ----
const scanVisible = ref(false);
const scanInput = ref('');
const scanLoading = ref(false);
const scanDetail = ref<DeliveryDetail | null>(null);
const scanQtys = reactive<Record<string, number>>({});
const receiving = ref(false);

function openScan(): void {
  scanInput.value = '';
  scanDetail.value = null;
  scanVisible.value = true;
}

async function lookupDelivery(): Promise<void> {
  const raw = scanInput.value.trim();
  if (!raw) { ElMessage.warning('请扫描或输入送货单号'); return; }
  const deliveryNo = raw.split(':')[0];
  scanLoading.value = true;
  try {
    const list = await mesApi.listDeliveries(undefined, deliveryNo);
    const hit = list.find((d) => d.deliveryNo === deliveryNo) ?? list[0];
    if (!hit) { ElMessage.warning(`未找到送货单 ${deliveryNo}`); return; }
    scanDetail.value = await mesApi.getDelivery(hit.id);
    for (const it of scanDetail.value.items) {
      scanQtys[it.id] = Math.max(0, num(it.deliveryQty) - num(it.receivedQty));
    }
  } finally {
    scanLoading.value = false;
  }
}

async function submitReceive(): Promise<void> {
  if (!scanDetail.value) return;
  const lines = scanDetail.value.items
    .map((it) => ({
      deliveryItemId: it.id,
      receivedQty: scanQtys[it.id] ?? 0,
      remain: num(it.deliveryQty) - num(it.receivedQty),
      name: it.invName,
    }))
    .filter((l) => l.receivedQty > 0);
  if (!lines.length) { ElMessage.warning('至少填写一行实收数量'); return; }
  const over = lines.find((l) => l.receivedQty > l.remain);
  if (over) { ElMessage.warning(`${over.name} 实收超过未收量 ${fmtQty(over.remain)}`); return; }
  receiving.value = true;
  try {
    const raw = scanInput.value.trim();
    const receipt = await mesApi.receive({
      deliveryNo: scanDetail.value.delivery.deliveryNo,
      qrToken: raw.includes(':') ? raw.split(':')[1] : undefined,
      lines: lines.map(({ deliveryItemId, receivedQty }) => ({ deliveryItemId, receivedQty })),
    });
    ElMessage.success(`收货单 ${receipt.receiptNo} 已生成，U8 到货回写已入队`);
    scanVisible.value = false;
    await loadReceipts();
  } finally {
    receiving.value = false;
  }
}

// ---- 收货详情：质检 + 入库 ----
const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<ReceiptDetail | null>(null);
const inspectForm = reactive<Record<string, { qualifiedQty: number; unqualifiedQty: number }>>({});
const inboundForm = reactive<Record<string, { qty: number; whCode: string }>>({});
const detailSaving = ref(false);

async function openDetail(row: Receipt): Promise<void> {
  detailVisible.value = true;
  detailLoading.value = true;
  try {
    detail.value = await mesApi.getReceipt(row.id as any);
    if (!warehouses.value.length) warehouses.value = await mesApi.listWarehouses().catch(() => []);
    for (const it of detail.value.items) {
      inspectForm[it.id] = {
        qualifiedQty: Math.max(0, num(it.receivedQty) - num(it.unqualifiedQty)),
        unqualifiedQty: num(it.unqualifiedQty),
      };
      inboundForm[it.id] = {
        qty: Math.max(0, num(it.qualifiedQty) - num(it.inboundQty)),
        whCode: warehouses.value[0]?.whCode || '',
      };
    }
  } finally {
    detailLoading.value = false;
  }
}

async function submitInspect(): Promise<void> {
  if (!detail.value) return;
  const lines = detail.value.items.map((it) => ({
    receiptItemId: it.id,
    qualifiedQty: inspectForm[it.id]?.qualifiedQty ?? 0,
    unqualifiedQty: inspectForm[it.id]?.unqualifiedQty ?? 0,
    receivedQty: num(it.receivedQty),
    invCode: it.invCode,
  }));
  const bad = lines.find((l) => Math.abs(l.qualifiedQty + l.unqualifiedQty - l.receivedQty) > 0.0005);
  if (bad) { ElMessage.warning(`${bad.invCode} 合格+不合格须等于实收 ${fmtQty(bad.receivedQty)}`); return; }
  detailSaving.value = true;
  try {
    await mesApi.inspectIncoming({
      receiptId: detail.value.receipt.id,
      lines: lines.map(({ receiptItemId, qualifiedQty, unqualifiedQty }) => ({
        receiptItemId,
        qualifiedQty,
        unqualifiedQty,
      })),
    });
    ElMessage.success('质检判定已保存（不合格量将回写 U8 拒收单）');
    await openDetail(detail.value.receipt);
    await loadReceipts();
  } finally {
    detailSaving.value = false;
  }
}

async function submitInbound(itemId: string): Promise<void> {
  const it = detail.value?.items.find((i) => i.id === itemId);
  const form = inboundForm[itemId];
  if (!it || !form) return;
  const remain = num(it.qualifiedQty) - num(it.inboundQty);
  if (form.qty <= 0) { ElMessage.warning('入库数量必须大于 0'); return; }
  if (form.qty > remain) { ElMessage.warning(`入库量不能超过合格未入量 ${fmtQty(remain)}`); return; }
  if (!form.whCode) { ElMessage.warning('请选择入库仓库'); return; }
  detailSaving.value = true;
  try {
    await mesApi.inboundPurchase({ receiptItemId: itemId, qty: form.qty, whCode: form.whCode });
    ElMessage.success('已入库，U8 采购入库回写已入队');
    if (detail.value) await openDetail(detail.value.receipt);
    await loadReceipts();
  } finally {
    detailSaving.value = false;
  }
}

// ---- 回写队列 ----
const queueLoading = ref(false);
const queueRows = ref<WritebackQueue[]>([]);
const queueStatusFilter = ref('');
const queuePager = usePager(queueRows);
const reconcileNo = ref('');

async function loadQueue(): Promise<void> {
  queueLoading.value = true;
  try {
    queueRows.value = await mesApi.listQueue(queueStatusFilter.value || undefined);
    queuePager.resetPage();
  } finally {
    queueLoading.value = false;
  }
}

async function retry(row: WritebackQueue): Promise<void> {
  await mesApi.retryQueue(row.id as any);
  ElMessage.success('已重新入队，等待处理');
  await loadQueue();
}

async function reconcile(): Promise<void> {
  if (!reconcileNo.value.trim()) { ElMessage.warning('请输入送货单号'); return; }
  const n = await mesApi.reconcileDelivery(reconcileNo.value.trim());
  ElMessage.success(`已核对整单，${n} 条回写重新入队`);
  await loadQueue();
}

async function processNow(): Promise<void> {
  const n = await mesApi.processQueue();
  ElMessage.success(`队列处理完成，成功 ${n} 条`);
  await loadQueue();
}

onMounted(() => void loadReceipts());
</script>

<template>
  <div class="space-y-5">
    <section class="bf-page-header">
      <div>
        <h1 class="text-xl font-bold tracking-tight">收货队列</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          扫码收货 → 来料质检 → 分批入库，U8 回写异步队列（失败可核对重试）
        </p>
      </div>
      <div class="flex items-center gap-2">
        <el-button :loading="loading || queueLoading" @click="tab === 'receipts' ? loadReceipts() : loadQueue()">
          <RefreshCw class="w-4 h-4 mr-1.5" />刷新
        </el-button>
        <el-button v-has-permi="['mes:receipt:write']" type="primary" @click="openScan">
          <ScanLine class="w-4 h-4 mr-1.5" />扫码收货
        </el-button>
      </div>
    </section>

    <section class="bf-card p-5">
      <el-tabs v-model="tab" @tab-change="(t: string) => t === 'queue' && loadQueue()">
        <el-tab-pane label="收货单" name="receipts">
          <div class="space-y-4">
            <div class="flex items-center gap-3">
              <el-select v-model="statusFilter" placeholder="全部状态" clearable style="width: 150px" @change="loadReceipts">
                <el-option label="待质检" value="RECEIVED" />
                <el-option label="已质检" value="INSPECTED" />
                <el-option label="已入库" value="INBOUNDED" />
              </el-select>
            </div>
            <el-table v-loading="loading" :data="pager.paged.value" row-key="id" class="w-full">
              <el-table-column prop="receiptNo" label="收货单号" width="175" />
              <el-table-column prop="deliveryNo" label="送货单号" width="170" />
              <el-table-column prop="vendorCode" label="供应商编码" width="130" />
              <el-table-column label="状态" width="110">
                <template #default="{ row }">
                  <el-tag :type="receiptStatus(row.status).type" effect="light">
                    {{ receiptStatus(row.status).label }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="operatorName" label="收货人" width="110" />
              <el-table-column label="收货时间" width="175">
                <template #default="{ row }">{{ fmtTime(row.receivedAt) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="150" fixed="right">
                <template #default="{ row }">
                  <el-button link type="primary" size="small" @click="openDetail(row as any)">详情/质检/入库</el-button>
                </template>
              </el-table-column>
            </el-table>
            <el-pagination
              v-model:current-page="pager.page.value"
              v-model:page-size="pager.size.value"
              :total="pager.total.value"
              layout="total, sizes, prev, pager, next"
              background
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="U8 回写队列" name="queue">
          <div class="space-y-4">
            <div class="flex flex-wrap items-center gap-3">
              <el-select v-model="queueStatusFilter" placeholder="全部状态" clearable style="width: 160px" @change="loadQueue">
                <el-option label="待处理" value="PENDING" />
                <el-option label="处理中" value="PROCESSING" />
                <el-option label="已完成" value="DONE" />
                <el-option label="失败待核对" value="FAILED" />
              </el-select>
              <el-input v-model="reconcileNo" placeholder="按送货单号核对整单" clearable style="width: 220px" />
              <el-button v-has-permi="['mes:queue:write']" @click="reconcile">核对整单</el-button>
              <el-button v-has-permi="['mes:queue:write']" type="primary" @click="processNow">
                <Play class="w-4 h-4 mr-1.5" />立即处理队列
              </el-button>
            </div>
            <el-table v-loading="queueLoading" :data="queuePager.paged.value" row-key="id" class="w-full">
              <el-table-column label="回写单据" width="130">
                <template #default="{ row }">{{ queueBizLabel(row.bizType) }}</template>
              </el-table-column>
              <el-table-column prop="bizNo" label="业务单号" width="175" />
              <el-table-column label="状态" width="120">
                <template #default="{ row }">
                  <el-tag :type="queueStatus(row.status).type" effect="light">{{ queueStatus(row.status).label }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="u8VoucherNo" label="U8单号" width="160" />
              <el-table-column prop="retryCount" label="重试" width="70" />
              <el-table-column prop="errorMsg" label="失败原因" min-width="200" show-overflow-tooltip />
              <el-table-column label="创建时间" width="175">
                <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="100" fixed="right">
                <template #default="{ row }">
                  <el-button
                    v-if="row.status === 'FAILED'"
                    v-has-permi="['mes:queue:write']"
                    link
                    type="primary"
                    size="small"
                    @click="retry(row as any)"
                  >
                    重试
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
            <el-pagination
              v-model:current-page="queuePager.page.value"
              v-model:page-size="queuePager.size.value"
              :total="queuePager.total.value"
              layout="total, sizes, prev, pager, next"
              background
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </section>

    <el-dialog v-model="scanVisible" title="扫码收货" width="820px" append-to-body>
      <div class="space-y-4">
        <div class="flex items-center gap-3">
          <el-input
            v-model="scanInput"
            placeholder="扫描送货单二维码或输入送货单号，回车查询"
            clearable
            class="flex-1"
            @keyup.enter="lookupDelivery"
          />
          <el-button type="primary" :loading="scanLoading" @click="lookupDelivery">查询送货单</el-button>
        </div>
        <template v-if="scanDetail">
          <el-descriptions :column="3" border>
            <el-descriptions-item label="送货单号">{{ scanDetail.delivery.deliveryNo }}</el-descriptions-item>
            <el-descriptions-item label="供应商">
              {{ scanDetail.delivery.vendorName }}（{{ scanDetail.delivery.vendorCode }}）
            </el-descriptions-item>
            <el-descriptions-item label="计划到货">{{ scanDetail.delivery.planDate || '-' }}</el-descriptions-item>
          </el-descriptions>
          <el-table :data="scanDetail.items" row-key="id" class="w-full">
            <el-table-column label="存货" min-width="200">
              <template #default="{ row }">
                {{ row.invName }}<span style="color: var(--bf-text-secondary)">（{{ row.invCode }} {{ row.spec || '' }}）</span>
              </template>
            </el-table-column>
            <el-table-column label="送货/已收/未收" width="180">
              <template #default="{ row }">
                {{ fmtQty(row.deliveryQty) }} / {{ fmtQty(row.receivedQty) }} /
                {{ fmtQty(num(row.deliveryQty) - num(row.receivedQty)) }} {{ row.unit || '' }}
              </template>
            </el-table-column>
            <el-table-column label="本次实收" width="180">
              <template #default="{ row }">
                <el-input-number
                  v-model="scanQtys[row.id]"
                  :min="0"
                  :max="Math.max(0, num(row.deliveryQty) - num(row.receivedQty))"
                  :precision="3"
                  size="small"
                  style="width: 150px"
                />
              </template>
            </el-table-column>
          </el-table>
          <p class="text-xs" style="color: var(--bf-text-secondary)">
            实收不能超过未收量（服务端校验）；确认后生成收货单并把 U8 到货单回写入队。
          </p>
        </template>
      </div>
      <template #footer>
        <el-button @click="scanVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!scanDetail" :loading="receiving" @click="submitReceive">确认收货</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" title="收货详情" size="860px" append-to-body>
      <div v-loading="detailLoading" class="space-y-5">
        <template v-if="detail">
          <el-descriptions :column="3" border>
            <el-descriptions-item label="收货单号">{{ detail.receipt.receiptNo }}</el-descriptions-item>
            <el-descriptions-item label="送货单号">{{ detail.receipt.deliveryNo }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="receiptStatus(detail.receipt.status).type" effect="light">
                {{ receiptStatus(detail.receipt.status).label }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="收货人">{{ detail.receipt.operatorName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="收货时间">{{ fmtTime(detail.receipt.receivedAt) }}</el-descriptions-item>
            <el-descriptions-item label="供应商编码">{{ detail.receipt.vendorCode }}</el-descriptions-item>
          </el-descriptions>

          <h3 class="font-bold">来料质检（合格 + 不合格 = 实收）</h3>
          <el-table :data="detail.items" row-key="id" class="w-full">
            <el-table-column prop="invCode" label="存货编码" width="150" />
            <el-table-column label="实收" width="100">
              <template #default="{ row }">{{ fmtQty(row.receivedQty) }}</template>
            </el-table-column>
            <el-table-column label="合格" width="170">
              <template #default="{ row }">
                <el-input-number
                  v-model="inspectForm[row.id].qualifiedQty"
                  :min="0"
                  :precision="3"
                  size="small"
                  style="width: 140px"
                  @change="(v: number) => (inspectForm[row.id].unqualifiedQty = Math.max(0, num(row.receivedQty) - (v || 0)))"
                />
              </template>
            </el-table-column>
            <el-table-column label="不合格" width="170">
              <template #default="{ row }">
                <el-input-number
                  v-model="inspectForm[row.id].unqualifiedQty"
                  :min="0"
                  :precision="3"
                  size="small"
                  style="width: 140px"
                  @change="(v: number) => (inspectForm[row.id].qualifiedQty = Math.max(0, num(row.receivedQty) - (v || 0)))"
                />
              </template>
            </el-table-column>
            <el-table-column label="已入库" width="100">
              <template #default="{ row }">{{ fmtQty(row.inboundQty) }}</template>
            </el-table-column>
          </el-table>
          <el-button v-has-permi="['mes:quality:write']" type="primary" :loading="detailSaving" @click="submitInspect">
            保存质检判定
          </el-button>

          <h3 class="font-bold">分批入库（入库量 ≤ 合格未入量）</h3>
          <el-table :data="detail.items" row-key="id" class="w-full">
            <el-table-column prop="invCode" label="存货编码" width="150" />
            <el-table-column label="合格/已入/未入" width="180">
              <template #default="{ row }">
                {{ fmtQty(row.qualifiedQty) }} / {{ fmtQty(row.inboundQty) }} /
                {{ fmtQty(num(row.qualifiedQty) - num(row.inboundQty)) }}
              </template>
            </el-table-column>
            <el-table-column label="本次入库" width="170">
              <template #default="{ row }">
                <el-input-number
                  v-model="inboundForm[row.id].qty"
                  :min="0"
                  :max="Math.max(0, num(row.qualifiedQty) - num(row.inboundQty))"
                  :precision="3"
                  size="small"
                  style="width: 140px"
                />
              </template>
            </el-table-column>
            <el-table-column label="仓库" width="200">
              <template #default="{ row }">
                <el-select v-model="inboundForm[row.id].whCode" placeholder="选择仓库" size="small" class="w-full">
                  <el-option v-for="w in warehouses" :key="w.whCode" :label="`${w.name}（${w.whCode}）`" :value="w.whCode" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ row }">
                <el-button
                  v-has-permi="['mes:inbound:write']"
                  link
                  type="primary"
                  size="small"
                  :loading="detailSaving"
                  @click="submitInbound(row.id as any)"
                >
                  入库
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </div>
    </el-drawer>
  </div>
</template>
