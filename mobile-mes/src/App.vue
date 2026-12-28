<script>
import { TOKEN_KEY } from './utils/config.js'
export default {
  onLaunch: function () {
    // 有 token 直接进工作台，没有停在登录页
    if (uni.getStorageSync(TOKEN_KEY)) {
      uni.switchTab({ url: '/pages/workbench/index' })
    }
  },
  onShow: function () {},
  onHide: function () {},
}
</script>

<style>
/* 公共样式：深蓝主题（与 PC 看板一致），大字号大按钮，适配仓库/车间现场操作 */
page {
  background-color: #f1f5f9;
  font-size: 32rpx;
  color: #1f2937;
}
.card {
  background: #ffffff;
  border-radius: 24rpx;
  padding: 28rpx;
  margin: 24rpx;
  box-shadow: 0 4rpx 24rpx rgba(15, 23, 42, 0.06);
}
.muted { color: #6b7280; font-size: 26rpx; line-height: 1.6; }
.primary-btn {
  background-color: #1d4ed8; color: #ffffff; font-size: 34rpx;
  height: 96rpx; line-height: 96rpx; border-radius: 48rpx;
}
.plain-btn {
  background: #ffffff; color: #1d4ed8; font-size: 32rpx;
  height: 96rpx; line-height: 96rpx; border-radius: 48rpx; border: 2rpx solid #1d4ed8;
}
.danger-outline-btn {
  background: #ffffff; color: #dc2626; font-size: 32rpx;
  height: 96rpx; line-height: 96rpx; border-radius: 48rpx; border: 2rpx solid #dc2626;
}
.primary-btn::after, .plain-btn::after, .danger-outline-btn::after { border: none; }
.page-head { padding: 36rpx 28rpx 4rpx; }
.page-title { display: block; font-size: 38rpx; font-weight: bold; color: #111827; }
.page-sub { display: block; font-size: 26rpx; color: #6b7280; margin-top: 10rpx; }
.status-tag { font-size: 24rpx; line-height: 1; padding: 10rpx 18rpx; border-radius: 999rpx; white-space: nowrap; }
.st-pending { background: #fff7ed; color: #ea580c; }
.st-approved { background: #f0fdf4; color: #16a34a; }
.st-rejected { background: #fef2f2; color: #dc2626; }
.st-default { background: #f1f5f9; color: #64748b; }
.type-chip { font-size: 26rpx; color: #1d4ed8; background: #eff6ff; padding: 8rpx 16rpx; border-radius: 999rpx; }
.section-title { display: block; font-size: 32rpx; font-weight: bold; margin-bottom: 16rpx; }
.row-between { display: flex; justify-content: space-between; align-items: center; }
.qty-input {
  border: 2rpx solid #cbd5e1; border-radius: 16rpx; height: 84rpx;
  padding: 0 20rpx; font-size: 32rpx; background: #ffffff; box-sizing: border-box;
}
.empty-state { display: flex; flex-direction: column; align-items: center; padding: 64rpx 28rpx; }
.empty-title { font-size: 30rpx; color: #475569; }
.empty-sub { font-size: 26rpx; color: #94a3b8; margin-top: 10rpx; }
.loading-box { display: flex; flex-direction: column; align-items: center; padding: 64rpx 0; }
.loading-box .muted { margin-top: 20rpx; }
.spinner {
  width: 56rpx; height: 56rpx; border-radius: 50%;
  border: 6rpx solid #dbeafe; border-top-color: #1d4ed8; animation: spin 0.9s linear infinite;
}
@keyframes spin { from { transform: rotate(0deg); } to { transform: rotate(360deg); } }
</style>
