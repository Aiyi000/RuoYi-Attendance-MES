# 生产协同 MES 移动端（mobile-mes）

U8 轻量 MES + 供应商协同的 uni-app 经典版移动端，与考勤移动端 `mobile-attendance` 相互独立，
对接 RuoYi 后端 `ruoyi-mes` 模块 `/mes/**`（U8 适配层默认 mock，真实联调见设计文档阶段 4）。

## 功能

- 登录：账号密码 + 验证码（若依接口加密 AES+RSA，照 plus-ui 口径），clientid 用 sys_client 的 app 客户端。
- 底部导航：工作台 / 工单 / 扫码 / 仓库 / 我的。
- 工作台：待收货（在途）/ 待质检 / 待入库 / 回写失败 / 工单计数，按权限码显隐。
- 扫码收货：摄像头扫送货单二维码（`uni.scanCode`）或手输单号 → 实收录入（≤未收量）→ 生成收货单。
- 来料质检：合格+不合格=实收联动判定；分批入库选仓库（≤合格未入），回写队列异步回填 U8 单号。
- 工单：全部/待执行/执行中/已完成/异常筛选，详情工序进度、扫码报工（扫工单标签）、过程质检、产成品分批入库、质检记录与操作追溯。
- 仓库页：在途物料 / 收货队列 / 回写队列（失败重试）/ 到货台账。
- 角色：采购/仓库/质检/车间/供应商按权限码显隐菜单与按钮；供应商数据隔离由后端强制（绑定 vendor_code）。

## 运行

```bash
npm install
npm run dev:h5        # H5 调试，/mes /auth /system 代理到 localhost:8080
npm run build:h5
npm run build:mp-weixin   # 微信小程序（仓库/车间/供应商手机通用，不依赖钉钉）
```

选 mp-weixin 而非考勤的 mp-dingtalk：MES 使用方含外部供应商与车间 PDA/手机，不一定在钉钉内；
`package.json` 仍保留 mp-dingtalk 自定义平台配置，需要时 `npm run build:mp-dingtalk` 即可。

真机联调前：把 `src/utils/config.js` 的 `HOST` 改成后端公网 HTTPS 域名，
并加入小程序 request 合法域名；后端需先导入 `script/sql/mes.sql` 并建好各角色账号
（供应商账号还要在 PC 端绑定供应商）。
