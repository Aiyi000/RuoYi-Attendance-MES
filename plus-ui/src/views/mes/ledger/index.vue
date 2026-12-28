<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { RefreshCw } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { LedgerRow } from '@/api/mes/types';
import { fmtQty, fmtTime, receiptStatus, usePager } from '../shared/labels';

defineOptions({ name: 'MesLedger' });

const loading = ref(false);
const keyword = ref('');
const rows = ref<LedgerRow[]>([]);
const filtered = computed(() => {
  const k = keyword.value.trim().toLowerCase();
  if (!k) return rows.value;
  return rows.value.filter((r) =>
    [r.receiptNo, r.deliveryNo, r.vendorCode, r.invCode].some((v) => v?.toLowerCase().includes(k)),
  );
});
const { page, size, total, paged, resetPage } = usePager(filtered);

async function load(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await mesApi.ledger();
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
        <h1 class="text-xl font-bold tracking-tight">到货台账</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          每批到货的实收、质检与入库进度（供应商账号只看自己的）
        </p>
      </div>
      <el-button :loading="loading" @click="load"><RefreshCw class="w-4 h-4 mr-1.5" />刷新</el-button>
    </section>

    <section class="bf-card p-5 space-y-4">
      <div class="flex items-center gap-3">
        <el-input v-model="keyword" placeholder="收货单 / 送货单 / 供应商 / 存货" clearable style="width: 300px" @input="resetPage" />
      </div>
      <el-table v-loading="loading" :data="paged" class="w-full">
        <el-table-column prop="receiptNo" label="收货单号" width="175" />
        <el-table-column prop="deliveryNo" label="送货单号" width="170" />
        <el-table-column prop="vendorCode" label="供应商编码" width="130" />
        <el-table-column prop="invCode" label="存货编码" width="150" />
        <el-table-column label="实收/合格/不合格/入库" width="220">
          <template #default="{ row }">
            {{ fmtQty(row.receivedQty) }} / {{ fmtQty(row.qualifiedQty) }} / {{ fmtQty(row.unqualifiedQty) }} /
            {{ fmtQty(row.inboundQty) }}
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="receiptStatus(row.status).type" effect="light">{{ receiptStatus(row.status).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="收货时间" width="175">
          <template #default="{ row }">{{ fmtTime(row.receivedAt) }}</template>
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
