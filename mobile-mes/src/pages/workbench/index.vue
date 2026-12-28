<template>
  <view>
    <view class="page-head">
      <text class="page-title">工作台</text>
      <text class="page-sub">{{ userLine }}</text>
    </view>

    <view v-if="loading" class="loading-box"><view class="spinner"></view><text class="muted">加载中…</text></view>
    <template v-else>
      <view class="count-grid">
        <view v-if="canDelivery" class="count-card" @click="goWarehouse('transit')">
          <text class="count-num">{{ counts.toReceive }}</text><text class="count-label">待收货（在途）</text>
        </view>
        <view v-if="canReceipt" class="count-card" @click="goWarehouse('receipts')">
          <text class="count-num">{{ counts.toInspect }}</text><text class="count-label">待质检</text>
        </view>
        <view v-if="canReceipt" class="count-card" @click="goWarehouse('receipts')">
          <text class="count-num">{{ counts.toInbound }}</text><text class="count-label">待入库</text>
        </view>
        <view v-if="canQueue" class="count-card" @click="goWarehouse('queue')">
          <text class="count-num danger">{{ counts.queueFailed }}</text><text class="count-label">回写失败待核对</text>
        </view>
        <view v-if="canWorkOrder" class="count-card" @click="goTab('/pages/workorders/index')">
          <text class="count-num">{{ counts.workPending }}</text><text class="count-label">待执行工单</text>
        </view>
        <view v-if="canWorkOrder" class="count-card" @click="goTab('/pages/workorders/index')">
          <text class="count-num">{{ counts.workRunning }}</text><text class="count-label">执行中工单</text>
        </view>
      </view>

      <view class="card">
        <text class="section-title">快捷入口</text>
        <view class="entry-grid">
          <view v-if="canReceive" class="entry" @click="go('/pages/receive/index')"><text>扫码收货</text></view>
          <view v-if="canReport" class="entry" @click="goTab('/pages/scan/index')"><text>扫码报工</text></view>
          <view v-if="canWorkOrder" class="entry" @click="goTab('/pages/workorders/index')"><text>生产工单</text></view>
          <view v-if="canDelivery" class="entry" @click="goWarehouse('transit')"><text>在途物料</text></view>
          <view v-if="canReceipt" class="entry" @click="goWarehouse('receipts')"><text>收货队列</text></view>
          <view v-if="canLedger" class="entry" @click="goWarehouse('ledger')"><text>到货台账</text></view>
        </view>
        <text v-if="supplier" class="muted">供应商账号只显示本企业送货单与在途物料（后端按绑定供应商隔离）。</text>
      </view>
    </template>
  </view>
</template>

<script setup>
import { ref, computed } from 'vue'
import { onShow, onPullDownRefresh } from '@dcloudio/uni-app'
import { api, hasPerm, isSupplier, getUser, getRoles } from '../../utils/api.js'
import { ROLE_NAME } from '../../utils/labels.js'

const loading = ref(true)
const counts = ref({ toReceive: 0, toInspect: 0, toInbound: 0, queueFailed: 0, workPending: 0, workRunning: 0 })
const supplier = isSupplier()
const canDelivery = hasPerm('mes:delivery:read')
const canReceipt = hasPerm('mes:receipt:read')
const canReceive = hasPerm('mes:receipt:write')
const canQueue = hasPerm('mes:queue:read')
const canWorkOrder = hasPerm('mes:work-order:read')
const canReport = hasPerm('mes:report:write')
const canLedger = hasPerm('mes:ledger:read')

const userLine = computed(() => {
  const u = getUser() || {}
  const roles = getRoles().map((r) => ROLE_NAME[r] || r).join('、')
  return `${u.nickName || u.userName || ''}${roles ? ' · ' + roles : ''}`
})

async function load() {
  loading.value = true
  const jobs = []
  const c = { toReceive: 0, toInspect: 0, toInbound: 0, queueFailed: 0, workPending: 0, workRunning: 0 }
  if (canDelivery) jobs.push(api('/mes/in-transit').then((rows) => { c.toReceive = new Set((rows || []).map((r) => r.deliveryNo)).size }).catch(() => {}))
  if (canReceipt) {
    jobs.push(api('/mes/receipts?status=RECEIVED').then((rows) => { c.toInspect = (rows || []).length }).catch(() => {}))
    jobs.push(api('/mes/receipts?status=INSPECTED').then((rows) => { c.toInbound = (rows || []).length }).catch(() => {}))
  }
  if (canQueue) jobs.push(api('/mes/writeback-queue?status=FAILED').then((rows) => { c.queueFailed = (rows || []).length }).catch(() => {}))
  if (canWorkOrder) {
    jobs.push(api('/mes/work-orders?status=PENDING').then((rows) => { c.workPending = (rows || []).length }).catch(() => {}))
    jobs.push(api('/mes/work-orders?status=RUNNING').then((rows) => { c.workRunning = (rows || []).length }).catch(() => {}))
  }
  await Promise.all(jobs)
  counts.value = c
  loading.value = false
}
onShow(load)
onPullDownRefresh(async () => { await load(); uni.stopPullDownRefresh() })

function go(url) { uni.navigateTo({ url }) }
function goTab(url) { uni.switchTab({ url }) }
function goWarehouse(tab) {
  uni.setStorageSync('mes_warehouse_tab', tab)
  uni.switchTab({ url: '/pages/warehouse/index' })
}
</script>

<style scoped>
.count-grid { display: flex; flex-wrap: wrap; padding: 12rpx 12rpx 0; }
.count-card {
  width: calc(50% - 24rpx); margin: 12rpx; background: #ffffff; border-radius: 24rpx;
  padding: 32rpx 24rpx; box-sizing: border-box; box-shadow: 0 4rpx 24rpx rgba(15, 23, 42, 0.06);
}
.count-num { display: block; font-size: 56rpx; font-weight: bold; color: #1d4ed8; }
.count-num.danger { color: #dc2626; }
.count-label { display: block; font-size: 26rpx; color: #64748b; margin-top: 8rpx; }
.entry-grid { display: flex; flex-wrap: wrap; }
.entry {
  width: calc(33.33% - 16rpx); margin: 8rpx; padding: 36rpx 0; text-align: center;
  background: #eff6ff; color: #1d4ed8; border-radius: 20rpx; font-size: 30rpx; box-sizing: border-box;
}
</style>
