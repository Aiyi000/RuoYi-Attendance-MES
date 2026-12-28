<template>
  <view>
    <view v-if="loading" class="loading-box"><view class="spinner"></view><text class="muted">加载中…</text></view>
    <template v-else-if="order">
      <view class="card">
        <view class="row-between">
          <text class="doc-no">{{ order.workOrderNo }}</text>
          <text class="status-tag" :class="tagClass(order.status)">{{ WORK_ORDER_STATUS[order.status] || order.status }}</text>
        </view>
        <text class="line-name">{{ order.invName }}<text v-if="order.spec" class="muted">（{{ order.spec }}）</text></text>
        <text class="muted">U8订单 {{ order.u8OrderNo }} · 存货 {{ order.invCode }} · 当前工序 {{ order.currentProcess || '—' }}<text v-if="order.urgent" class="urgent"> · 加急</text></text>
        <text class="muted">计划 {{ fmtQty(order.planQty) }} {{ order.unit || '' }} · 合格 {{ fmtQty(order.qualifiedQty) }} · 不合格 {{ fmtQty(order.unqualifiedQty) }} · 已入库 {{ fmtQty(order.inboundQty) }}</text>
      </view>

      <view class="card">
        <text class="section-title">工序进度</text>
        <view v-for="(p, i) in processes" :key="p.id" class="process">
          <view class="row-between">
            <text class="process-name">{{ p.seq }}. {{ p.processName }}<text v-if="p.needInspection" class="type-chip">需质检</text></text>
            <text class="status-tag" :class="tagClass(p.status)">{{ PROCESS_STATUS[p.status] || p.status }}</text>
          </view>
          <text class="muted">投入 {{ fmtQty(p.inputQty) }} · 合格 {{ fmtQty(p.qualifiedQty) }} · 不合格 {{ fmtQty(p.unqualifiedQty) }}<text v-if="p.lastOperator"> · {{ p.lastOperator }}</text></text>
          <template v-if="canReport || canQuality">
            <view class="qty-row">
              <text class="qty-label">合格</text>
              <input class="qty-input qty-field" type="digit" v-model="reportInputs[i].qualified" placeholder="0" />
              <text class="qty-label">不合格</text>
              <input class="qty-input qty-field" type="digit" v-model="reportInputs[i].unqualified" placeholder="0" />
            </view>
            <text v-if="reportWarn(p, i)" class="warn">{{ reportWarn(p, i) }}</text>
            <view class="btn-row">
              <button v-if="canReport" class="primary-btn half-btn" @click="submitReport(p, i)">报工</button>
              <button v-if="canQuality" class="plain-btn half-btn" @click="submitQuality(p, i)">过程质检</button>
            </view>
          </template>
        </view>
        <text v-if="canReport" class="muted tip">报工累计（合格+不合格）不能超过计划量；非并行工序须前序先报工。</text>
      </view>

      <view v-if="canInbound" class="card">
        <text class="section-title">产成品分批入库</text>
        <text class="muted">可入（合格未入）{{ fmtQty(productRemain) }} {{ order.unit || '' }}</text>
        <view class="qty-row">
          <text class="qty-label">本次入库</text>
          <input class="qty-input qty-field" type="digit" v-model="inboundQty" placeholder="0" />
        </view>
        <text v-if="num(inboundQty) > productRemain" class="warn">入库不能大于合格未入量 {{ fmtQty(productRemain) }}</text>
        <picker :range="warehouses" range-key="label" :value="whIndex" @change="whIndex = $event.detail.value">
          <view class="picker-box">{{ warehouses.length ? warehouses[whIndex].label : '暂无仓库（先在 PC 端同步主数据）' }}</view>
        </picker>
        <button class="primary-btn inbound-btn" @click="submitInbound">确认入库</button>
      </view>

      <view v-if="inspections.length" class="card">
        <text class="section-title">质检记录</text>
        <view v-for="q in inspections" :key="q.id" class="record">
          <text class="muted">{{ q.inspectedAt || '' }} · {{ q.inspectorName || '' }} · 合格 {{ fmtQty(q.qualifiedQty) }} / 不合格 {{ fmtQty(q.unqualifiedQty) }}<text v-if="q.remark"> · {{ q.remark }}</text></text>
        </view>
      </view>

      <view v-if="traces.length" class="card">
        <text class="section-title">操作追溯</text>
        <view v-for="t in traces" :key="t.id" class="record">
          <text class="muted">{{ t.createTime || '' }} · {{ t.operatorName || '' }} · {{ t.action }}<text v-if="t.detail">：{{ t.detail }}</text></text>
        </view>
      </view>
    </template>
  </view>
</template>

<script setup>
import { ref, computed } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { api, hasPerm, num, fmtQty } from '../../utils/api.js'
import { WORK_ORDER_STATUS, PROCESS_STATUS, tagClass } from '../../utils/labels.js'

const orderId = ref('')
const order = ref(null)
const processes = ref([])
const inspections = ref([])
const traces = ref([])
const reportInputs = ref([])
const inboundQty = ref('')
const warehouses = ref([])
const whIndex = ref(0)
const loading = ref(true)

const canReport = hasPerm('mes:report:write')
const canQuality = hasPerm('mes:quality:write')
const canInbound = hasPerm('mes:inbound:write')
const productRemain = computed(() => (order.value ? num(order.value.qualifiedQty) - num(order.value.inboundQty) : 0))

onLoad(async (options) => {
  if (options.id) {
    orderId.value = options.id
    load()
  } else if (options.no) {
    // 扫工单标签进来：按工单号查 id
    loading.value = true
    try {
      const no = decodeURIComponent(options.no)
      const list = (await api('/mes/work-orders?keyword=' + encodeURIComponent(no))) || []
      const found = list.find((o) => o.workOrderNo === no) || list[0]
      if (!found) throw new Error('工单不存在：' + no)
      orderId.value = found.id
      load()
    } catch (e) {
      loading.value = false
      uni.showToast({ title: e.message, icon: 'none' })
    }
  }
})

async function load() {
  loading.value = true
  try {
    const detail = await api('/mes/work-orders/' + orderId.value)
    order.value = detail.workOrder
    processes.value = detail.processes || []
    inspections.value = detail.inspections || []
    traces.value = detail.traces || []
    reportInputs.value = processes.value.map(() => ({ qualified: '', unqualified: '' }))
    inboundQty.value = String(Math.max(0, productRemain.value))
    if (hasPerm('mes:material:read')) {
      const whs = (await api('/mes/warehouses')) || []
      warehouses.value = whs.filter((w) => w.enabled !== false).map((w) => ({ whCode: w.whCode, label: `${w.name}（${w.whCode}）` }))
      const def = warehouses.value.findIndex((w) => w.whCode === order.value.whCode)
      if (def >= 0) whIndex.value = def
    }
  } catch (e) {
    uni.showToast({ title: e.message, icon: 'none' })
  } finally {
    loading.value = false
  }
}

function reportWarn(p, i) {
  const q = num(reportInputs.value[i].qualified)
  const u = num(reportInputs.value[i].unqualified)
  if (q < 0 || u < 0) return '数量不能为负'
  const total = num(p.qualifiedQty) + num(p.unqualifiedQty) + q + u
  if (total > num(order.value.planQty)) return `累计将超计划量 ${fmtQty(order.value.planQty)}`
  return ''
}

function readQty(i) {
  const q = num(reportInputs.value[i].qualified)
  const u = num(reportInputs.value[i].unqualified)
  if (q === 0 && u === 0) {
    uni.showToast({ title: '请录入合格/不合格数量', icon: 'none' })
    return null
  }
  return { qualifiedQty: q, unqualifiedQty: u }
}

async function submitReport(p, i) {
  const qty = readQty(i)
  if (!qty) return
  if (reportWarn(p, i)) { uni.showToast({ title: reportWarn(p, i), icon: 'none' }); return }
  try {
    await api('/mes/work-reports', { method: 'POST', body: { processId: p.id, ...qty } })
    uni.showToast({ title: '报工成功', icon: 'success' })
    load()
  } catch (e) {
    uni.showToast({ title: e.message, icon: 'none' })
  }
}

async function submitQuality(p, i) {
  const qty = readQty(i)
  if (!qty) return
  try {
    await api('/mes/quality/process', { method: 'POST', body: { processId: p.id, ...qty } })
    uni.showToast({ title: '质检已记录', icon: 'success' })
    load()
  } catch (e) {
    uni.showToast({ title: e.message, icon: 'none' })
  }
}

async function submitInbound() {
  const qty = num(inboundQty.value)
  if (qty <= 0) { uni.showToast({ title: '请输入入库数量', icon: 'none' }); return }
  if (qty > productRemain.value) { uni.showToast({ title: '入库大于合格未入量', icon: 'none' }); return }
  if (!warehouses.value.length) { uni.showToast({ title: '暂无可选仓库', icon: 'none' }); return }
  try {
    await api('/mes/inbound/product', {
      method: 'POST',
      body: { workOrderId: order.value.id, qty, whCode: warehouses.value[whIndex.value].whCode },
    })
    uni.showToast({ title: '入库成功，已入回写队列', icon: 'success' })
    load()
  } catch (e) {
    uni.showToast({ title: e.message, icon: 'none' })
  }
}
</script>

<style scoped>
.doc-no { font-size: 33rpx; font-weight: bold; color: #1e3a8a; }
.line-name { display: block; font-size: 32rpx; font-weight: bold; margin: 12rpx 0 6rpx; }
.urgent { color: #dc2626; }
.process { padding: 24rpx 0; border-bottom: 2rpx solid #f1f5f9; }
.process-name { font-size: 31rpx; font-weight: bold; }
.qty-row { display: flex; align-items: center; gap: 16rpx; margin-top: 18rpx; }
.qty-label { font-size: 29rpx; color: #475569; white-space: nowrap; }
.qty-field { flex: 1; }
.warn { display: block; color: #dc2626; font-size: 26rpx; margin-top: 12rpx; }
.btn-row { display: flex; gap: 18rpx; margin-top: 18rpx; }
.half-btn { flex: 1; height: 84rpx; line-height: 84rpx; font-size: 30rpx; }
.tip { display: block; margin-top: 18rpx; }
.picker-box {
  border: 2rpx solid #cbd5e1; border-radius: 16rpx; height: 84rpx; line-height: 84rpx;
  padding: 0 20rpx; font-size: 31rpx; background: #ffffff; margin-top: 18rpx;
}
.inbound-btn { margin-top: 22rpx; }
.record { padding: 10rpx 0; border-bottom: 2rpx solid #f1f5f9; }
</style>
