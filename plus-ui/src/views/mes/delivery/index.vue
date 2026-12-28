<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { Printer, RefreshCw, Tag } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { Delivery, DeliveryDetail } from '@/api/mes/types';
import { deliveryStatus, fmtQty, fmtTime, usePager } from '../shared/labels';
import PrintPreview from '../components/PrintPreview.vue';

defineOptions({ name: 'MesDelivery' });

const loading = ref(false);
const rows = ref<Delivery[]>([]);
const query = reactive({ status: '', keyword: '' });
const { page, size, total, paged, resetPage } = usePager(rows);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<DeliveryDetail | null>(null);
const printRef = ref<InstanceType<typeof PrintPreview> | null>(null);

async function load(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await mesApi.listDeliveries(query.status || undefined, query.keyword || undefined);
    resetPage();
  } finally {
    loading.value = false;
  }
}

async function openDetail(row: Delivery): Promise<void> {
  detailVisible.value = true;
  detailLoading.value = true;
  try {
    detail.value = await mesApi.getDelivery(row.id as any);
  } finally {
    detailLoading.value = false;
  }
}

async function printNote(row: Delivery): Promise<void> {
  const data = await mesApi.printDelivery(row.id as any);
  await printRef.value?.openDelivery(data);
}

async function printLabels(row: Delivery): Promise<void> {
  const data = await mesApi.printDelivery(row.id as any);
  await printRef.value?.openLabels(data.labels);
}

onMounted(() => void load());
</script>

<template>
  <div class="space-y-5">
    <section class="bf-page-header">
      <div>
        <h1 class="text-xl font-bold tracking-tight">送货单</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          供应商分批送货单据，打印送货单与物料标签随货发出，仓库扫码收货
        </p>
      </div>
      <el-button :loading="loading" @click="load"><RefreshCw class="w-4 h-4 mr-1.5" />刷新</el-button>
    </section>

    <section class="bf-card p-5 space-y-4">
      <div class="flex flex-wrap items-center gap-3">
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 150px" @change="load">
          <el-option label="在途" value="IN_TRANSIT" />
          <el-option label="部分收货" value="PART_RECEIVED" />
          <el-option label="已收货" value="RECEIVED" />
          <el-option label="已入库" value="INBOUNDED" />
          <el-option label="已拒收" value="REJECTED" />
        </el-select>
        <el-input
          v-model="query.keyword"
          placeholder="送货单号 / 供应商"
          clearable
          style="width: 240px"
          @keyup.enter="load"
          @clear="load"
        />
        <el-button type="primary" @click="load">查询</el-button>
      </div>

      <el-table v-loading="loading" :data="paged" row-key="id" class="w-full">
        <el-table-column prop="deliveryNo" label="送货单号" width="170" />
        <el-table-column label="供应商" min-width="200">
          <template #default="{ row }">{{ row.vendorName }}（{{ row.vendorCode }}）</template>
        </el-table-column>
        <el-table-column prop="planDate" label="计划到货" width="115" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="deliveryStatus(row.status).type" effect="light">{{ deliveryStatus(row.status).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="打印时间" width="175">
          <template #default="{ row }">{{ fmtTime(row.printedAt) }}</template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="120" />
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row as any)">详情</el-button>
            <el-button v-has-permi="['mes:delivery:print']" link type="primary" size="small" @click="printNote(row as any)">
              <Printer class="w-3.5 h-3.5 mr-1" />送货单
            </el-button>
            <el-button v-has-permi="['mes:delivery:print']" link type="primary" size="small" @click="printLabels(row as any)">
              <Tag class="w-3.5 h-3.5 mr-1" />物料标签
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

    <el-drawer v-model="detailVisible" title="送货单详情" size="820px" append-to-body>
      <div v-loading="detailLoading" class="space-y-5">
        <template v-if="detail">
          <el-descriptions :column="3" border>
            <el-descriptions-item label="送货单号">{{ detail.delivery.deliveryNo }}</el-descriptions-item>
            <el-descriptions-item label="供应商">
              {{ detail.delivery.vendorName }}（{{ detail.delivery.vendorCode }}）
            </el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="deliveryStatus(detail.delivery.status).type" effect="light">
                {{ deliveryStatus(detail.delivery.status).label }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="计划到货">{{ detail.delivery.planDate || '-' }}</el-descriptions-item>
            <el-descriptions-item label="打印时间">{{ fmtTime(detail.delivery.printedAt) }}</el-descriptions-item>
            <el-descriptions-item label="备注">{{ detail.delivery.remark || '-' }}</el-descriptions-item>
          </el-descriptions>
          <el-table :data="detail.items" row-key="id" class="w-full">
            <el-table-column prop="u8OrderNo" label="U8订单号" width="140" />
            <el-table-column label="存货" min-width="190">
              <template #default="{ row }">
                {{ row.invName }}<span style="color: var(--bf-text-secondary)">（{{ row.invCode }} {{ row.spec || '' }}）</span>
              </template>
            </el-table-column>
            <el-table-column label="送货/实收/合格/不合格/入库" width="230">
              <template #default="{ row }">
                {{ fmtQty(row.deliveryQty) }} / {{ fmtQty(row.receivedQty) }} / {{ fmtQty(row.qualifiedQty) }} /
                {{ fmtQty(row.unqualifiedQty) }} / {{ fmtQty(row.inboundQty) }} {{ row.unit || '' }}
              </template>
            </el-table-column>
          </el-table>
          <div class="flex gap-2">
            <el-button v-has-permi="['mes:delivery:print']" type="primary" @click="printNote(detail.delivery)">
              <Printer class="w-4 h-4 mr-1.5" />打印送货单
            </el-button>
            <el-button v-has-permi="['mes:delivery:print']" @click="printLabels(detail.delivery)">
              <Tag class="w-4 h-4 mr-1.5" />打印物料标签
            </el-button>
          </div>
        </template>
      </div>
    </el-drawer>

    <PrintPreview ref="printRef" />
  </div>
</template>
