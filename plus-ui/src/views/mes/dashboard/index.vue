<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { RefreshCw } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { Dashboard } from '@/api/mes/types';
import { fmtQty, workOrderStatus } from '../shared/labels';

defineOptions({ name: 'MesDashboard' });

const loading = ref(false);
const data = ref<Dashboard | null>(null);

const cards = computed(() => {
  const d = data.value;
  return [
    { label: '工单总数', value: d?.workOrderTotal ?? 0 },
    { label: '待执行', value: d?.pending ?? 0 },
    { label: '执行中', value: d?.running ?? 0 },
    { label: '已完成', value: d?.done ?? 0 },
    { label: '异常工单', value: d?.abnormal ?? 0 },
    { label: '在途物料行', value: d?.inTransitCount ?? 0 },
    { label: '回写失败待核对', value: d?.queueFailed ?? 0 },
  ];
});

const trendMax = computed(() => Math.max(1, ...(data.value?.trend7d.map((t) => t.created) ?? [1])));

async function load(): Promise<void> {
  loading.value = true;
  try {
    data.value = await mesApi.dashboard();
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
        <h1 class="text-xl font-bold tracking-tight">生产看板</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          工单进度、工序任务与在途/回写概况（U8 模式：{{ data?.u8Mode === 'http' ? '接口服务' : '模拟' }}）
        </p>
      </div>
      <el-button :loading="loading" @click="load">
        <RefreshCw class="w-4 h-4 mr-1.5" />刷新
      </el-button>
    </section>

    <section class="grid grid-cols-2 md:grid-cols-4 xl:grid-cols-7 gap-4">
      <div v-for="c in cards" :key="c.label" class="bf-card p-4">
        <div class="text-sm" style="color: var(--bf-text-secondary)">{{ c.label }}</div>
        <div class="text-2xl font-bold mt-1">{{ c.value }}</div>
      </div>
    </section>

    <section class="grid grid-cols-1 xl:grid-cols-2 gap-4">
      <div class="bf-card p-5 space-y-3">
        <h2 class="font-bold">工序任务</h2>
        <el-table v-loading="loading" :data="data?.processTasks ?? []" class="w-full">
          <el-table-column prop="processName" label="工序" min-width="120" />
          <el-table-column label="任务数" width="80">
            <template #default="{ row }">{{ row.taskCount }}</template>
          </el-table-column>
          <el-table-column label="投入" width="100">
            <template #default="{ row }">{{ fmtQty(row.planQty) }}</template>
          </el-table-column>
          <el-table-column label="合格" width="100">
            <template #default="{ row }">{{ fmtQty(row.qualifiedQty) }}</template>
          </el-table-column>
          <el-table-column label="不合格" width="100">
            <template #default="{ row }">{{ fmtQty(row.unqualifiedQty) }}</template>
          </el-table-column>
        </el-table>
      </div>

      <div class="bf-card p-5 space-y-3">
        <h2 class="font-bold">近 7 日工单下发</h2>
        <div class="flex items-end gap-3" style="height: 160px">
          <div v-for="t in data?.trend7d ?? []" :key="t.date" class="flex-1 text-center">
            <div class="text-sm font-bold">{{ t.created }}</div>
            <div
              class="mx-auto mt-1 rounded-t"
              style="width: 60%; background: var(--bf-accent)"
              :style="{ height: `${Math.max(4, (t.created / trendMax) * 110)}px` }"
            />
            <div class="text-xs mt-1" style="color: var(--bf-text-secondary)">{{ t.date.slice(5) }}</div>
          </div>
        </div>
      </div>
    </section>

    <section class="bf-card p-5 space-y-3">
      <h2 class="font-bold">待办工单</h2>
      <el-table v-loading="loading" :data="data?.todoWorkOrders ?? []" row-key="id" class="w-full">
        <el-table-column prop="workOrderNo" label="工单号" width="180" />
        <el-table-column prop="u8OrderNo" label="U8生产订单" width="150" />
        <el-table-column label="产品" min-width="180">
          <template #default="{ row }">{{ row.invName }}（{{ row.invCode }}）</template>
        </el-table-column>
        <el-table-column label="计划/合格" width="130">
          <template #default="{ row }">{{ fmtQty(row.planQty) }} / {{ fmtQty(row.qualifiedQty) }}</template>
        </el-table-column>
        <el-table-column prop="currentProcess" label="当前工序" width="120" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="workOrderStatus(row.status).type" effect="light">
              {{ workOrderStatus(row.status).label }}
            </el-tag>
            <el-tag v-if="row.urgent" type="danger" effect="light" class="ml-1">加急</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </section>
  </div>
</template>
