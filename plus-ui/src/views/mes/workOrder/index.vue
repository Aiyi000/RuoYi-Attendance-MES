<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { Download, Printer, RefreshCw } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { Warehouse, WorkOrder, WorkOrderDetail, WorkOrderProcess } from '@/api/mes/types';
import { fmtQty, fmtTime, num, processStatus, usePager, workOrderStatus } from '../shared/labels';
import PrintPreview from '../components/PrintPreview.vue';

defineOptions({ name: 'MesWorkOrder' });

const loading = ref(false);
const syncing = ref(false);
const rows = ref<WorkOrder[]>([]);
const query = reactive({ status: '', keyword: '' });
const { page, size, total, paged, resetPage } = usePager(rows);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<WorkOrderDetail | null>(null);
const warehouses = ref<Warehouse[]>([]);
const printRef = ref<InstanceType<typeof PrintPreview> | null>(null);

// 报工 / 过程质检 / 入库弹窗（共用数量表单，服务端做数量守恒校验，前端先提示）
const actionVisible = ref(false);
const actionKind = ref<'report' | 'inspect' | 'inbound'>('report');
const actionProcess = ref<WorkOrderProcess | null>(null);
const actionForm = reactive({ qualifiedQty: 0, unqualifiedQty: 0, qty: 0, whCode: '', remark: '' });
const actionSaving = ref(false);

const actionTitle = computed(
  () => ({ report: '工序报工', inspect: '过程质检', inbound: '产成品分批入库' })[actionKind.value],
);
const remainPlan = computed(() => {
  if (!detail.value || !actionProcess.value) return 0;
  return num(detail.value.workOrder.planQty) - num(actionProcess.value.qualifiedQty) - num(actionProcess.value.unqualifiedQty);
});
const remainInbound = computed(() =>
  detail.value ? num(detail.value.workOrder.qualifiedQty) - num(detail.value.workOrder.inboundQty) : 0,
);

async function load(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await mesApi.listWorkOrders(query.status || undefined, query.keyword || undefined);
    resetPage();
  } finally {
    loading.value = false;
  }
}

async function sync(): Promise<void> {
  syncing.value = true;
  try {
    const n = await mesApi.syncWorkOrders();
    ElMessage.success(`已从 U8 下发 ${n} 张工单`);
    await load();
  } finally {
    syncing.value = false;
  }
}

async function openDetail(row: WorkOrder): Promise<void> {
  detailVisible.value = true;
  detailLoading.value = true;
  try {
    detail.value = await mesApi.getWorkOrder(row.id as any);
    if (!warehouses.value.length) warehouses.value = await mesApi.listWarehouses().catch(() => []);
  } finally {
    detailLoading.value = false;
  }
}

async function refreshDetail(): Promise<void> {
  if (detail.value) detail.value = await mesApi.getWorkOrder(detail.value.workOrder.id);
  await load();
}

function openAction(kind: typeof actionKind.value, process?: WorkOrderProcess): void {
  actionKind.value = kind;
  actionProcess.value = process ?? null;
  Object.assign(actionForm, {
    qualifiedQty: 0,
    unqualifiedQty: 0,
    qty: kind === 'inbound' ? Math.max(0, remainInbound.value) : 0,
    whCode: detail.value?.workOrder.whCode || warehouses.value[0]?.whCode || '',
    remark: '',
  });
  actionVisible.value = true;
}

async function submitAction(): Promise<void> {
  if (!detail.value) return;
  if (actionKind.value !== 'inbound') {
    if (actionForm.qualifiedQty < 0 || actionForm.unqualifiedQty < 0) { ElMessage.warning('数量不能为负'); return; }
    if (actionForm.qualifiedQty + actionForm.unqualifiedQty <= 0) { ElMessage.warning('合格与不合格不能同时为 0'); return; }
    if (actionKind.value === 'report' && actionForm.qualifiedQty + actionForm.unqualifiedQty > remainPlan.value) {
      { ElMessage.warning(`报工累计不能超过计划量（本序剩余 ${fmtQty(remainPlan.value)}）`); return; }
    }
  } else {
    if (actionForm.qty <= 0) { ElMessage.warning('入库数量必须大于 0'); return; }
    if (actionForm.qty > remainInbound.value) {
      { ElMessage.warning(`入库量不能超过合格未入量（剩余 ${fmtQty(remainInbound.value)}）`); return; }
    }
    if (!actionForm.whCode) { ElMessage.warning('请选择入库仓库'); return; }
  }
  actionSaving.value = true;
  try {
    if (actionKind.value === 'report' && actionProcess.value) {
      await mesApi.reportWork({
        processId: actionProcess.value.id,
        qualifiedQty: actionForm.qualifiedQty,
        unqualifiedQty: actionForm.unqualifiedQty,
        remark: actionForm.remark || undefined,
      });
      ElMessage.success('报工成功');
    } else if (actionKind.value === 'inspect' && actionProcess.value) {
      await mesApi.inspectProcess({
        processId: actionProcess.value.id,
        qualifiedQty: actionForm.qualifiedQty,
        unqualifiedQty: actionForm.unqualifiedQty,
        remark: actionForm.remark || undefined,
      });
      ElMessage.success('质检记录已保存');
    } else {
      await mesApi.productInbound({
        workOrderId: detail.value.workOrder.id,
        qty: actionForm.qty,
        whCode: actionForm.whCode,
      });
      ElMessage.success('已入库，U8 回写已入队');
    }
    actionVisible.value = false;
    await refreshDetail();
  } finally {
    actionSaving.value = false;
  }
}

async function toggleFlag(row: WorkOrder, flag: 'urgent' | 'abnormal'): Promise<void> {
  const current = flag === 'urgent' ? row.urgent : row.status === 'ABNORMAL';
  await mesApi.setWorkOrderFlags(row.id, { [flag]: !current });
  ElMessage.success('标记已更新');
  if (detailVisible.value) await refreshDetail();
  else await load();
}

async function printLabel(row: WorkOrder): Promise<void> {
  const label = await mesApi.workOrderLabel(row.id as any);
  await printRef.value?.openWorkOrderLabel(label);
}

function progress(row: WorkOrder): number {
  const plan = num(row.planQty);
  return plan > 0 ? Math.min(100, Math.round((num(row.qualifiedQty) / plan) * 100)) : 0;
}

onMounted(() => void load());
</script>

<template>
  <div class="space-y-5">
    <section class="bf-page-header">
      <div>
        <h1 class="text-xl font-bold tracking-tight">工单中心</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          U8 生产订单下发为工单，按工艺路线工序报工、过程质检、分批入库
        </p>
      </div>
      <div class="flex items-center gap-2">
        <el-button :loading="loading" @click="load"><RefreshCw class="w-4 h-4 mr-1.5" />刷新</el-button>
        <el-button v-has-permi="['mes:work-order:sync']" type="primary" :loading="syncing" @click="sync">
          <Download class="w-4 h-4 mr-1.5" />从 U8 下发
        </el-button>
      </div>
    </section>

    <section class="bf-card p-5 space-y-4">
      <div class="flex flex-wrap items-center gap-3">
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 150px" @change="load">
          <el-option label="待执行" value="PENDING" />
          <el-option label="执行中" value="RUNNING" />
          <el-option label="已完成" value="DONE" />
          <el-option label="异常" value="ABNORMAL" />
        </el-select>
        <el-input
          v-model="query.keyword"
          placeholder="工单号 / U8订单 / 产品"
          clearable
          style="width: 240px"
          @keyup.enter="load"
          @clear="load"
        />
        <el-button type="primary" @click="load">查询</el-button>
      </div>

      <el-table v-loading="loading" :data="paged" row-key="id" class="w-full">
        <el-table-column prop="workOrderNo" label="工单号" width="175" />
        <el-table-column prop="u8OrderNo" label="U8生产订单" width="140" />
        <el-table-column label="产品" min-width="190">
          <template #default="{ row }">
            {{ row.invName }}<span style="color: var(--bf-text-secondary)">（{{ row.invCode }} {{ row.spec || '' }}）</span>
          </template>
        </el-table-column>
        <el-table-column label="计划/合格/不合格/入库" width="190">
          <template #default="{ row }">
            {{ fmtQty(row.planQty) }} / {{ fmtQty(row.qualifiedQty) }} / {{ fmtQty(row.unqualifiedQty) }} /
            {{ fmtQty(row.inboundQty) }} {{ row.unit || '' }}
          </template>
        </el-table-column>
        <el-table-column label="进度" width="150">
          <template #default="{ row }"><el-progress :percentage="progress(row as any)" :stroke-width="8" /></template>
        </el-table-column>
        <el-table-column prop="currentProcess" label="当前工序" width="110" />
        <el-table-column label="状态" width="130">
          <template #default="{ row }">
            <el-tag :type="workOrderStatus(row.status).type" effect="light">
              {{ workOrderStatus(row.status).label }}
            </el-tag>
            <el-tag v-if="row.urgent" type="danger" effect="light" class="ml-1">加急</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row as any)">详情/报工</el-button>
            <el-button v-has-permi="['mes:work-order:print']" link type="primary" size="small" @click="printLabel(row as any)">
              <Printer class="w-3.5 h-3.5 mr-1" />标签
            </el-button>
            <el-button v-has-permi="['mes:work-order:write']" link size="small" @click="toggleFlag(row as any, 'urgent')">
              {{ row.urgent ? '取消加急' : '加急' }}
            </el-button>
            <el-button v-has-permi="['mes:work-order:write']" link size="small" @click="toggleFlag(row as any, 'abnormal')">
              {{ row.status === 'ABNORMAL' ? '清除异常' : '标异常' }}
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

    <el-drawer v-model="detailVisible" title="工单详情" size="760px" append-to-body>
      <div v-loading="detailLoading" class="space-y-5">
        <template v-if="detail">
          <el-descriptions :column="3" border>
            <el-descriptions-item label="工单号">{{ detail.workOrder.workOrderNo }}</el-descriptions-item>
            <el-descriptions-item label="U8生产订单">{{ detail.workOrder.u8OrderNo || '-' }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="workOrderStatus(detail.workOrder.status).type" effect="light">
                {{ workOrderStatus(detail.workOrder.status).label }}
              </el-tag>
              <el-tag v-if="detail.workOrder.urgent" type="danger" effect="light" class="ml-1">加急</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="产品">
              {{ detail.workOrder.invName }}（{{ detail.workOrder.invCode }}）
            </el-descriptions-item>
            <el-descriptions-item label="计划/合格/入库">
              {{ fmtQty(detail.workOrder.planQty) }} / {{ fmtQty(detail.workOrder.qualifiedQty) }} /
              {{ fmtQty(detail.workOrder.inboundQty) }} {{ detail.workOrder.unit || '' }}
            </el-descriptions-item>
            <el-descriptions-item label="计划日期">
              {{ detail.workOrder.planStartDate || '-' }} ~ {{ detail.workOrder.planFinishDate || '-' }}
            </el-descriptions-item>
          </el-descriptions>

          <div class="flex items-center justify-between">
            <h3 class="font-bold">工序进度</h3>
            <el-button v-has-permi="['mes:inbound:write']" type="primary" size="small" @click="openAction('inbound')">
              产成品入库（合格未入 {{ fmtQty(remainInbound) }}）
            </el-button>
          </div>
          <el-table :data="detail.processes" row-key="id" class="w-full">
            <el-table-column prop="seq" label="#" width="45" />
            <el-table-column prop="processName" label="工序" min-width="110" />
            <el-table-column label="投入/合格/不合格" width="165">
              <template #default="{ row }">
                {{ fmtQty(row.inputQty) }} / {{ fmtQty(row.qualifiedQty) }} / {{ fmtQty(row.unqualifiedQty) }}
              </template>
            </el-table-column>
            <el-table-column label="状态" width="95">
              <template #default="{ row }">
                <el-tag :type="processStatus(row.status).type" effect="light">{{ processStatus(row.status).label }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="lastOperator" label="操作人" width="90" />
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-button v-has-permi="['mes:report:write']" link type="primary" size="small" @click="openAction('report', row as any)">
                  报工
                </el-button>
                <el-button v-has-permi="['mes:quality:write']" link type="primary" size="small" @click="openAction('inspect', row as any)">
                  质检
                </el-button>
              </template>
            </el-table-column>
          </el-table>

          <el-tabs>
            <el-tab-pane label="报工记录">
              <el-table :data="detail.reports" row-key="id" class="w-full">
                <el-table-column prop="processName" label="工序" width="110" />
                <el-table-column label="合格/不合格" width="130">
                  <template #default="{ row }">{{ fmtQty(row.qualifiedQty) }} / {{ fmtQty(row.unqualifiedQty) }}</template>
                </el-table-column>
                <el-table-column prop="reporterName" label="报工人" width="100" />
                <el-table-column label="时间" width="165">
                  <template #default="{ row }">{{ fmtTime(row.reportedAt) }}</template>
                </el-table-column>
                <el-table-column prop="remark" label="备注" min-width="120" />
              </el-table>
            </el-tab-pane>
            <el-tab-pane label="质检记录">
              <el-table :data="detail.inspections" row-key="id" class="w-full">
                <el-table-column label="合格/不合格" width="130">
                  <template #default="{ row }">{{ fmtQty(row.qualifiedQty) }} / {{ fmtQty(row.unqualifiedQty) }}</template>
                </el-table-column>
                <el-table-column prop="result" label="结果" width="100" />
                <el-table-column prop="inspectorName" label="检验员" width="100" />
                <el-table-column label="时间" width="165">
                  <template #default="{ row }">{{ fmtTime(row.inspectedAt) }}</template>
                </el-table-column>
                <el-table-column prop="remark" label="备注" min-width="120" />
              </el-table>
            </el-tab-pane>
            <el-tab-pane label="入库记录">
              <el-table :data="detail.inboundRecords" row-key="id" class="w-full">
                <el-table-column label="数量" width="100">
                  <template #default="{ row }">{{ fmtQty(row.qty) }}</template>
                </el-table-column>
                <el-table-column prop="whCode" label="仓库" width="100" />
                <el-table-column prop="u8VoucherNo" label="U8入库单号" width="160" />
                <el-table-column prop="status" label="状态" width="110" />
              </el-table>
            </el-tab-pane>
            <el-tab-pane label="操作追溯">
              <el-table :data="detail.traces" row-key="id" class="w-full">
                <el-table-column prop="action" label="动作" width="130" />
                <el-table-column prop="detail" label="详情" min-width="220" />
                <el-table-column prop="operatorName" label="操作人" width="100" />
                <el-table-column label="时间" width="165">
                  <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
                </el-table-column>
              </el-table>
            </el-tab-pane>
          </el-tabs>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="actionVisible" :title="actionTitle" width="440px" append-to-body>
      <el-form label-width="110px">
        <el-form-item v-if="actionProcess" label="工序">{{ actionProcess.processName }}</el-form-item>
        <template v-if="actionKind !== 'inbound'">
          <el-form-item label="合格数量">
            <el-input-number v-model="actionForm.qualifiedQty" :min="0" :precision="3" class="w-full" />
          </el-form-item>
          <el-form-item label="不合格数量">
            <el-input-number v-model="actionForm.unqualifiedQty" :min="0" :precision="3" class="w-full" />
          </el-form-item>
          <el-form-item v-if="actionKind === 'report'" label="剩余可报">
            {{ fmtQty(remainPlan) }}（累计不能超过计划量，服务端校验）
          </el-form-item>
        </template>
        <template v-else>
          <el-form-item label="入库数量">
            <el-input-number v-model="actionForm.qty" :min="0" :precision="3" class="w-full" />
          </el-form-item>
          <el-form-item label="合格未入">{{ fmtQty(remainInbound) }}</el-form-item>
          <el-form-item label="入库仓库">
            <el-select v-model="actionForm.whCode" placeholder="选择仓库" class="w-full">
              <el-option v-for="w in warehouses" :key="w.whCode" :label="`${w.name}（${w.whCode}）`" :value="w.whCode" />
            </el-select>
          </el-form-item>
        </template>
        <el-form-item label="备注"><el-input v-model="actionForm.remark" placeholder="可选" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="actionVisible = false">取消</el-button>
        <el-button type="primary" :loading="actionSaving" @click="submitAction">提交</el-button>
      </template>
    </el-dialog>

    <PrintPreview ref="printRef" />
  </div>
</template>
