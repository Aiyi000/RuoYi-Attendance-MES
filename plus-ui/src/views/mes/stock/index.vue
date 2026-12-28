<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { Download, RefreshCw } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { Material, StockSnapshot, Warehouse } from '@/api/mes/types';
import { fmtQty, fmtTime, num, usePager } from '../shared/labels';

defineOptions({ name: 'MesStock' });

const loading = ref(false);
const syncing = ref(false);
const keyword = ref('');
const whFilter = ref('');
const rows = ref<StockSnapshot[]>([]);
const materials = ref<Material[]>([]);
const warehouses = ref<Warehouse[]>([]);

const materialName = computed(() => new Map(materials.value.map((m) => [m.invCode, m])));
const warehouseName = computed(() => new Map(warehouses.value.map((w) => [w.whCode, w.name])));
const filtered = computed(() => (whFilter.value ? rows.value.filter((r) => r.whCode === whFilter.value) : rows.value));
const { page, size, total, paged, resetPage } = usePager(filtered);
const totalQty = computed(() => filtered.value.reduce((s, r) => s + num(r.qty), 0));

async function load(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await mesApi.listStock(keyword.value || undefined);
    resetPage();
    if (!materials.value.length) materials.value = await mesApi.listMaterials().catch(() => []);
    if (!warehouses.value.length) warehouses.value = await mesApi.listWarehouses().catch(() => []);
  } finally {
    loading.value = false;
  }
}

async function syncMaster(): Promise<void> {
  syncing.value = true;
  try {
    const r = await mesApi.syncMaster();
    ElMessage.success(`现存量已刷新（${r.stocks ?? 0} 行）`);
    await load();
  } finally {
    syncing.value = false;
  }
}

onMounted(() => void load());
</script>

<template>
  <div class="space-y-5">
    <section class="bf-page-header">
      <div>
        <h1 class="text-xl font-bold tracking-tight">U8 现存量查询</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          现存量快照来自 U8 同步，以 U8 账面为准；当前筛选合计 {{ fmtQty(totalQty) }}
        </p>
      </div>
      <div class="flex items-center gap-2">
        <el-button :loading="loading" @click="load"><RefreshCw class="w-4 h-4 mr-1.5" />刷新</el-button>
        <el-button v-has-permi="['mes:master:sync']" type="primary" :loading="syncing" @click="syncMaster">
          <Download class="w-4 h-4 mr-1.5" />同步现存量
        </el-button>
      </div>
    </section>

    <section class="bf-card p-5 space-y-4">
      <div class="flex flex-wrap items-center gap-3">
        <el-input
          v-model="keyword"
          placeholder="存货编码"
          clearable
          style="width: 220px"
          @keyup.enter="load"
          @clear="load"
        />
        <el-select v-model="whFilter" placeholder="全部仓库" clearable style="width: 200px" @change="resetPage">
          <el-option v-for="w in warehouses" :key="w.whCode" :label="`${w.name}（${w.whCode}）`" :value="w.whCode" />
        </el-select>
        <el-button type="primary" @click="load">查询</el-button>
      </div>
      <el-table v-loading="loading" :data="paged" row-key="id" class="w-full">
        <el-table-column prop="invCode" label="存货编码" width="160" />
        <el-table-column label="存货名称" min-width="200">
          <template #default="{ row }">{{ materialName.get(row.invCode)?.name || '-' }}</template>
        </el-table-column>
        <el-table-column label="规格型号" min-width="140">
          <template #default="{ row }">{{ materialName.get(row.invCode)?.spec || '-' }}</template>
        </el-table-column>
        <el-table-column label="仓库" width="180">
          <template #default="{ row }">{{ warehouseName.get(row.whCode) || row.whCode }}（{{ row.whCode }}）</template>
        </el-table-column>
        <el-table-column label="现存量" width="140" align="right">
          <template #default="{ row }">
            {{ fmtQty(row.qty) }} {{ materialName.get(row.invCode)?.unit || '' }}
          </template>
        </el-table-column>
        <el-table-column label="快照时间" width="175">
          <template #default="{ row }">{{ fmtTime(row.snapshotAt) }}</template>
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
