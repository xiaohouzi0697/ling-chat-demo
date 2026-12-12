<script setup>
import { computed, onMounted, onUnmounted, ref, watch, watchEffect } from 'vue'
import { AlertCircle, CheckCircle2, X } from 'lucide-vue-next'
import AppSidebar from './components/AppSidebar.vue'
import ChatView from './components/ChatView.vue'
import ModelSettings from './components/ModelSettings.vue'
import { conversationApi, modelApi } from './api'

const themePresets = [
  { id: 'lime', name: '青柠', accent: '#c3f284', hover: '#d6f8a6', soft: '#ebf6de', ink: '#355b3e' },
  { id: 'ocean', name: '海蓝', accent: '#a9cdf7', hover: '#bfdcff', soft: '#e9f2fc', ink: '#315b7b' },
  { id: 'violet', name: '紫罗兰', accent: '#d5bef7', hover: '#e3d1ff', soft: '#f1eafb', ink: '#5b427d' },
  { id: 'peach', name: '暖橙', accent: '#ffc69a', hover: '#ffd7b6', soft: '#fff0e3', ink: '#7a4d2f' },
  { id: 'rose', name: '玫瑰', accent: '#f6b8c8', hover: '#ffcbdb', soft: '#fceaf0', ink: '#7a3f52' },
]
const savedTheme = localStorage.getItem('lingchat-theme')
const themeId = ref(themePresets.some((item) => item.id === savedTheme) ? savedTheme : 'lime')
const activeTheme = computed(() => themePresets.find((item) => item.id === themeId.value) || themePresets[0])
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

const models = ref([])
const conversations = ref([])
const selectedId = ref(null)
const selectedModelId = ref(null)
const current = ref(null)
const initialLoading = ref(true)
const loadingConversation = ref(false)
const sending = ref(false)
const settingsOpen = ref(false)
const sidebarOpen = ref(false)
const sidebarCollapsed = ref(localStorage.getItem('lingchat-sidebar-collapsed') === '1')
const toast = ref(null)
let toastTimer
let streamController = null

function stopGeneration() {
  if (streamController) streamController.abort()
}

function notify(message, type = 'error') {
  window.clearTimeout(toastTimer)
  toast.value = { message, type }
  toastTimer = window.setTimeout(() => { toast.value = null }, 4000)
}

async function loadModels() {
  models.value = await modelApi.list()
  const stored = Number(localStorage.getItem('lingchat-model-id'))
  const valid = models.value.some((item) => item.id === selectedModelId.value)
    || models.value.some((item) => item.id === stored)
  if (!valid) selectedModelId.value = models.value[0]?.id ?? null
  else if (!models.value.some((item) => item.id === selectedModelId.value)) selectedModelId.value = stored
}

async function loadConversations() {
  conversations.value = await conversationApi.list()
}

async function selectConversation(id) {
  if (sending.value || selectedId.value === id) {
    sidebarOpen.value = false
    return
  }
  selectedId.value = id
  loadingConversation.value = true
  sidebarOpen.value = false
  try {
    current.value = await conversationApi.get(id)
  } catch (error) {
    selectedId.value = null
    current.value = null
    notify(error.message)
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

function updateConversationSummary(summary) {
  conversations.value = [summary, ...conversations.value.filter((item) => item.id !== summary.id)]
}

async function sendMessage(content) {
  if (sending.value) return
  if (!current.value && !selectedModelId.value) {
    settingsOpen.value = true
    notify('请先添加并选择一个模型配置')
    return
  }
  sending.value = true
  let temporaryUserId = null
  let temporaryAssistantId = null
  let started = false
  let createdConversation = false
  let streamedContent = ''
  let pendingContent = ''
  let renderFrame = null
  try {
    if (!current.value) {
      current.value = await conversationApi.create(selectedModelId.value)
      selectedId.value = current.value.id
      createdConversation = true
    }
    const conversationId = current.value.id
    temporaryUserId = -Date.now()
    temporaryAssistantId = temporaryUserId - 1
    current.value.messages.push({ id: temporaryUserId, role: 'user', content, createdAt: new Date().toISOString() })
    streamController = new AbortController()

    await conversationApi.stream(conversationId, content, {
      onStart(result) {
        started = true
        const pending = current.value.messages.find((item) => item.id === temporaryUserId)
        if (pending) Object.assign(pending, result.userMessage)
        current.value.title = result.conversation.title
        current.value.updatedAt = result.conversation.updatedAt
        updateConversationSummary(result.conversation)
      },
      onDelta(chunk) {
        pendingContent += chunk
        let assistant = current.value.messages.find((item) => item.id === temporaryAssistantId)
        if (!assistant) {
          assistant = {
            id: temporaryAssistantId,
            role: 'assistant',
            content: '',
            createdAt: new Date().toISOString(),
          }
          current.value.messages.push(assistant)
        }
        if (renderFrame !== null) return
        renderFrame = window.requestAnimationFrame(() => {
          renderFrame = null
          streamedContent += pendingContent
          pendingContent = ''
          const target = current.value.messages.find((item) => item.id === temporaryAssistantId)
          if (target) target.content = streamedContent
        })
      },
      onDone(result) {
        if (renderFrame !== null) {
          window.cancelAnimationFrame(renderFrame)
          renderFrame = null
        }
        pendingContent = ''
        const index = current.value.messages.findIndex((item) => item.id === temporaryAssistantId)
        if (index >= 0) current.value.messages.splice(index, 1, result.assistantMessage)
        else current.value.messages.push(result.assistantMessage)
        current.value.title = result.conversation.title
        current.value.updatedAt = result.conversation.updatedAt
        updateConversationSummary(result.conversation)
      },
    }, streamController.signal)
    if (renderFrame !== null) window.cancelAnimationFrame(renderFrame)
  } catch (error) {
    if (renderFrame !== null) {
      window.cancelAnimationFrame(renderFrame)
      renderFrame = null
    }
    if (streamController?.signal.aborted) {
      if (started && current.value) {
        streamedContent += pendingContent
        pendingContent = ''
        let assistant = current.value.messages.find((item) => item.id === temporaryAssistantId)
        if (!assistant) {
          assistant = {
            id: temporaryAssistantId,
            role: 'assistant',
            content: streamedContent,
            createdAt: new Date().toISOString(),
          }
          current.value.messages.push(assistant)
        } else {
          assistant.content = streamedContent
        }
        assistant.stopped = true
        current.value.updatedAt = new Date().toISOString()
      } else {
        if (current.value) {
          const pendingIds = [temporaryAssistantId, temporaryUserId]
          current.value.messages = current.value.messages.filter((item) => !pendingIds.includes(item.id))
        }
        if (createdConversation && current.value) {
          await conversationApi.remove(current.value.id).catch(() => {})
          current.value = null
          selectedId.value = null
        }
        if (createdConversation) await loadConversations().catch(() => {})
      }
      return
    }
    if (current.value && temporaryAssistantId) {
      const pendingIds = [temporaryAssistantId]
      if (!started) pendingIds.push(temporaryUserId)
      current.value.messages = current.value.messages.filter((item) => !pendingIds.includes(item.id))
    }
    if (createdConversation && !started && current.value) {
      await conversationApi.remove(current.value.id).catch(() => {})
      current.value = null
      selectedId.value = null
    }
    if (createdConversation) await loadConversations().catch(() => {})
    notify(error.message)
  } finally {
    streamController = null
    sending.value = false
    if (!started && current.value && !current.value.messages.length && createdConversation) {
      selectedId.value = null
      current.value = null
    }
  }
}

async function removeConversation(id) {
  if (sending.value || !window.confirm('确定删除这个会话吗？删除后无法恢复。')) return
  try {
    await conversationApi.remove(id)
    conversations.value = conversations.value.filter((item) => item.id !== id)
    if (selectedId.value === id) newChat()
    notify('会话已删除', 'success')
  } catch (error) {
    notify(error.message)
  }
}

async function onModelsChanged() {
  try {
    await loadModels()
  } catch (error) {
    notify(error.message)
  }
}

function shortcut(event) {
  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    newChat()
  }
}

watch(selectedModelId, (id) => { if (id) localStorage.setItem('lingchat-model-id', String(id)) })
watch(themeId, (id) => localStorage.setItem('lingchat-theme', id))
watch(sidebarCollapsed, (collapsed) => localStorage.setItem('lingchat-sidebar-collapsed', collapsed ? '1' : '0'))
onMounted(async () => {
  window.addEventListener('keydown', shortcut)
  try {
    await Promise.all([loadModels(), loadConversations()])
  } catch (error) {
    notify(error.message)
  } finally {
    initialLoading.value = false
  }
})
onUnmounted(() => {
  window.removeEventListener('keydown', shortcut)
  window.clearTimeout(toastTimer)
})
</script>

<template>
  <div
    class="app-shell"
    :class="{ 'app-shell--sidebar-collapsed': sidebarCollapsed }"
  >
    <AppSidebar
      :conversations="conversations"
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
      v-model:selected-model-id="selectedModelId"
      :detail="current"
      :models="models"
      :sending="sending"
      :loading="loadingConversation || initialLoading"
      :sidebar-collapsed="sidebarCollapsed"
      :themes="themePresets"
      :theme-id="themeId"
      @send="sendMessage"
      @stop="stopGeneration"
      @open-settings="settingsOpen = true"
      @toggle-sidebar="toggleSidebar"
      @select-theme="themeId = $event"
    />
    <ModelSettings
      :open="settingsOpen"
      :models="models"
      @close="settingsOpen = false"
      @changed="onModelsChanged"
      @notify="notify"
    />
    <Transition name="toast">
      <div v-if="toast" class="toast" :class="`toast--${toast.type}`" role="alert">
        <CheckCircle2 v-if="toast.type === 'success'" :size="19" />
        <AlertCircle v-else :size="19" />
        <span>{{ toast.message }}</span>
        <button aria-label="关闭提示" @click="toast = null"><X :size="16" /></button>
      </div>
    </Transition>
  </div>
</template>
