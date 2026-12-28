<template>
  <view>
    <view class="page-head">
      <text class="page-title">扫码收货</text>
      <text class="page-sub">核对送货单后录入实收，提交生成收货单并回写 U8 到货单</text>
    </view>
    <view class="card">
      <view class="search-row">
        <input class="qty-input search-input" v-model="deliveryNo" placeholder="送货单号 SH…" />
        <button class="plain-btn search-btn" @click="onScan">扫码</button>
        <button class="primary-btn search-btn" @click="loadDelivery">查询</button>
      </view>
    </view>

    <view v-if="loading" class="loading-box"><view class="spinner"></view><text class="muted">加载中…</text></view>
    <template v-else-if="delivery">
      <view class="card">
        <view class="row-between">
          <text class="doc-no">{{ delivery.deliveryNo }}</text>
          <text class="status-tag" :class="tagClass(delivery.status)">{{ DELIVERY_STATUS[delivery.status] || delivery.status }}</text>
        </view>
        <text class="muted">供应商 {{ delivery.vendorName || delivery.vendorCode }} · 计划到货 {{ delivery.planDate || '—' }}</text>
      </view>
      <view v-for="(line, i) in lines" :key="line.id" class="card">
        <text class="line-name">{{ line.invName }}<text v-if="line.spec" class="muted">（{{ line.spec }}）</text></text>
        <text class="muted">存货 {{ line.invCode }} · U8订单 {{ line.u8OrderNo || '—' }}</text>
        <text class="muted">送货 {{ fmtQty(line.deliveryQty) }} · 已收 {{ fmtQty(line.receivedQty) }} · 未收 {{ fmtQty(remain(line)) }} {{ line.unit || '' }}</text>
        <view class="qty-row">
          <text class="qty-label">本次实收</text>
          <input class="qty-input qty-field" type="digit" v-model="inputs[i]" placeholder="0" />
          <text class="muted">{{ line.unit || '' }}</text>
        </view>
        <text v-if="num(inputs[i]) > remain(line)" class="warn">实收不能大于未收量 {{ fmtQty(remain(line)) }}</text>
      </view>
      <view class="card">
        <button class="primary-btn" :loading="submitting" @click="submit">确认收货</button>
        <text class="muted tip">实收 ≤ 未收量；收货后到来料质检判定合格/不合格。</text>
      </view>
    </template>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { api, num, fmtQty } from '../../utils/api.js'
import { DELIVERY_STATUS, tagClass, scanCode, parseScan } from '../../utils/labels.js'

const deliveryNo = ref('')
const qrToken = ref('')
const delivery = ref(null)
const lines = ref([])
const inputs = ref([])
const loading = ref(false)
const submitting = ref(false)

function remain(line) { return num(line.deliveryQty) - num(line.receivedQty) }

onLoad((options) => {
  if (options.no) {
    deliveryNo.value = decodeURIComponent(options.no)
    qrToken.value = options.token ? decodeURIComponent(options.token) : ''
    loadDelivery()
  }
})

async function onScan() {
  try {
    const parsed = parseScan(await scanCode())
    if (parsed.type !== 'delivery') {
      uni.showToast({ title: '这不是送货单二维码', icon: 'none' })
      return
    }
    deliveryNo.value = parsed.no
    qrToken.value = parsed.qrToken
    loadDelivery()
  } catch {
    uni.showToast({ title: '扫码未完成，可手输单号', icon: 'none' })
  }
}

async function loadDelivery() {
  const no = deliveryNo.value.trim()
  if (!no) {
    uni.showToast({ title: '请输入或扫描送货单号', icon: 'none' })
    return
  }
  loading.value = true
  try {
    const list = (await api('/mes/deliveries?keyword=' + encodeURIComponent(no))) || []
    const found = list.find((d) => d.deliveryNo === no) || list[0]
    if (!found) throw new Error('送货单不存在：' + no)
    const detail = await api('/mes/deliveries/' + found.id)
    delivery.value = detail.delivery
    lines.value = detail.items || []
    inputs.value = lines.value.map((l) => String(Math.max(0, remain(l))))
  } catch (e) {
    delivery.value = null
    uni.showToast({ title: e.message, icon: 'none' })
  } finally {
    loading.value = false
  }
}

async function submit() {
  const submitLines = []
  for (let i = 0; i < lines.value.length; i++) {
    const qty = num(inputs.value[i])
    if (qty < 0) { uni.showToast({ title: '实收数量不能为负', icon: 'none' }); return }
    if (qty > remain(lines.value[i])) {
      uni.showToast({ title: `${lines.value[i].invName} 实收大于未收量`, icon: 'none' })
      return
    }
    if (qty > 0) submitLines.push({ deliveryItemId: lines.value[i].id, receivedQty: qty })
  }
  if (!submitLines.length) {
    uni.showToast({ title: '请至少录入一行实收数量', icon: 'none' })
    return
  }
  submitting.value = true
  try {
    const receipt = await api('/mes/receipts', {
      method: 'POST',
      body: { deliveryNo: delivery.value.deliveryNo, qrToken: qrToken.value || undefined, lines: submitLines },
    })
    uni.showToast({ title: '收货成功', icon: 'success' })
    uni.redirectTo({ url: '/pages/receipt/index?id=' + receipt.id })
  } catch (e) {
    uni.showToast({ title: e.message, icon: 'none' })
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.search-row { display: flex; gap: 14rpx; }
.search-input { flex: 1; }
.search-btn { width: 140rpx; height: 84rpx; line-height: 84rpx; font-size: 30rpx; }
.doc-no { font-size: 33rpx; font-weight: bold; color: #1e3a8a; }
.line-name { display: block; font-size: 32rpx; font-weight: bold; margin-bottom: 8rpx; }
.qty-row { display: flex; align-items: center; gap: 18rpx; margin-top: 20rpx; }
.qty-label { font-size: 30rpx; color: #475569; }
.qty-field { flex: 1; }
.warn { display: block; color: #dc2626; font-size: 26rpx; margin-top: 12rpx; }
.tip { display: block; margin-top: 20rpx; }
</style>
