<template>
  <view>
    <view v-if="loading" class="loading-box"><view class="spinner"></view><text class="muted">加载中…</text></view>
    <template v-else-if="receipt">
      <view class="card">
        <view class="row-between">
          <text class="doc-no">{{ receipt.receiptNo }}</text>
          <text class="status-tag" :class="tagClass(receipt.status)">{{ RECEIPT_STATUS[receipt.status] || receipt.status }}</text>
        </view>
        <text class="muted">送货单 {{ receipt.deliveryNo }} · 供应商 {{ receipt.vendorCode }}</text>
        <text class="muted">收货 {{ receipt.receivedAt || '' }} · {{ receipt.operatorName || '' }}</text>
      </view>

      <view v-for="(item, i) in items" :key="item.id" class="card">
        <text class="line-name">存货 {{ item.invCode }}</text>
        <text class="muted">实收 {{ fmtQty(item.receivedQty) }} · 合格 {{ fmtQty(item.qualifiedQty) }} · 不合格 {{ fmtQty(item.unqualifiedQty) }} · 已入库 {{ fmtQty(item.inboundQty) }}</text>

        <!-- 来料质检：合格+不合格=实收，改一自动凑另一 -->
        <template v-if="canInspect">
          <view class="qty-row">
            <text class="qty-label">合格</text>
            <input class="qty-input qty-field" type="digit" v-model="inspectInputs[i].qualified" @input="onQualified(i)" />
            <text class="qty-label">不合格</text>
            <input class="qty-input qty-field" type="digit" v-model="inspectInputs[i].unqualified" @input="onUnqualified(i)" />
          </view>
          <text v-if="num(inspectInputs[i].qualified) + num(inspectInputs[i].unqualified) !== num(item.receivedQty)" class="warn">
            合格 + 不合格必须等于实收 {{ fmtQty(item.receivedQty) }}
          </text>
        </template>

        <!-- 分批入库：入库 ≤ 合格未入 -->
        <template v-if="canInbound && inboundRemain(item) > 0">
          <view class="qty-row">
            <text class="qty-label">本次入库</text>
            <input class="qty-input qty-field" type="digit" v-model="inboundInputs[i]" placeholder="0" />
            <text class="muted">可入 {{ fmtQty(inboundRemain(item)) }}</text>
          </view>
          <text v-if="num(inboundInputs[i]) > inboundRemain(item)" class="warn">入库不能大于合格未入量 {{ fmtQty(inboundRemain(item)) }}</text>
          <button class="plain-btn inbound-btn" @click="submitInbound(item, i)">入库到所选仓库</button>
        </template>
      </view>

      <view v-if="canInspect" class="card">
        <button class="primary-btn" :loading="submitting" @click="submitInspect">提交质检判定</button>
        <text class="muted tip">不合格量将回写 U8 拒收单，合格量可分批入库。</text>
      </view>

      <view v-if="canInbound" class="card">
        <text class="section-title">入库仓库</text>
        <picker :range="warehouses" range-key="label" :value="whIndex" @change="whIndex = $event.detail.value">
          <view class="picker-box">{{ warehouses.length ? warehouses[whIndex].label : '暂无仓库（先在 PC 端同步主数据）' }}</view>
        </picker>
      </view>
    </template>
  </view>
</template>

<script setup>
import { ref, computed } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { api, hasPerm, num, fmtQty } from '../../utils/api.js'
import { RECEIPT_STATUS, tagClass } from '../../utils/labels.js'

const receiptId = ref('')
const receipt = ref(null)
const items = ref([])
const inspectInputs = ref([])
const inboundInputs = ref([])
const warehouses = ref([])
const whIndex = ref(0)
const loading = ref(true)
const submitting = ref(false)

const canInspect = computed(() => receipt.value && receipt.value.status === 'RECEIVED' && hasPerm('mes:quality:write'))
const canInbound = computed(() => receipt.value && receipt.value.status === 'INSPECTED' && hasPerm('mes:inbound:write'))

function inboundRemain(item) { return num(item.qualifiedQty) - num(item.inboundQty) }

onLoad((options) => { receiptId.value = options.id; load() })

async function load() {
  loading.value = true
  try {
    const detail = await api('/mes/receipts/' + receiptId.value)
    receipt.value = detail.receipt
    items.value = detail.items || []
    inspectInputs.value = items.value.map((it) => ({ qualified: String(num(it.receivedQty)), unqualified: '0' }))
    inboundInputs.value = items.value.map((it) => String(Math.max(0, inboundRemain(it))))
    if (hasPerm('mes:material:read')) {
      const whs = (await api('/mes/warehouses')) || []
      warehouses.value = whs.filter((w) => w.enabled !== false).map((w) => ({ whCode: w.whCode, label: `${w.name}（${w.whCode}）` }))
    }
  } catch (e) {
    uni.showToast({ title: e.message, icon: 'none' })
  } finally {
    loading.value = false
  }
}

function onQualified(i) {
  const remain = num(items.value[i].receivedQty) - num(inspectInputs.value[i].qualified)
  inspectInputs.value[i].unqualified = String(Math.max(0, remain))
}
function onUnqualified(i) {
  const remain = num(items.value[i].receivedQty) - num(inspectInputs.value[i].unqualified)
  inspectInputs.value[i].qualified = String(Math.max(0, remain))
}

async function submitInspect() {
  const lines = []
  for (let i = 0; i < items.value.length; i++) {
    const q = num(inspectInputs.value[i].qualified)
    const u = num(inspectInputs.value[i].unqualified)
    if (q < 0 || u < 0 || q + u !== num(items.value[i].receivedQty)) {
      uni.showToast({ title: '合格+不合格必须等于实收', icon: 'none' })
      return
    }
    lines.push({ receiptItemId: items.value[i].id, qualifiedQty: q, unqualifiedQty: u })
  }
  submitting.value = true
  try {
    await api('/mes/quality/incoming', { method: 'POST', body: { receiptId: receipt.value.id, lines } })
    uni.showToast({ title: '质检完成', icon: 'success' })
    load()
  } catch (e) {
    uni.showToast({ title: e.message, icon: 'none' })
  } finally {
    submitting.value = false
  }
}

async function submitInbound(item, i) {
  const qty = num(inboundInputs.value[i])
  if (qty <= 0) { uni.showToast({ title: '请输入入库数量', icon: 'none' }); return }
  if (qty > inboundRemain(item)) { uni.showToast({ title: '入库大于合格未入量', icon: 'none' }); return }
  if (!warehouses.value.length) { uni.showToast({ title: '暂无可选仓库', icon: 'none' }); return }
  try {
    await api('/mes/inbound/purchase', {
      method: 'POST',
      body: { receiptItemId: item.id, qty, whCode: warehouses.value[whIndex.value].whCode },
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
.line-name { display: block; font-size: 32rpx; font-weight: bold; margin-bottom: 8rpx; }
.qty-row { display: flex; align-items: center; gap: 16rpx; margin-top: 20rpx; }
.qty-label { font-size: 29rpx; color: #475569; white-space: nowrap; }
.qty-field { flex: 1; }
.warn { display: block; color: #dc2626; font-size: 26rpx; margin-top: 12rpx; }
.tip { display: block; margin-top: 20rpx; }
.inbound-btn { margin-top: 20rpx; height: 84rpx; line-height: 84rpx; }
.picker-box {
  border: 2rpx solid #cbd5e1; border-radius: 16rpx; height: 84rpx; line-height: 84rpx;
  padding: 0 20rpx; font-size: 31rpx; background: #ffffff;
}
</style>
