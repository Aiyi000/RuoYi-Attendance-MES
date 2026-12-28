<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { RefreshCw } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { Reconciliation } from '@/api/mes/types';
import { fmtQty, fmtTime, queueBizLabel, queueStatus, usePager } from '../shared/labels';

defineOptions({ name: 'MesReconciliation' });

const loading = ref(false);
const data = ref<Reconciliation | null>(null);
const inboundRows = computed(() => data.value?.inboundRecords ?? []);
const { page, size, total, paged } = usePager(inboundRows);

const cards = computed(() => [
  { label: '回写总数', value: data.value?.queueTotal ?? 0 },
  { label: '已完成', value: data.value?.queueDone ?? 0 },
  { label: '待处理', value: data.value?.queuePending ?? 0 },
  { label: '失败待核对', value: data.value?.queueFailed ?? 0 },
]);

async function load(): Promise<void> {
  loading.value = true;
  try {
    data.value = await mesApi.reconciliation();
  } finally {
    loading.value = false;
  }
}

async function retry(id: string): Promise<void> {
  await mesApi.retryQueue(id);
  ElMessage.success('已重新入队，等待处理');
  await load();
}

onMounted(() => void load());
</script>

<template>
  <div class="space-y-5">
    <section class="bf-page-header">
      <div>
        <h1 class="text-xl font-bold tracking-tight">对账查询</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          本系统台账与 U8 回写结果核对：入库记录的 U8 单号、失败待核对清单
        </p>
      </div>
      <el-button :loading="loading" @click="load"><RefreshCw class="w-4 h-4 mr-1.5" />刷新</el-button>
    </section>

    <section class="grid grid-cols-2 md:grid-cols-4 gap-4">
      <div v-for="c in cards" :key="c.label" class="bf-card p-4">
        <div class="text-sm" style="color: var(--bf-text-secondary)">{{ c.label }}</div>
        <div class="text-2xl font-bold mt-1">{{ c.value }}</div>
      </div>
    </section>

    <section v-if="data?.failedQueue.length" class="bf-card p-5 space-y-3">
      <h2 class="font-bold">失败待核对（{{ data.failedQueue.length }}）</h2>
      <el-table :data="data.failedQueue" row-key="id" class="w-full">
        <el-table-column label="回写单据" width="130">
          <template #default="{ row }">{{ queueBizLabel(row.bizType) }}</template>
        </el-table-column>
        <el-table-column prop="bizNo" label="业务单号" width="175" />
        <el-table-column prop="errorMsg" label="失败原因" min-width="240" show-overflow-tooltip />
        <el-table-column prop="retryCount" label="重试次数" width="100" />
        <el-table-column label="创建时间" width="175">
          <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button v-has-permi="['mes:queue:write']" link type="primary" size="small" @click="retry(row.id as any)">
              重试
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <section class="bf-card p-5 space-y-4">
      <h2 class="font-bold">入库记录与 U8 单号</h2>
      <el-table v-loading="loading" :data="paged" row-key="id" class="w-full">
        <el-table-column label="类型" width="120">
          <template #default="{ row }">{{ row.bizType === 'PRODUCT' ? '产成品入库' : '采购入库' }}</template>
        </el-table-column>
        <el-table-column prop="bizNo" label="业务单号" width="175" />
        <el-table-column prop="invCode" label="存货编码" width="150" />
        <el-table-column label="数量" width="110">
          <template #default="{ row }">{{ fmtQty(row.qty) }}</template>
        </el-table-column>
        <el-table-column prop="whCode" label="仓库" width="110" />
        <el-table-column prop="u8VoucherNo" label="U8入库单号" width="170">
          <template #default="{ row }">
            <span v-if="row.u8VoucherNo">{{ row.u8VoucherNo }}</span>
            <el-tag v-else type="warning" effect="light">待回写</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="queueStatus(row.status).type" effect="light">{{ queueStatus(row.status).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="175">
          <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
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
