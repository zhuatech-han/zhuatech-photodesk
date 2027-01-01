<!-- 知华科技（上海如静知华信息科技有限公司） · https://www.zhuatech.cn/ · 商业授权微信 zhuatech / zhuatech2 -->
<script setup>
defineProps({ text: { type: String, required: true } });
</script>
<template>
  <span
    class="record-status"
    :class="{
      'record-status--success': [
        '成功',
        '启用',
        '可预约',
        '已完成',
        '已接单',
        '已到店',
      ].includes(text),
      'record-status--pending': ['待确认', '待支付', '待接单'].includes(text),
      'record-status--error': ['失败', '拒绝', '爽约', '已满'].includes(text),
    }"
    ><i class="record-status-dot" aria-hidden="true"></i>{{ text || "—" }}</span
  >
</template>
