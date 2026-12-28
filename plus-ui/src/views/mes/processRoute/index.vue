<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { Plus, RefreshCw, Trash2 } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { ProcessRoute, ProcessRouteStep } from '@/api/mes/types';
import { usePager } from '../shared/labels';

defineOptions({ name: 'MesProcessRoute' });

const loading = ref(false);
const rows = ref<ProcessRoute[]>([]);
const { page, size, total, paged } = usePager(rows);

const detailVisible = ref(false);
const detailRoute = ref<ProcessRoute | null>(null);
const detailSteps = ref<ProcessRouteStep[]>([]);

const dialogVisible = ref(false);
const saving = ref(false);
const form = reactive({
  invCode: '',
  invName: '',
  name: '',
  steps: [{ processName: '', needInspection: false, allowParallel: false }],
});

async function load(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await mesApi.listRoutes();
  } finally {
    loading.value = false;
  }
}

async function openDetail(row: ProcessRoute): Promise<void> {
  const detail = await mesApi.getRoute(row.id as any);
  detailRoute.value = detail.route;
  detailSteps.value = detail.steps;
  detailVisible.value = true;
}

function openCreate(from?: ProcessRoute): void {
  Object.assign(form, {
    invCode: from?.invCode || '',
    invName: from?.invName || '',
    name: from?.name || '',
    steps: [{ processName: '', needInspection: false, allowParallel: false }],
  });
  dialogVisible.value = true;
}

async function openEdit(row: ProcessRoute): Promise<void> {
  const detail = await mesApi.getRoute(row.id as any);
  Object.assign(form, {
    invCode: detail.route.invCode || '',
    invName: detail.route.invName || '',
    name: detail.route.name || '',
    steps: detail.steps.map((s) => ({
      processName: s.processName,
      needInspection: !!s.needInspection,
      allowParallel: !!s.allowParallel,
    })),
  });
  if (!form.steps.length) form.steps = [{ processName: '', needInspection: false, allowParallel: false }];
  dialogVisible.value = true;
}

async function save(): Promise<void> {
  const steps = form.steps.filter((s) => s.processName.trim());
  if (!steps.length) { ElMessage.warning('至少填写一道工序'); return; }
  saving.value = true;
  try {
    await mesApi.saveRoute({
      invCode: form.invCode || undefined,
      invName: form.invName || undefined,
      name: form.name || undefined,
      steps,
    });
    ElMessage.success('工艺路线已保存（新版本）');
    dialogVisible.value = false;
    await load();
  } finally {
    saving.value = false;
  }
}

onMounted(() => void load());
</script>

<template>
  <div class="space-y-5">
    <section class="bf-page-header">
      <div>
        <h1 class="text-xl font-bold tracking-tight">产品工艺路线</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          工单下发时按产品匹配路线生成工序任务；保存即生成新版本，不影响已下发工单
        </p>
      </div>
      <div class="flex items-center gap-2">
        <el-button :loading="loading" @click="load"><RefreshCw class="w-4 h-4 mr-1.5" />刷新</el-button>
        <el-button v-has-permi="['mes:route:write']" type="primary" @click="openCreate()">
          <Plus class="w-4 h-4 mr-1.5" />新建路线
        </el-button>
      </div>
    </section>

    <section class="bf-card p-5 space-y-4">
      <el-table v-loading="loading" :data="paged" row-key="id" class="w-full">
        <el-table-column prop="invCode" label="产品编码" width="150" />
        <el-table-column prop="invName" label="产品名称" min-width="180" />
        <el-table-column prop="name" label="路线名称" min-width="180" />
        <el-table-column prop="versionNo" label="版本" width="80" />
        <el-table-column label="启用" width="90">
          <template #default="{ row }">
            <el-tag :type="row.enabled === false ? 'info' : 'success'" effect="light">
              {{ row.enabled === false ? '停用' : '启用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row as any)">工序明细</el-button>
            <el-button v-has-permi="['mes:route:write']" link type="primary" size="small" @click="openEdit(row as any)">
              编辑（新版本）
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

    <el-drawer v-model="detailVisible" title="工艺路线工序" size="560px" append-to-body>
      <div v-if="detailRoute" class="space-y-4">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="产品">{{ detailRoute.invName }}（{{ detailRoute.invCode }}）</el-descriptions-item>
          <el-descriptions-item label="路线">{{ detailRoute.name }} v{{ detailRoute.versionNo }}</el-descriptions-item>
        </el-descriptions>
        <el-table :data="detailSteps" row-key="id" class="w-full">
          <el-table-column prop="seq" label="#" width="45" />
          <el-table-column prop="processName" label="工序" min-width="140" />
          <el-table-column label="需质检" width="90">
            <template #default="{ row }">{{ row.needInspection ? '是' : '否' }}</template>
          </el-table-column>
          <el-table-column label="可并行" width="90">
            <template #default="{ row }">{{ row.allowParallel ? '是' : '否' }}</template>
          </el-table-column>
        </el-table>
      </div>
    </el-drawer>

    <el-dialog v-model="dialogVisible" title="维护工艺路线" width="640px" append-to-body>
      <el-form label-width="90px">
        <el-form-item label="产品编码"><el-input v-model="form.invCode" placeholder="存货编码，如 10101001" /></el-form-item>
        <el-form-item label="产品名称"><el-input v-model="form.invName" placeholder="如 定子总成" /></el-form-item>
        <el-form-item label="路线名称"><el-input v-model="form.name" placeholder="如 定子标准路线" /></el-form-item>
        <el-form-item label="工序顺序">
          <div class="w-full space-y-2">
            <div v-for="(s, i) in form.steps" :key="i" class="flex items-center gap-2">
              <span class="w-6 text-center">{{ i + 1 }}</span>
              <el-input v-model="s.processName" placeholder="工序名称" class="flex-1" />
              <el-checkbox v-model="s.needInspection">需质检</el-checkbox>
              <el-checkbox v-model="s.allowParallel">可并行</el-checkbox>
              <el-button link type="danger" :disabled="form.steps.length <= 1" @click="form.steps.splice(i, 1)">
                <Trash2 class="w-4 h-4" />
              </el-button>
            </div>
            <el-button
              size="small"
              @click="form.steps.push({ processName: '', needInspection: false, allowParallel: false })"
            >
              <Plus class="w-3.5 h-3.5 mr-1" />加一道工序
            </el-button>
            <p class="text-xs" style="color: var(--bf-text-secondary)">
              非并行工序须前序已开始报工，防止跳序乱账（服务端校验）。
            </p>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
