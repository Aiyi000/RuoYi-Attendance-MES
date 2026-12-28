<template>
  <view>
    <view class="page-head">
      <text class="page-title">我的</text>
      <text class="page-sub">账号与权限</text>
    </view>
    <view class="card">
      <text class="user-name">{{ user.nickName || user.userName || '—' }}</text>
      <text class="muted">账号 {{ user.userName || '—' }}</text>
      <view class="chips">
        <text v-for="r in roles" :key="r" class="type-chip">{{ ROLE_NAME[r] || r }}</text>
      </view>
      <text v-if="supplier" class="muted">供应商账号：只能查看本企业采购订单、送货单、在途与台账（后端隔离）。</text>
    </view>
    <view class="card">
      <button class="danger-outline-btn" @click="onLogout">退出登录</button>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { getUser, getRoles, isSupplier, logout } from '../../utils/api.js'
import { ROLE_NAME } from '../../utils/labels.js'

const user = ref({})
const roles = ref([])
const supplier = isSupplier()
onShow(() => { user.value = getUser() || {}; roles.value = getRoles() })

function onLogout() {
  uni.showModal({
    title: '退出登录',
    content: '确定要退出当前账号吗？',
    success: (res) => { if (res.confirm) logout() },
  })
}
</script>

<style scoped>
.user-name { display: block; font-size: 40rpx; font-weight: bold; margin-bottom: 10rpx; }
.chips { display: flex; flex-wrap: wrap; gap: 14rpx; margin: 20rpx 0; }
</style>
