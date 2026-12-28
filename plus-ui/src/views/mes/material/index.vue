<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { Download, RefreshCw } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { Material, Warehouse } from '@/api/mes/types';
import { fmtTime, usePager } from '../shared/labels';

defineOptions({ name: 'MesMaterial' });

const loading = ref(false);
const syncing = ref(false);
const keyword = ref('');
const rows = ref<Material[]>([]);
const warehouses = ref<Warehouse[]>([]);
const { page, size, total, paged, resetPage } = usePager(rows);

async function load(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await mesApi.listMaterials(keyword.value || undefined);
    resetPage();
    warehouses.value = await mesApi.listWarehouses().catch(() => warehouses.value);
  } finally {
    loading.value = false;
  }
}

async function syncMaster(): Promise<void> {
  syncing.value = true;
  try {
    const r = await mesApi.syncMaster();
    ElMessage.success(`主数据同步完成：供应商 ${r.vendors ?? 0}、存货 ${r.materials ?? 0}、仓库 ${r.warehouses ?? 0}、现存量 ${r.stocks ?? 0}`);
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
        <h1 class="text-xl font-bold tracking-tight">物料查询</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">存货档案由 U8 同步，本系统只读</p>
      </div>
      <div class="flex items-center gap-2">
        <el-button :loading="loading" @click="load"><RefreshCw class="w-4 h-4 mr-1.5" />刷新</el-button>
        <el-button v-has-permi="['mes:master:sync']" type="primary" :loading="syncing" @click="syncMaster">
          <Download class="w-4 h-4 mr-1.5" />同步主数据
        </el-button>
      </div>
    </section>

    <section class="bf-card p-5 space-y-4">
      <div class="flex items-center gap-3">
        <el-input
          v-model="keyword"
          placeholder="编码 / 名称 / 规格"
          clearable
          style="width: 260px"
          @keyup.enter="load"
          @clear="load"
        />
        <el-button type="primary" @click="load">查询</el-button>
      </div>
      <el-table v-loading="loading" :data="paged" row-key="id" class="w-full">
        <el-table-column prop="invCode" label="存货编码" width="160" />
        <el-table-column prop="name" label="存货名称" min-width="200" />
        <el-table-column prop="spec" label="规格型号" min-width="160" />
        <el-table-column prop="unit" label="单位" width="80" />
        <el-table-column label="启用" width="90">
          <template #default="{ row }">
            <el-tag :type="row.enabled === false ? 'info' : 'success'" effect="light">
              {{ row.enabled === false ? '停用' : '启用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="U8同步时间" width="175">
          <template #default="{ row }">{{ fmtTime(row.u8SyncedAt) }}</template>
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

    <section class="bf-card p-5 space-y-3">
      <h2 class="font-bold">仓库</h2>
      <el-table :data="warehouses" row-key="id" class="w-full">
        <el-table-column prop="whCode" label="仓库编码" width="160" />
        <el-table-column prop="name" label="仓库名称" min-width="200" />
        <el-table-column label="启用" width="90">
          <template #default="{ row }">
            <el-tag :type="row.enabled === false ? 'info' : 'success'" effect="light">
              {{ row.enabled === false ? '停用' : '启用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="U8同步时间" width="175">
          <template #default="{ row }">{{ fmtTime(row.u8SyncedAt) }}</template>
        </el-table-column>
      </el-table>
    </section>
  </div>
</template>
