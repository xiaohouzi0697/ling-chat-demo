<script setup>
import { computed, onMounted, onUnmounted, ref, watch, watchEffect } from 'vue'
import { AlertCircle, CheckCircle2, X } from 'lucide-vue-next'
import AppSidebar from './components/AppSidebar.vue'
import ChatView from './components/ChatView.vue'
import ModelSettings from './components/ModelSettings.vue'
import NoticeModal from './components/NoticeModal.vue'
import ConfirmModal from './components/ConfirmModal.vue'
import { configStore, conversationStore, requestPersistentStorage } from './storage'
import { streamChat } from './llm'

const DEFAULT_SYSTEM_PROMPT = '你是一位专业、乐于助人的 AI 助手。请使用规范、清晰的 Markdown 回答，不要在正文中输出无意义的井号或其他格式占位符。'
const HISTORY_LIMIT = 20

const themePresets = [
  { id: 'lime', name: '青柠', accent: '#c3f284', hover: '#d6f8a6', soft: '#ebf6de', ink: '#355b3e' },
  { id: 'ocean', name: '海蓝', accent: '#a9cdf7', hover: '#bfdcff', soft: '#e9f2fc', ink: '#315b7b' },
  { id: 'violet', name: '紫罗兰', accent: '#d5bef7', hover: '#e3d1ff', soft: '#f1eafb', ink: '#5b427d' },
  { id: 'peach', name: '暖橙', accent: '#ffc69a', hover: '#ffd7b6', soft: '#fff0e3', ink: '#7a4d2f' },
  { id: 'rose', name: '玫瑰', accent: '#f6b8c8', hover: '#ffcbdb', soft: '#fceaf0', ink: '#7a3f52' },
]

const savedTheme = localStorage.getItem('lingchat-theme')
const themeId = ref(themePresets.some((item) => item.id === savedTheme) ? savedTheme : 'lime')
const activeTheme = computed(() => themePresets.find((theme) => theme.id === themeId.value) || themePresets[0])
const themeStyle = computed(() => ({
  '--accent': activeTheme.value.accent,
  '--accent-hover': activeTheme.value.hover,
  '--accent-soft': activeTheme.value.soft,
  '--accent-ink': activeTheme.value.ink,
}))
watchEffect(() => {
  const root = document.documentElement.style
  Object.entries(themeStyle.value).forEach(([key, value]) => root.setProperty(key, value))
})

const configs = ref([])
const conversations = ref([])
const selectedConfigId = ref(Number(localStorage.getItem('lingchat-config-id')) || null)
const current = ref(null)
const selectedId = ref(null)
const loadingConfigs = ref(true)
const loadingConversation = ref(false)
const sending = ref(false)
const settingsOpen = ref(false)
const noticeOpen = ref(false)
const clearConfirmOpen = ref(false)
const sidebarOpen = ref(false)
const sidebarCollapsed = ref(localStorage.getItem('lingchat-sidebar-collapsed') === '1')
const toast = ref(null)
let toastTimer
let abortController = null

const summaries = computed(() => conversations.value.map((conversation) => ({
  ...conversation,
  modelName: configs.value.find((config) => config.id === conversation.modelConfigId)?.name || '未知模型',
})))

function notify(message, type = 'error', hint = '') {
  window.clearTimeout(toastTimer)
  toast.value = { message, type, hint }
  toastTimer = window.setTimeout(() => { toast.value = null }, 4000)
}

async function loadConfigs() {
  try {
    configs.value = await configStore.list()
    if (!configs.value.some((config) => config.id === selectedConfigId.value)) {
      selectedConfigId.value = configs.value[0]?.id ?? null
    }
  } catch (error) {
    notify(`读取本地模型配置失败：${error.message}`)
  } finally {
    loadingConfigs.value = false
  }
}

async function loadConversations() {
  try {
    conversations.value = await conversationStore.list()
  } catch (error) {
    notify(`读取本地会话失败：${error.message}`)
  }
}

async function selectConversation(id) {
  if (sending.value) {
    sidebarOpen.value = false
    return
  }
  if (selectedId.value === id) {
    sidebarOpen.value = false
    return
  }
  loadingConversation.value = true
  sidebarOpen.value = false
  try {
    const conversation = await conversationStore.get(id)
    if (!conversation) {
      await loadConversations()
      return
    }
    const messages = await conversationStore.messages(id)
    selectedId.value = id
    selectedConfigId.value = conversation.modelConfigId
    current.value = {
      ...conversation,
      modelName: configs.value.find((config) => config.id === conversation.modelConfigId)?.name || '未知模型',
      messages,
    }
  } catch (error) {
    notify(`读取会话失败：${error.message}`)
  } finally {
    loadingConversation.value = false
  }
}

function newChat() {
  if (sending.value) return
  selectedId.value = null
  current.value = null
  sidebarOpen.value = false
}

function toggleSidebar() {
  if (window.matchMedia('(max-width: 800px)').matches) {
    sidebarOpen.value = !sidebarOpen.value
  } else {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }
}

async function syncConversationMeta() {
  if (!current.value) return
  const record = await conversationStore.get(current.value.id)
  if (!record) return
  record.title = current.value.title
  record.updatedAt = new Date().toISOString()
  record.messageCount = current.value.messages.length
  await conversationStore.update(record)
  await loadConversations()
}

function pickConfig() {
  const configId = current.value?.modelConfigId ?? selectedConfigId.value
  return configs.value.find((config) => config.id === configId) || null
}

async function sendMessage(content) {
  if (sending.value) return
  const config = pickConfig()
  if (!config) {
    settingsOpen.value = true
    notify('请先添加并选择一个模型配置')
    return
  }
  if (!config.apiKey) {
    settingsOpen.value = true
    notify('请先在模型配置中填写 API Key')
    return
  }

  sending.value = true
  const now = new Date().toISOString()
  let tempAssistantId = null
  let streamedContent = ''
  let pendingContent = ''
  let renderFrame = null
  const startedAt = Date.now()

  try {
    if (!current.value) {
      const id = await conversationStore.create({
        title: '新会话',
        modelConfigId: config.id,
        messageCount: 0,
        createdAt: now,
        updatedAt: now,
      })
      current.value = {
        id,
        title: '新会话',
        modelConfigId: config.id,
        modelName: config.name,
        createdAt: now,
        updatedAt: now,
        messages: [],
      }
      selectedId.value = id
    }

    const conversationId = current.value.id
    const userMessage = await conversationStore.addMessage({
      conversationId,
      role: 'user',
      content,
      createdAt: now,
      stopped: false,
    })
    current.value.messages.push(userMessage)
    if (current.value.title === '新会话') {
      current.value.title = content.length > 24 ? `${content.slice(0, 24)}…` : content
    }

    const history = current.value.messages
      .filter((message) => message.content)
      .slice(-HISTORY_LIMIT)
      .map((message) => ({ role: message.role, content: message.content }))
    const systemPrompt = (config.systemPrompt || '').trim() || DEFAULT_SYSTEM_PROMPT
    const requestMessages = [{ role: 'system', content: systemPrompt }, ...history]

    tempAssistantId = -Date.now()
    abortController = new AbortController()

    const ensureAssistant = () => {
      let assistant = current.value.messages.find((message) => message.id === tempAssistantId)
      if (!assistant) {
        assistant = {
          id: tempAssistantId,
          role: 'assistant',
          content: '',
          createdAt: new Date().toISOString(),
          stopped: false,
        }
        current.value.messages.push(assistant)
      }
      return assistant
    }

    const flushFrame = () => {
      if (renderFrame !== null) {
        window.cancelAnimationFrame(renderFrame)
        renderFrame = null
      }
      streamedContent += pendingContent
      pendingContent = ''
    }

    const saveAssistant = async (text, stopped, usage) => {
      const saved = await conversationStore.addMessage({
        conversationId,
        role: 'assistant',
        content: text,
        createdAt: new Date().toISOString(),
        inputTokens: usage?.inputTokens ?? null,
        outputTokens: usage?.outputTokens ?? null,
        durationMs: Date.now() - startedAt,
        stopped,
      })
      const index = current.value.messages.findIndex((message) => message.id === tempAssistantId)
      if (index >= 0) current.value.messages.splice(index, 1, saved)
      else current.value.messages.push(saved)
      return saved
    }

    await streamChat(config, requestMessages, {
      onDelta(chunk) {
        pendingContent += chunk
        if (renderFrame !== null) return
        renderFrame = window.requestAnimationFrame(() => {
          renderFrame = null
          streamedContent += pendingContent
          pendingContent = ''
          ensureAssistant().content = streamedContent
        })
      },
      async onDone(usage) {
        flushFrame()
        const assistant = ensureAssistant()
        assistant.content = streamedContent
        if (!streamedContent.trim()) throw new Error('模型返回了空内容，请检查模型配置')
        await saveAssistant(streamedContent, false, usage)
      },
    }, abortController.signal)
    await syncConversationMeta()
  } catch (error) {
    flushFrameOrigin()
    if (abortController?.signal.aborted) {
      await saveStoppedPart(true)
      await syncConversationMeta()
    } else {
      if (current.value) {
        const index = current.value.messages.findIndex((message) => message.id === tempAssistantId)
        if (index >= 0 && !streamedContent.trim()) current.value.messages.splice(index, 1)
      }
      notify(error.message || '发送失败，请稍后重试')
      if (streamedContent) {
        await saveStoppedPart(true).catch(() => {})
        await syncConversationMeta().catch(() => {})
      }
    }
  } finally {
    abortController = null
    sending.value = false
  }

  function flushFrameOrigin() {
    if (renderFrame !== null) {
      window.cancelAnimationFrame(renderFrame)
      renderFrame = null
    }
    streamedContent += pendingContent
    pendingContent = ''
  }

  async function saveStoppedPart(stopped) {
    if (!current.value) return
    const index = current.value.messages.findIndex((message) => message.id === tempAssistantId)
    if (!streamedContent.trim()) {
      // 一个字都没生成时不保留空消息
      if (index >= 0) current.value.messages.splice(index, 1)
      return
    }
    const existing = index >= 0 ? current.value.messages[index] : null
    if (existing) existing.content = streamedContent
    const saved = await conversationStore.addMessage({
      conversationId: current.value.id,
      role: 'assistant',
      content: streamedContent,
      createdAt: new Date().toISOString(),
      inputTokens: null,
      outputTokens: null,
      durationMs: Date.now() - startedAt,
      stopped,
    })
    if (index >= 0) current.value.messages.splice(index, 1, saved)
    else current.value.messages.push(saved)
  }
}

function stopGeneration() {
  if (abortController) abortController.abort()
}

function closeNotices() {
  noticeOpen.value = false
  localStorage.setItem('lingchat-notice-ack', '1')
}

async function clearAllData() {
  try {
    await Promise.all([configStore.clear(), conversationStore.clear()])
    configs.value = []
    conversations.value = []
    current.value = null
    selectedId.value = null
    selectedConfigId.value = null
    localStorage.removeItem('lingchat-config-id')
    clearConfirmOpen.value = false
    notify('已清除全部本地数据', 'success')
  } catch (error) {
    notify(`清除失败：${error.message}`)
  }
}

async function removeConversation(id) {
  if (sending.value || !window.confirm('确定删除这个会话吗？删除后无法恢复。')) return
  try {
    await conversationStore.remove(id)
    if (selectedId.value === id) newChat()
    await loadConversations()
    notify('会话已删除', 'success')
  } catch (error) {
    notify(`删除失败：${error.message}`)
  }
}

function shortcut(event) {
  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    newChat()
  }
}

watch(selectedConfigId, (id) => {
  if (id) localStorage.setItem('lingchat-config-id', String(id))
})
watch(themeId, (id) => localStorage.setItem('lingchat-theme', id))
watch(sidebarCollapsed, (collapsed) => localStorage.setItem('lingchat-sidebar-collapsed', collapsed ? '1' : '0'))

onMounted(async () => {
  window.addEventListener('keydown', shortcut)
  requestPersistentStorage()
  if (!localStorage.getItem('lingchat-notice-ack')) noticeOpen.value = true
  await Promise.all([loadConfigs(), loadConversations()])
})

onUnmounted(() => {
  window.removeEventListener('keydown', shortcut)
  window.clearTimeout(toastTimer)
  if (abortController) abortController.abort()
})
</script>

<template>
  <div
    class="app-shell"
    :class="{ 'app-shell--sidebar-collapsed': sidebarCollapsed }"
  >
    <AppSidebar
      :conversations="summaries"
      :selected-id="selectedId"
      :open="sidebarOpen"
      @new-chat="newChat"
      @select="selectConversation"
      @remove="removeConversation"
      @open-settings="settingsOpen = true"
      @close="sidebarOpen = false"
      @collapse="sidebarCollapsed = true"
    />
    <div v-if="sidebarOpen" class="sidebar-overlay" @click="sidebarOpen = false"></div>
    <ChatView
      v-model:selected-model-id="selectedConfigId"
      :detail="current"
      :models="configs"
      :sending="sending"
      :loading="loadingConfigs || loadingConversation"
      :sidebar-collapsed="sidebarCollapsed"
      :themes="themePresets"
      :theme-id="themeId"
      @send="sendMessage"
      @stop="stopGeneration"
      @open-settings="settingsOpen = true"
      @open-notices="noticeOpen = true"
      @clear-data="clearConfirmOpen = true"
      @toggle-sidebar="toggleSidebar"
      @select-theme="themeId = $event"
    />
    <ModelSettings
      :open="settingsOpen"
      :models="configs"
      @close="settingsOpen = false"
      @changed="loadConfigs"
      @notify="notify"
    />
    <NoticeModal :open="noticeOpen" @close="closeNotices" />
    <ConfirmModal
      :open="clearConfirmOpen"
      @close="clearConfirmOpen = false"
      @confirm="clearAllData"
    />
    <Transition name="toast">
      <div v-if="toast" class="toast" :class="`toast--${toast.type}`" role="alert">
        <CheckCircle2 v-if="toast.type === 'success'" :size="19" />
        <AlertCircle v-else :size="19" />
        <span class="toast__body">
          {{ toast.message }}
          <small v-if="toast.hint">{{ toast.hint }}</small>
        </span>
        <button aria-label="关闭提示" @click="toast = null"><X :size="16" /></button>
      </div>
    </Transition>
  </div>
</template>
