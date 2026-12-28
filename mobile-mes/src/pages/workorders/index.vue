<template>
  <view>
    <view class="page-head">
      <text class="page-title">生产工单</text>
      <text class="page-sub">点工单看工序进度、报工、质检与入库</text>
    </view>
    <view v-if="!canRead" class="empty-state">
      <text class="empty-title">当前账号没有工单查看权限</text>
      <text class="empty-sub">供应商账号请在「仓库」页看送货与在途</text>
    </view>
    <template v-else>
      <view class="tabs">
        <view v-for="t in tabs" :key="t.value" class="tab" :class="{ active: status === t.value }" @click="switchTab(t.value)">
          <text>{{ t.label }}</text>
        </view>
      </view>
      <view class="search-row">
        <input class="qty-input search-input" v-model="keyword" placeholder="搜工单号 / 产品 / U8订单号" confirm-type="search" @confirm="load" />
        <button class="plain-btn search-btn" @click="load">搜索</button>
      </view>
      <view v-if="loading" class="loading-box"><view class="spinner"></view><text class="muted">加载中…</text></view>
      <view v-else-if="!orders.length" class="empty-state">
        <text class="empty-title">暂无工单</text><text class="empty-sub">U8 生产订单下发后会出现在这里</text>
      </view>
      <view v-for="o in orders" :key="o.id" class="card wo-card" @click="openDetail(o)">
        <view class="row-between">
          <text class="wo-no">{{ o.workOrderNo }}</text>
          <text class="status-tag" :class="tagClass(o.status)">{{ WORK_ORDER_STATUS[o.status] || o.status }}</text>
        </view>
        <text class="wo-name">{{ o.invName }}<text v-if="o.spec" class="muted">（{{ o.spec }}）</text></text>
        <text class="muted">U8订单 {{ o.u8OrderNo }} · 当前工序 {{ o.currentProcess || '—' }}<text v-if="o.urgent" class="urgent"> · 加急</text></text>
        <view class="progress"><view class="progress-bar" :style="{ width: progress(o) + '%' }"></view></view>
        <text class="muted">计划 {{ fmtQty(o.planQty) }} {{ o.unit || '' }} · 合格 {{ fmtQty(o.qualifiedQty) }} · 不合格 {{ fmtQty(o.unqualifiedQty) }} · 已入库 {{ fmtQty(o.inboundQty) }}</text>
      </view>
    </template>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow, onPullDownRefresh } from '@dcloudio/uni-app'
import { api, hasPerm, num, fmtQty } from '../../utils/api.js'
import { WORK_ORDER_STATUS, tagClass } from '../../utils/labels.js'

const canRead = hasPerm('mes:work-order:read')
const tabs = [
  { label: '全部', value: '' }, { label: '待执行', value: 'PENDING' },
  { label: '执行中', value: 'RUNNING' }, { label: '已完成', value: 'DONE' }, { label: '异常', value: 'ABNORMAL' },
]
const status = ref('')
const keyword = ref('')
const orders = ref([])
const loading = ref(false)

function progress(o) {
  const plan = num(o.planQty)
  if (!plan) return 0
  return Math.min(100, Math.round((num(o.qualifiedQty) / plan) * 100))
}

async function load() {
  if (!canRead) return
  loading.value = true
  try {
    const params = []
    if (status.value) params.push('status=' + status.value)
    if (keyword.value.trim()) params.push('keyword=' + encodeURIComponent(keyword.value.trim()))
    orders.value = (await api('/mes/work-orders' + (params.length ? '?' + params.join('&') : ''))) || []
  } catch (e) {
    uni.showToast({ title: e.message, icon: 'none' })
  } finally {
    loading.value = false
  }
}
onShow(load)
onPullDownRefresh(async () => { await load(); uni.stopPullDownRefresh() })

function switchTab(v) { status.value = v; load() }
function openDetail(o) { uni.navigateTo({ url: '/pages/workorder/index?id=' + o.id }) }
</script>

<style scoped>
.tabs { display: flex; padding: 24rpx 24rpx 0; gap: 12rpx; }
.tab { flex: 1; text-align: center; padding: 18rpx 0; background: #ffffff; border-radius: 999rpx; font-size: 28rpx; color: #475569; }
.tab.active { background: #1d4ed8; color: #ffffff; }
.search-row { display: flex; gap: 16rpx; padding: 24rpx 24rpx 0; }
.search-input { flex: 1; }
.search-btn { width: 160rpx; height: 84rpx; line-height: 84rpx; }
.wo-card { margin-top: 20rpx; }
.wo-no { font-size: 32rpx; font-weight: bold; color: #1e3a8a; }
.wo-name { display: block; font-size: 32rpx; margin: 14rpx 0 6rpx; }
.urgent { color: #dc2626; }
.progress { height: 16rpx; background: #e2e8f0; border-radius: 999rpx; margin: 18rpx 0 12rpx; overflow: hidden; }
.progress-bar { height: 100%; background: #1d4ed8; border-radius: 999rpx; }
</style>
