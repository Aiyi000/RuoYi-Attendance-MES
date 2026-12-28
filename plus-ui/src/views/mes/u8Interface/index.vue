<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { RefreshCw } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { U8CallLog, U8InterfaceConfig } from '@/api/mes/types';
import { fmtTime, interfaceCategoryLabel, usePager } from '../shared/labels';

defineOptions({ name: 'MesU8Interface' });

const tab = ref<'config' | 'logs'>('config');
const loading = ref(false);
const rows = ref<U8InterfaceConfig[]>([]);
const categoryFilter = ref('');
const filtered = computed(() =>
  categoryFilter.value ? rows.value.filter((r) => r.category === categoryFilter.value) : rows.value,
);
const pager = usePager(filtered);
const togglingId = ref<string | null>(null);
const testingId = ref<string | null>(null);

const editVisible = ref(false);
const editSaving = ref(false);
const editForm = reactive({ id: '', interfaceName: '', enabled: true, accountSet: '', u8Account: '' });

const logs = ref<U8CallLog[]>([]);
const logsLoading = ref(false);
const logPager = usePager(logs);

async function load(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await mesApi.listInterfaceConfigs();
    pager.resetPage();
  } finally {
    loading.value = false;
  }
}

async function loadLogs(): Promise<void> {
  logsLoading.value = true;
  try {
    logs.value = await mesApi.listCallLogs();
    logPager.resetPage();
  } finally {
    logsLoading.value = false;
  }
}

async function toggleEnabled(row: U8InterfaceConfig, enabled: boolean): Promise<void> {
  togglingId.value = row.id;
  try {
    await mesApi.saveInterfaceConfig({ id: row.id, enabled });
    row.enabled = enabled;
    ElMessage.success(enabled ? '接口已启用' : '接口已停用');
  } finally {
    togglingId.value = null;
  }
}

function openEdit(row: U8InterfaceConfig): void {
  Object.assign(editForm, {
    id: row.id,
    interfaceName: row.interfaceName,
    enabled: row.enabled !== false,
    accountSet: row.accountSet || '',
    u8Account: row.u8Account || '',
  });
  editVisible.value = true;
}

async function saveEdit(): Promise<void> {
  editSaving.value = true;
  try {
    await mesApi.saveInterfaceConfig({
      id: editForm.id,
      enabled: editForm.enabled,
      accountSet: editForm.accountSet || undefined,
      u8Account: editForm.u8Account || undefined,
    });
    ElMessage.success('接口配置已保存');
    editVisible.value = false;
    await load();
  } finally {
    editSaving.value = false;
  }
}

async function test(row: U8InterfaceConfig): Promise<void> {
  testingId.value = row.id;
  try {
    const r = await mesApi.testInterface(row.id as any);
    if (r.success) ElMessage.success(`测试成功${r.voucherNo ? `：${r.voucherNo}` : ''}`);
    else ElMessage.warning(`测试失败：${r.message}`);
    await load();
  } finally {
    testingId.value = null;
  }
}

onMounted(() => void load());
</script>

<template>
  <div class="space-y-5">
    <section class="bf-page-header">
      <div>
        <h1 class="text-xl font-bold tracking-tight">U8 接口配置</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          源单 / 主数据 / 回写三类接口的账套、U8 账号与启停；密钥只走环境变量，不在此维护
        </p>
      </div>
      <el-button :loading="loading || logsLoading" @click="tab === 'config' ? load() : loadLogs()">
        <RefreshCw class="w-4 h-4 mr-1.5" />刷新
      </el-button>
    </section>

    <section class="bf-card p-5">
      <el-tabs v-model="tab" @tab-change="(t: string) => t === 'logs' && loadLogs()">
        <el-tab-pane label="接口配置" name="config">
          <div class="space-y-4">
            <div class="flex items-center gap-3">
              <el-select v-model="categoryFilter" placeholder="全部分类" clearable style="width: 150px" @change="pager.resetPage">
                <el-option label="源单" value="SOURCE" />
                <el-option label="主数据" value="MASTER" />
                <el-option label="回写" value="WRITEBACK" />
              </el-select>
            </div>
            <el-table v-loading="loading" :data="pager.paged.value" row-key="id" class="w-full">
              <el-table-column label="分类" width="90">
                <template #default="{ row }">
                  <el-tag effect="light">{{ interfaceCategoryLabel(row.category) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="interfaceName" label="接口名称" min-width="170" />
              <el-table-column label="方法 / 路径" min-width="280">
                <template #default="{ row }">
                  <span class="font-mono text-xs">{{ row.method }} {{ row.path }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="accountSet" label="账套" width="110" />
              <el-table-column prop="u8Account" label="U8账号" width="110" />
              <el-table-column label="启用" width="90">
                <template #default="{ row }">
                  <el-switch
                    :model-value="row.enabled !== false"
                    :loading="togglingId === row.id"
                    v-has-permi="['mes:u8-config:write']"
                    @change="(v: boolean) => toggleEnabled(row as any, v)"
                  />
                </template>
              </el-table-column>
              <el-table-column label="最近测试" min-width="200">
                <template #default="{ row }">
                  <span v-if="row.lastTestAt">{{ fmtTime(row.lastTestAt) }} · {{ row.lastTestResult || '' }}</span>
                  <span v-else style="color: var(--bf-text-secondary)">未测试</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="170" fixed="right">
                <template #default="{ row }">
                  <el-button v-has-permi="['mes:u8-config:write']" link type="primary" size="small" @click="openEdit(row as any)">
                    编辑
                  </el-button>
                  <el-button
                    v-has-permi="['mes:u8-config:write']"
                    link
                    type="primary"
                    size="small"
                    :loading="testingId === row.id"
                    @click="test(row as any)"
                  >
                    一键测试
                  </el-button>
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

        <el-tab-pane label="调用日志" name="logs">
          <div class="space-y-4">
            <el-table v-loading="logsLoading" :data="logPager.paged.value" row-key="id" class="w-full">
              <el-table-column prop="interfaceCode" label="接口编码" width="210" />
              <el-table-column prop="direction" label="方向" width="90" />
              <el-table-column label="结果" width="90">
                <template #default="{ row }">
                  <el-tag :type="row.success ? 'success' : 'danger'" effect="light">
                    {{ row.success ? '成功' : '失败' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="requestSummary" label="请求摘要" min-width="220" show-overflow-tooltip />
              <el-table-column prop="responseSummary" label="响应摘要" min-width="220" show-overflow-tooltip />
              <el-table-column label="耗时" width="90">
                <template #default="{ row }">{{ row.costMs ?? '-' }} ms</template>
              </el-table-column>
              <el-table-column label="时间" width="175">
                <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
              </el-table-column>
            </el-table>
            <el-pagination
              v-model:current-page="logPager.page.value"
              v-model:page-size="logPager.size.value"
              :total="logPager.total.value"
              layout="total, sizes, prev, pager, next"
              background
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </section>

    <el-dialog v-model="editVisible" title="编辑接口配置" width="460px" append-to-body>
      <el-form label-width="90px">
        <el-form-item label="接口">{{ editForm.interfaceName }}</el-form-item>
        <el-form-item label="账套"><el-input v-model="editForm.accountSet" placeholder="U8 账套名" /></el-form-item>
        <el-form-item label="U8账号"><el-input v-model="editForm.u8Account" placeholder="接口操作员账号" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="editForm.enabled" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" @click="saveEdit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
