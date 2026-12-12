<script setup>
import { HardDrive, KeyRound, ShieldAlert, X } from 'lucide-vue-next'

defineProps({
  open: { type: Boolean, default: false },
})
const emit = defineEmits(['close'])
</script>

<template>
  <Teleport to="body">
    <Transition name="fade">
      <div v-if="open" class="modal-backdrop" @mousedown.self="emit('close')">
        <section class="notice-modal" role="dialog" aria-modal="true" aria-label="使用前须知">
          <header class="notice-modal__header">
            <span class="notice-modal__icon"><ShieldAlert :size="20" /></span>
            <div>
              <h2>使用前须知</h2>
              <p>纯静态版本：数据只保存在本机浏览器</p>
            </div>
            <button class="icon-button" aria-label="关闭" @click="emit('close')"><X :size="18" /></button>
          </header>

          <ul class="notice-modal__list">
            <li>
              <span class="notice-modal__marker"><KeyRound :size="16" /></span>
              <div>
                <strong>API Key 以明文保存在浏览器</strong>
                <p>仅适合个人使用，请勿在公共或共享电脑上填写密钥；浏览器扩展与页面脚本都可能读取它。</p>
              </div>
            </li>
            <li>
              <span class="notice-modal__marker"><HardDrive :size="16" /></span>
              <div>
                <strong>换浏览器或清缓存会丢数据</strong>
                <p>模型配置与历史会话存放在本机 IndexedDB，不会同步到云端，清除浏览器数据后会全部丢失。</p>
              </div>
            </li>
          </ul>

          <footer class="notice-modal__footer">
            <p>继续使用即表示你已了解以上风险</p>
            <button class="primary-button" @click="emit('close')">我已了解</button>
          </footer>
        </section>
      </div>
    </Transition>
  </Teleport>
</template>
