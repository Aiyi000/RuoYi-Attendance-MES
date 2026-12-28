// 状态文案（与后端枚举/plus-ui mes/shared/labels.ts 同口径）
export const DELIVERY_STATUS = {
  DRAFT: '草稿', IN_TRANSIT: '在途', PART_RECEIVED: '部分收货',
  RECEIVED: '已收货', INBOUNDED: '已入库', REJECTED: '已拒收',
}
export const RECEIPT_STATUS = { RECEIVED: '待质检', INSPECTED: '待入库', INBOUNDED: '已入库' }
export const WORK_ORDER_STATUS = { PENDING: '待执行', RUNNING: '执行中', DONE: '已完成', ABNORMAL: '异常' }
export const PROCESS_STATUS = { NOT_STARTED: '未开始', RUNNING: '进行中', DONE: '已完成' }
export const QUEUE_STATUS = { PENDING: '待处理', PROCESSING: '处理中', DONE: '已完成', FAILED: '失败待核对' }
export const QUEUE_BIZ = {
  ARRIVAL: '采购到货回写', REJECT: '采购拒收回写',
  PURCHASE_IN: '采购入库回写', PRODUCT_IN: '产成品入库回写',
}
export const ROLE_NAME = {
  superadmin: '超级管理员', mes_purchase: '采购', mes_warehouse: '仓库',
  mes_quality: '质检', mes_workshop: '车间', mes_supplier: '供应商',
}

export function tagClass(status) {
  if (['DONE', 'INBOUNDED', 'RECEIVED'].includes(status)) return 'st-approved'
  if (['FAILED', 'ABNORMAL', 'REJECTED'].includes(status)) return 'st-rejected'
  if (['RUNNING', 'IN_TRANSIT', 'PART_RECEIVED', 'INSPECTED', 'PENDING', 'PROCESSING'].includes(status)) return 'st-pending'
  return 'st-default'
}

/**
 * 解析扫码内容：
 * - 送货单二维码：deliveryNo:qrToken（物料标签再多一段行 id）
 * - 工单标签二维码：workOrderNo（WO 开头）
 * - 手输单号：SH/WO 开头按单号识别
 * 返回 { type: 'delivery'|'workOrder'|'unknown', no, qrToken }
 */
export function parseScan(content) {
  const text = String(content || '').trim()
  if (!text) return { type: 'unknown', no: '', qrToken: '' }
  const parts = text.split(':')
  const no = parts[0].trim()
  if (/^WO/i.test(no)) return { type: 'workOrder', no, qrToken: '' }
  if (/^SH/i.test(no)) return { type: 'delivery', no, qrToken: parts[1] ? parts[1].trim() : '' }
  if (parts.length > 1) return { type: 'delivery', no, qrToken: parts[1].trim() }
  return { type: 'unknown', no: text, qrToken: '' }
}

/** 调摄像头扫码（真机/PDA）；H5 无摄像头扫码时回调失败，页面引导手输单号。 */
export function scanCode() {
  return new Promise((resolve, reject) => {
    uni.scanCode({
      scanType: ['qrCode', 'barCode'],
      success: (res) => resolve(res.result || ''),
      fail: (err) => reject(new Error((err && err.errMsg) || '扫码取消')),
    })
  })
}
