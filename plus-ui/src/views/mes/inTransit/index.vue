<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { RefreshCw } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { InTransitRow } from '@/api/mes/types';
import { deliveryStatus, fmtQty, usePager } from '../shared/labels';

defineOptions({ name: 'MesInTransit' });

const loading = ref(false);
const keyword = ref('');
const rows = ref<InTransitRow[]>([]);
const filtered = computed(() => {
  const k = keyword.value.trim().toLowerCase();
  if (!k) return rows.value;
  return rows.value.filter((r) =>
    [r.deliveryNo, r.vendorName, r.invCode, r.invName, r.u8OrderNo].some((v) => v?.toLowerCase().includes(k)),
  );
});
const { page, size, total, paged, resetPage } = usePager(filtered);

async function load(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await mesApi.inTransit();
    resetPage();
  } finally {
    loading.value = false;
  }
}

onMounted(() => void load());
</script>

<template>
  <div class="space-y-5">
    <section class="bf-page-header">
      <div>
        <h1 class="text-xl font-bold tracking-tight">在途物料</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          已发货未收完的送货行，预计在途余量 = 送货 − 实收
        </p>
      </div>
      <el-button :loading="loading" @click="load"><RefreshCw class="w-4 h-4 mr-1.5" />刷新</el-button>
    </section>

    <section class="bf-card p-5 space-y-4">
      <div class="flex items-center gap-3">
        <el-input v-model="keyword" placeholder="送货单 / 供应商 / 存货 / U8订单" clearable style="width: 300px" @input="resetPage" />
      </div>
      <el-table v-loading="loading" :data="paged" class="w-full">
        <el-table-column prop="deliveryNo" label="送货单号" width="170" />
        <el-table-column label="供应商" min-width="180">
          <template #default="{ row }">{{ row.vendorName }}（{{ row.vendorCode }}）</template>
        </el-table-column>
        <el-table-column prop="u8OrderNo" label="U8订单号" width="140" />
        <el-table-column label="存货" min-width="190">
          <template #default="{ row }">
            {{ row.invName }}<span style="color: var(--bf-text-secondary)">（{{ row.invCode }} {{ row.spec || '' }}）</span>
          </template>
        </el-table-column>
        <el-table-column label="送货/实收/在途余量" width="200">
          <template #default="{ row }">
            {{ fmtQty(row.deliveryQty) }} / {{ fmtQty(row.receivedQty) }} /
            <b>{{ fmtQty(row.remainQty) }}</b> {{ row.unit || '' }}
          </template>
        </el-table-column>
        <el-table-column prop="planDate" label="计划到货" width="115" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="deliveryStatus(row.status).type" effect="light">{{ deliveryStatus(row.status).label }}</el-tag>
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
  </div>
</template>
