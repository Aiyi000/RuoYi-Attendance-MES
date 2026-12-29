<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { Download, Link2, RefreshCw } from '@lucide/vue';
import { mesApi } from '@/api/mes';
import type { Supplier } from '@/api/mes/types';
import { listUser } from '@/api/system/user';
import { fmtTime, usePager } from '../shared/labels';

defineOptions({ name: 'MesSupplier' });

const loading = ref(false);
const syncing = ref(false);
const keyword = ref('');
const rows = ref<Supplier[]>([]);
const filtered = computed(() => {
  const k = keyword.value.trim().toLowerCase();
  if (!k) return rows.value;
  return rows.value.filter((s) => [s.vendorCode, s.name, s.contact].some((v) => v?.toLowerCase().includes(k)));
});
const { page, size, total, paged, resetPage } = usePager(filtered);

const bindVisible = ref(false);
const bindSaving = ref(false);
const bindForm = reactive<{ vendorCode: string; vendorName: string; userId: string | null }>({
  vendorCode: '',
  vendorName: '',
  userId: null,
});
const userOptions = ref<{ userId: string; userName: string; nickName: string }[]>([]);
const userLoading = ref(false);

async function load(): Promise<void> {
  loading.value = true;
  try {
    rows.value = await mesApi.listSuppliers();
    resetPage();
  } finally {
    loading.value = false;
  }
}

async function syncMaster(): Promise<void> {
  syncing.value = true;
  try {
    const r = await mesApi.syncMaster();
    ElMessage.success(`供应商已同步（${r.vendors ?? 0} 家）`);
    await load();
  } finally {
    syncing.value = false;
  }
}

async function searchUsers(q: string): Promise<void> {
  userLoading.value = true;
  try {
    const res: any = await listUser({ pageNum: 1, pageSize: 20, userName: q || undefined } as any);
    userOptions.value = (res.rows ?? res.data?.rows ?? []).map((u: any) => ({
      // 雪花 userId 超 JS 安全整数，后端输出 string，必须原样保留，Number() 会截断绑错账号
      userId: String(u.userId),
      userName: u.userName,
      nickName: u.nickName,
    }));
  } catch {
    userOptions.value = [];
  } finally {
    userLoading.value = false;
  }
}

function openBind(row: Supplier): void {
  Object.assign(bindForm, { vendorCode: row.vendorCode, vendorName: row.name, userId: null });
  bindVisible.value = true;
  void searchUsers('');
}

async function submitBind(): Promise<void> {
  if (!bindForm.userId) { ElMessage.warning('请选择要绑定的系统账号'); return; }
  bindSaving.value = true;
  try {
    await mesApi.bindSupplierUser({ userId: bindForm.userId, vendorCode: bindForm.vendorCode });
    ElMessage.success('绑定成功，该账号登录后只能看到本供应商数据');
    bindVisible.value = false;
  } finally {
    bindSaving.value = false;
  }
}

onMounted(() => void load());
</script>

<template>
  <div class="space-y-5">
    <section class="bf-page-header">
      <div>
        <h1 class="text-xl font-bold tracking-tight">供应商管理</h1>
        <p class="text-sm mt-1" style="color: var(--bf-text-secondary)">
          供应商档案由 U8 同步；给供应商开通账号后在此绑定，隔离在服务端强制
        </p>
      </div>
      <div class="flex items-center gap-2">
        <el-button :loading="loading" @click="load"><RefreshCw class="w-4 h-4 mr-1.5" />刷新</el-button>
        <el-button v-has-permi="['mes:master:sync']" type="primary" :loading="syncing" @click="syncMaster">
          <Download class="w-4 h-4 mr-1.5" />同步供应商
        </el-button>
      </div>
    </section>

    <section class="bf-card p-5 space-y-4">
      <div class="flex items-center gap-3">
        <el-input v-model="keyword" placeholder="编码 / 名称 / 联系人" clearable style="width: 260px" @input="resetPage" />
      </div>
      <el-table v-loading="loading" :data="paged" row-key="id" class="w-full">
        <el-table-column prop="vendorCode" label="供应商编码" width="150" />
        <el-table-column prop="name" label="供应商名称" min-width="220" />
        <el-table-column prop="contact" label="联系人" width="120" />
        <el-table-column prop="phone" label="电话" width="150" />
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
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button v-has-permi="['mes:supplier:write']" link type="primary" size="small" @click="openBind(row as any)">
              <Link2 class="w-3.5 h-3.5 mr-1" />绑定账号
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

    <el-dialog v-model="bindVisible" title="绑定供应商账号" width="460px" append-to-body>
      <el-form label-width="90px">
        <el-form-item label="供应商">{{ bindForm.vendorName }}（{{ bindForm.vendorCode }}）</el-form-item>
        <el-form-item label="系统账号">
          <el-select
            v-model="bindForm.userId"
            filterable
            remote
            clearable
            :remote-method="searchUsers"
            :loading="userLoading"
            placeholder="搜索用户名选择（需已赋 mes_supplier 角色）"
            class="w-full"
          >
            <el-option
              v-for="u in userOptions"
              :key="u.userId"
              :label="`${u.nickName}（${u.userName}）`"
              :value="u.userId"
            />
          </el-select>
        </el-form-item>
        <p class="text-xs" style="color: var(--bf-text-secondary)">
          一人一供应商。绑定后该账号只能看到本供应商的采购订单、送货单、在途与台账（服务端强制过滤）。
        </p>
      </el-form>
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :loading="bindSaving" @click="submitBind">绑定</el-button>
      </template>
    </el-dialog>
  </div>
</template>
