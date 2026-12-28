<template>
  <view>
    <view class="page-head">
      <text class="page-title">仓库</text>
      <text class="page-sub">{{ supplier ? '本企业送货与到货情况' : '在途、收货队列、回写与台账' }}</text>
    </view>
    <view class="tabs">
      <view v-for="t in visibleTabs" :key="t.value" class="tab" :class="{ active: tab === t.value }" @click="switchTab(t.value)">
        <text>{{ t.label }}</text>
      </view>
    </view>
    <view v-if="loading" class="loading-box"><view class="spinner"></view><text class="muted">加载中…</text></view>
    <view v-else-if="!rows.length" class="empty-state"><text class="empty-title">暂无数据</text></view>

    <!-- 在途物料 -->
    <template v-if="tab === 'transit'">
      <view v-for="(r, i) in rows" :key="i" class="card row-card" @click="openReceive(r)">
        <view class="row-between"><text class="doc-no">{{ r.deliveryNo }}</text>
          <text class="status-tag" :class="tagClass(r.status)">{{ DELIVERY_STATUS[r.status] || r.status }}</text></view>
        <text class="doc-name">{{ r.invName }}<text v-if="r.spec" class="muted">（{{ r.spec }}）</text></text>
        <text class="muted">{{ r.vendorName || r.vendorCode }} · 计划到货 {{ r.planDate || '—' }} · U8订单 {{ r.u8OrderNo || '—' }}</text>
        <text class="muted">送货 {{ fmtQty(r.deliveryQty) }} · 已收 {{ fmtQty(r.receivedQty) }} · 在途余量 {{ fmtQty(r.remainQty) }} {{ r.unit || '' }}</text>
      </view>
    </template>

    <!-- 收货队列（收货单） -->
    <template v-else-if="tab === 'receipts'">
      <view v-for="r in rows" :key="r.id" class="card row-card" @click="openReceipt(r)">
        <view class="row-between"><text class="doc-no">{{ r.receiptNo }}</text>
          <text class="status-tag" :class="tagClass(r.status)">{{ RECEIPT_STATUS[r.status] || r.status }}</text></view>
        <text class="muted">送货单 {{ r.deliveryNo }} · 供应商 {{ r.vendorCode }}</text>
        <text class="muted">收货 {{ r.receivedAt || '' }} · {{ r.operatorName || '' }}</text>
      </view>
    </template>

    <!-- U8 回写队列 -->
    <template v-else-if="tab === 'queue'">
      <view v-for="q in rows" :key="q.id" class="card row-card">
        <view class="row-between"><text class="doc-no">{{ q.bizNo }}</text>
          <text class="status-tag" :class="tagClass(q.status)">{{ QUEUE_STATUS[q.status] || q.status }}</text></view>
        <text class="muted">{{ QUEUE_BIZ[q.bizType] || q.bizType }} · 重试 {{ q.retryCount }} 次</text>
        <text v-if="q.u8VoucherNo" class="muted">U8单号 {{ q.u8VoucherNo }}</text>
        <text v-if="q.errorMsg" class="error-text">{{ q.errorMsg }}</text>
        <button v-if="q.status === 'FAILED' && canQueueWrite" class="plain-btn retry-btn" @click="retry(q)">重试回写</button>
      </view>
    </template>

    <!-- 到货台账 -->
    <template v-else-if="tab === 'ledger'">
      <view v-for="(r, i) in rows" :key="i" class="card row-card">
        <view class="row-between"><text class="doc-no">{{ r.receiptNo }}</text>
          <text class="status-tag" :class="tagClass(r.status)">{{ RECEIPT_STATUS[r.status] || r.status }}</text></view>
        <text class="muted">送货单 {{ r.deliveryNo }} · 存货 {{ r.invCode }} · {{ r.receivedAt || '' }}</text>
        <text class="muted">实收 {{ fmtQty(r.receivedQty) }} · 合格 {{ fmtQty(r.qualifiedQty) }} · 不合格 {{ fmtQty(r.unqualifiedQty) }} · 已入库 {{ fmtQty(r.inboundQty) }}</text>
      </view>
    </template>
  </view>
</template>

<script setup>
import { ref, computed } from 'vue'
import { onShow, onPullDownRefresh } from '@dcloudio/uni-app'
import { api, hasPerm, isSupplier, fmtQty } from '../../utils/api.js'
import { DELIVERY_STATUS, RECEIPT_STATUS, QUEUE_STATUS, QUEUE_BIZ, tagClass } from '../../utils/labels.js'

const supplier = isSupplier()
const canQueueWrite = hasPerm('mes:queue:write')
const allTabs = [
  { label: '在途物料', value: 'transit', perm: 'mes:delivery:read' },
  { label: '收货队列', value: 'receipts', perm: 'mes:receipt:read' },
  { label: '回写队列', value: 'queue', perm: 'mes:queue:read' },
  { label: '到货台账', value: 'ledger', perm: 'mes:ledger:read' },
]
const visibleTabs = computed(() => allTabs.filter((t) => hasPerm(t.perm)))
const tab = ref('transit')
const rows = ref([])
const loading = ref(false)

const ENDPOINTS = {
  transit: '/mes/in-transit',
  receipts: '/mes/receipts',
  queue: '/mes/writeback-queue',
  ledger: '/mes/ledger',
}

async function load() {
  if (!visibleTabs.value.length) { rows.value = []; return }
  if (!visibleTabs.value.some((t) => t.value === tab.value)) tab.value = visibleTabs.value[0].value
  loading.value = true
  try {
    rows.value = (await api(ENDPOINTS[tab.value])) || []
  } catch (e) {
    uni.showToast({ title: e.message, icon: 'none' })
    rows.value = []
  } finally {
    loading.value = false
  }
}
onShow(() => {
  const wanted = uni.getStorageSync('mes_warehouse_tab')
  if (wanted) { tab.value = wanted; uni.removeStorageSync('mes_warehouse_tab') }
  load()
})
onPullDownRefresh(async () => { await load(); uni.stopPullDownRefresh() })

function switchTab(v) { tab.value = v; load() }
function openReceive(r) {
  if (!hasPerm('mes:receipt:write')) return
  uni.navigateTo({ url: '/pages/receive/index?no=' + encodeURIComponent(r.deliveryNo) })
}
function openReceipt(r) { uni.navigateTo({ url: '/pages/receipt/index?id=' + r.id }) }
async function retry(q) {
  try {
    await api('/mes/writeback-queue/' + q.id + '/retry', { method: 'POST' })
    uni.showToast({ title: '已重新入队', icon: 'success' })
    load()
  } catch (e) {
    uni.showToast({ title: e.message, icon: 'none' })
  }
}
</script>

<style scoped>
.tabs { display: flex; padding: 24rpx 24rpx 0; gap: 12rpx; }
.tab { flex: 1; text-align: center; padding: 18rpx 0; background: #ffffff; border-radius: 999rpx; font-size: 27rpx; color: #475569; }
.tab.active { background: #1d4ed8; color: #ffffff; }
.row-card { margin-top: 20rpx; }
.doc-no { font-size: 31rpx; font-weight: bold; color: #1e3a8a; }
.doc-name { display: block; font-size: 31rpx; margin: 12rpx 0 6rpx; }
.error-text { display: block; color: #dc2626; font-size: 26rpx; margin-top: 8rpx; }
.retry-btn { margin-top: 20rpx; height: 80rpx; line-height: 80rpx; }
</style>
