<template>
  <view class="login-page">
    <view class="login-head">
      <text class="login-title">生产协同 MES</text>
      <text class="login-sub">U8 轻量 MES + 供应商协同 · 收货 / 质检 / 入库 / 报工</text>
    </view>
    <view class="card">
      <text class="field-label">账号</text>
      <input class="qty-input" v-model="username" placeholder="请输入账号" />
      <text class="field-label">密码</text>
      <input class="qty-input" v-model="password" password placeholder="请输入密码" />
      <template v-if="captchaEnabled">
        <text class="field-label">验证码</text>
        <view class="captcha-row">
          <input class="qty-input captcha-input" v-model="code" placeholder="验证码" />
          <image v-if="captchaImg" class="captcha-img" :src="'data:image/gif;base64,' + captchaImg" @click="loadCaptcha" />
        </view>
      </template>
      <button class="primary-btn login-btn" :loading="loading" @click="onLogin">登录</button>
      <text class="muted hint">
        演示账号：管理员 admin（密码以部署时设置为准）；采购/仓库/质检/车间/供应商账号由管理员在 PC 端建号并分配 MES 角色，供应商账号还需绑定供应商后才能看到自己的订单。
      </text>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { getCaptcha, login } from '../../utils/api.js'

const username = ref('')
const password = ref('')
const code = ref('')
const uuid = ref('')
const captchaEnabled = ref(false)
const captchaImg = ref('')
const loading = ref(false)

async function loadCaptcha() {
  try {
    const data = await getCaptcha()
    captchaEnabled.value = !!data.captchaEnabled
    uuid.value = data.uuid || ''
    captchaImg.value = data.img || ''
  } catch (e) {
    uni.showToast({ title: '验证码获取失败，请检查后端是否启动', icon: 'none' })
  }
}
onShow(loadCaptcha)

async function onLogin() {
  if (!username.value.trim() || !password.value) {
    uni.showToast({ title: '请输入账号和密码', icon: 'none' })
    return
  }
  if (captchaEnabled.value && !code.value.trim()) {
    uni.showToast({ title: '请输入验证码', icon: 'none' })
    return
  }
  loading.value = true
  try {
    await login(username.value.trim(), password.value, code.value.trim(), uuid.value)
    uni.switchTab({ url: '/pages/workbench/index' })
  } catch (e) {
    uni.showToast({ title: e.message || '登录失败', icon: 'none' })
    code.value = ''
    loadCaptcha()
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page { padding-top: 80rpx; }
.login-head { padding: 0 40rpx 12rpx; }
.login-title { display: block; font-size: 52rpx; font-weight: bold; color: #1e3a8a; }
.login-sub { display: block; font-size: 27rpx; color: #64748b; margin-top: 14rpx; }
.field-label { display: block; font-size: 28rpx; color: #475569; margin: 24rpx 0 12rpx; }
.captcha-row { display: flex; align-items: center; gap: 20rpx; }
.captcha-input { flex: 1; }
.captcha-img { width: 220rpx; height: 84rpx; border-radius: 16rpx; }
.login-btn { margin-top: 40rpx; }
.hint { display: block; margin-top: 28rpx; }
</style>
