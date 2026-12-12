<script setup>
import { AlertTriangle } from 'lucide-vue-next'

defineProps({
  open: { type: Boolean, default: false },
})
const emit = defineEmits(['close', 'confirm'])
</script>

<template>
  <Teleport to="body">
    <Transition name="fade">
      <div v-if="open" class="modal-backdrop" @mousedown.self="emit('close')">
        <section class="confirm-modal" role="dialog" aria-modal="true" aria-label="清除本地数据">
          <span class="confirm-modal__icon"><AlertTriangle :size="20" /></span>
          <h2>清除所有本地数据？</h2>
          <p>将删除全部会话、消息与模型配置，包括已保存的 API Key。此操作无法撤销。</p>
          <div class="confirm-modal__actions">
            <button class="secondary-button" @click="emit('close')">取消</button>
            <button class="danger-solid-button" @click="emit('confirm')">确认清除</button>
          </div>
        </section>
      </div>
    </Transition>
  </Teleport>
</template>
