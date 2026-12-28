<template>
  <view>
    <view class="page-head">
      <text class="page-title">扫码</text>
      <text class="page-sub">扫送货单二维码收货，扫工单标签报工；也可以手输单号</text>
    </view>
    <view class="card">
      <button class="primary-btn scan-btn" @click="onScan">摄像头扫码</button>
      <text class="muted scan-tip">H5 调试没有摄像头扫码时，请在下面手输单号（SH 送货单 / WO 工单）。</text>
      <input class="qty-input" v-model="manual" placeholder="输入单号，如 SH20261228001 / WO20261228001" />
      <button class="plain-btn manual-btn" @click="onManual">按单号打开</button>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { scanCode, parseScan } from '../../utils/labels.js'
import { hasPerm } from '../../utils/api.js'

const manual = ref('')

async function onScan() {
  try {
    const content = await scanCode()
    openByContent(content)
  } catch (e) {
    uni.showToast({ title: '扫码未完成，可手输单号', icon: 'none' })
  }
}
function onManual() {
  if (!manual.value.trim()) {
    uni.showToast({ title: '请输入单号', icon: 'none' })
    return
  }
  openByContent(manual.value.trim())
}

function openByContent(content) {
  const parsed = parseScan(content)
  if (parsed.type === 'delivery') {
    if (!hasPerm('mes:receipt:write')) {
      uni.showToast({ title: '当前账号没有收货权限', icon: 'none' })
      return
    }
    uni.navigateTo({
      url: '/pages/receive/index?no=' + encodeURIComponent(parsed.no) + '&token=' + encodeURIComponent(parsed.qrToken),
    })
  } else if (parsed.type === 'workOrder') {
    uni.navigateTo({ url: '/pages/workorder/index?no=' + encodeURIComponent(parsed.no) })
  } else {
    uni.showToast({ title: '无法识别该单号', icon: 'none' })
  }
}
</script>

<style scoped>
.scan-btn { height: 140rpx; line-height: 140rpx; font-size: 40rpx; }
.scan-tip { display: block; margin: 24rpx 0; }
.manual-btn { margin-top: 24rpx; }
</style>
