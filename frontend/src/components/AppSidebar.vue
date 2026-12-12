<script setup>
import { computed } from 'vue'
import { MessageSquare, PanelLeftClose, Plus, Settings, Sparkles, Trash2, X } from 'lucide-vue-next'

const props = defineProps({
  conversations: { type: Array, default: () => [] },
  selectedId: { type: Number, default: null },
  open: { type: Boolean, default: false },
})

const emit = defineEmits(['newChat', 'select', 'remove', 'openSettings', 'close', 'collapse'])

const groups = computed(() => {
  const result = [
    { label: '今天', items: [] },
    { label: '昨天', items: [] },
    { label: '更早', items: [] },
  ]
  const now = new Date()
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
  const yesterday = today - 86400000
  props.conversations.forEach((item) => {
    const time = new Date(item.updatedAt).getTime()
    result[time >= today ? 0 : time >= yesterday ? 1 : 2].items.push(item)
  })
  return result.filter((group) => group.items.length)
})
</script>

<template>
  <aside class="sidebar" :class="{ 'sidebar--open': open }">
    <div class="brand">
      <div class="brand__mark"><Sparkles :size="19" /></div>
      <div>
        <strong>LingChat</strong>
        <span>AI WORKSPACE</span>
      </div>
      <button class="icon-button sidebar__collapse" title="收起侧栏" aria-label="收起侧栏" @click="emit('collapse')">
        <PanelLeftClose :size="19" />
      </button>
      <button class="icon-button sidebar__close" aria-label="关闭侧栏" @click="emit('close')"><X :size="20" /></button>
    </div>

    <button class="new-chat" @click="emit('newChat')">
      <Plus :size="18" />
      <span>新建会话</span>
      <kbd>Ctrl K</kbd>
    </button>

    <div class="history-label">历史会话 <span>{{ conversations.length }}</span></div>
    <div class="history-list">
      <div v-if="!conversations.length" class="history-empty">
        <MessageSquare :size="26" />
        <p>还没有会话</p>
        <span>开始一段新的对话吧</span>
      </div>
      <section v-for="group in groups" :key="group.label" class="history-group">
        <h3>{{ group.label }}</h3>
        <div
          v-for="item in group.items"
          :key="item.id"
          class="history-item"
          :class="{ active: selectedId === item.id }"
          role="button"
          tabindex="0"
          @click="emit('select', item.id)"
          @keydown.enter="emit('select', item.id)"
        >
          <div class="history-item__content">
            <p>{{ item.title }}</p>
            <span>{{ item.modelName }} · {{ item.messageCount / 2 }} 轮</span>
          </div>
          <button class="history-item__delete" aria-label="删除会话" @click.stop="emit('remove', item.id)">
            <Trash2 :size="15" />
          </button>
        </div>
      </section>
    </div>

    <div class="sidebar__footer">
      <button class="settings-button" @click="emit('openSettings')">
        <Settings :size="18" />
        <span>模型配置</span>
        <span class="settings-button__hint">OpenAI 兼容</span>
      </button>
      <div class="connection-status"><i></i> 本地工作区</div>
    </div>
  </aside>
</template>
