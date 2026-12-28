<script setup lang="ts">
import { ref } from 'vue';
import QRCode from 'qrcode';
import type { DeliveryLabel, DeliveryPrint, WorkOrderLabel } from '@/api/mes/types';
import { fmtQty } from '../shared/labels';

/**
 * 打印预览（阶段 2 浏览器打印）：送货单 A4 横版 / 物料标签 / 工单标签。
 * 二维码内容为后端打印接口给的校验串（deliveryNo:qrToken[:行id]、工单号），前端 qrcode 生成。
 * 打印走隐藏 iframe + @page 尺寸，避免污染主页面样式；标签直连打印机（TSPL/ZPL）列三期。
 */
defineOptions({ name: 'MesPrintPreview' });

const visible = ref(false);
const title = ref('打印预览');
const html = ref('');
const pageCss = ref('@page { size: A4 landscape; margin: 10mm; }');

function esc(v: unknown): string {
  return String(v ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;');
}

async function qrImg(content: string, size: number): Promise<string> {
  try {
    const url = await QRCode.toDataURL(content, { width: size * 3, margin: 1 });
    return `<img src="${url}" style="width:${size}px;height:${size}px" alt="qr" />`;
  } catch {
    return `<div style="width:${size}px;height:${size}px;border:1px dashed #999;display:flex;align-items:center;justify-content:center;font-size:10px">${esc(content)}</div>`;
  }
}

const baseCss = `
  * { box-sizing: border-box; font-family: "Microsoft YaHei", sans-serif; color: #111; }
  table { border-collapse: collapse; width: 100%; }
  th, td { border: 1px solid #333; padding: 6px 8px; font-size: 13px; text-align: left; }
  th { background: #f2f2f2; }
  .num { text-align: right; }
`;

async function openDelivery(data: DeliveryPrint): Promise<void> {
  const d = data.delivery;
  const qr = await qrImg(data.qrContent, 110);
  const rows = data.items
    .map(
      (it, i) => `<tr>
        <td>${i + 1}</td><td>${esc(it.u8OrderNo)}</td><td>${esc(it.invCode)}</td>
        <td>${esc(it.invName)}</td><td>${esc(it.spec)}</td>
        <td class="num">${fmtQty(it.deliveryQty)}</td><td>${esc(it.unit)}</td><td></td>
      </tr>`,
    )
    .join('');
  title.value = `送货单打印预览 · ${d.deliveryNo}`;
  pageCss.value = '@page { size: A4 landscape; margin: 10mm; }';
  html.value = `<style>${baseCss}</style>
    <div style="display:flex;justify-content:space-between;align-items:flex-start">
      <div>
        <h2 style="margin:0 0 8px">送 货 单</h2>
        <div style="font-size:14px;line-height:1.9">
          送货单号：<b>${esc(d.deliveryNo)}</b><br/>
          供应商：${esc(d.vendorName)}（${esc(d.vendorCode)}）<br/>
          计划到货：${esc(d.planDate)}${d.remark ? `<br/>备注：${esc(d.remark)}` : ''}
        </div>
      </div>
      <div style="text-align:center">${qr}<div style="font-size:11px;margin-top:2px">${esc(d.deliveryNo)}</div></div>
    </div>
    <table style="margin-top:12px">
      <thead><tr><th style="width:40px">序号</th><th>U8订单号</th><th>存货编码</th><th>存货名称</th>
      <th>规格型号</th><th style="width:90px">送货数量</th><th style="width:60px">单位</th><th style="width:110px">实收/签收</th></tr></thead>
      <tbody>${rows}</tbody>
    </table>
    <div style="display:flex;gap:60px;margin-top:22px;font-size:13px">
      <span>送货人：____________</span><span>仓库收货：____________</span><span>质检：____________</span>
    </div>`;
  visible.value = true;
}

async function openLabels(labels: DeliveryLabel[]): Promise<void> {
  const cards = await Promise.all(
    labels.map(async (l) => {
      const qr = await qrImg(l.qrContent, 84);
      return `<div style="width:78mm;height:48mm;border:1px solid #333;padding:4mm;display:flex;gap:3mm;page-break-after:always">
        <div style="flex:1;font-size:12px;line-height:1.7">
          <div style="font-size:14px;font-weight:700">${esc(l.invName)}</div>
          编码：${esc(l.invCode)}<br/>规格：${esc(l.spec) || '-'}<br/>
          数量：<b>${fmtQty(l.qty)} ${esc(l.unit)}</b><br/>送货单：${esc(l.deliveryNo)}
        </div>
        <div style="text-align:center">${qr}</div>
      </div>`;
    }),
  );
  title.value = '物料标签打印预览';
  pageCss.value = '@page { size: 80mm 50mm; margin: 1mm; }';
  html.value = `<style>${baseCss}</style>${cards.join('')}`;
  visible.value = true;
}

async function openWorkOrderLabel(label: WorkOrderLabel): Promise<void> {
  const qr = await qrImg(label.qrContent, 84);
  title.value = `工单标签打印预览 · ${label.workOrderNo}`;
  pageCss.value = '@page { size: 80mm 50mm; margin: 1mm; }';
  html.value = `<style>${baseCss}</style>
    <div style="width:78mm;height:48mm;border:1px solid #333;padding:4mm;display:flex;gap:3mm">
      <div style="flex:1;font-size:12px;line-height:1.7">
        <div style="font-size:14px;font-weight:700">${esc(label.invName)}</div>
        工单号：<b>${esc(label.workOrderNo)}</b><br/>
        U8订单：${esc(label.u8OrderNo)}<br/>
        编码：${esc(label.invCode)}　规格：${esc(label.spec) || '-'}<br/>
        计划：<b>${fmtQty(label.planQty)} ${esc(label.unit)}</b>　当前工序：${esc(label.currentProcess) || '-'}
      </div>
      <div style="text-align:center">${qr}</div>
    </div>`;
  visible.value = true;
}

function doPrint(): void {
  const iframe = document.createElement('iframe');
  iframe.style.cssText = 'position:fixed;right:0;bottom:0;width:0;height:0;border:0';
  document.body.appendChild(iframe);
  const doc = iframe.contentWindow?.document;
  if (!doc) return;
  doc.open();
  doc.write(`<!doctype html><html><head><meta charset="utf-8"><style>${pageCss.value} body{margin:0}</style></head><body>${html.value}</body></html>`);
  doc.close();
  iframe.contentWindow?.focus();
  iframe.contentWindow?.print();
  setTimeout(() => iframe.remove(), 1000);
}

defineExpose({ openDelivery, openLabels, openWorkOrderLabel });
</script>

<template>
  <el-dialog v-model="visible" :title="title" width="920px" append-to-body>
    <div class="mes-print-preview" v-html="html" />
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button type="primary" @click="doPrint">打印</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.mes-print-preview {
  background: #fff;
  padding: 16px;
  overflow-x: auto;
}
</style>
