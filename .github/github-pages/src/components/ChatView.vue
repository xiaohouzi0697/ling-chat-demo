<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ArrowDown, ArrowUp, Check, ChevronDown, Copy, Info, PanelLeftClose, PanelLeftOpen, Palette, Settings2, Sparkles, Square, Trash2, User } from 'lucide-vue-next'
import { marked } from 'marked'
import DOMPurify from 'dompurify'
import hljs from 'highlight.js/lib/core'
import bash from 'highlight.js/lib/languages/bash'
import cpp from 'highlight.js/lib/languages/cpp'
import csharp from 'highlight.js/lib/languages/csharp'
import css from 'highlight.js/lib/languages/css'
import go from 'highlight.js/lib/languages/go'
import java from 'highlight.js/lib/languages/java'
import javascript from 'highlight.js/lib/languages/javascript'
import json from 'highlight.js/lib/languages/json'
import python from 'highlight.js/lib/languages/python'
import sql from 'highlight.js/lib/languages/sql'
import typescript from 'highlight.js/lib/languages/typescript'
import xml from 'highlight.js/lib/languages/xml'
import yaml from 'highlight.js/lib/languages/yaml'

hljs.registerLanguage('bash', bash)
hljs.registerLanguage('cpp', cpp)
hljs.registerLanguage('csharp', csharp)
hljs.registerLanguage('css', css)
hljs.registerLanguage('go', go)
hljs.registerLanguage('java', java)
hljs.registerLanguage('javascript', javascript)
hljs.registerLanguage('json', json)
hljs.registerLanguage('python', python)
hljs.registerLanguage('sql', sql)
hljs.registerLanguage('typescript', typescript)
hljs.registerLanguage('xml', xml)
hljs.registerLanguage('yaml', yaml)

const languageAliases = {
  js: 'javascript',
  jsx: 'javascript',
  ts: 'typescript',
  tsx: 'typescript',
  html: 'xml',
  htm: 'xml',
  vue: 'xml',
  svg: 'xml',
  sh: 'bash',
  shell: 'bash',
  zsh: 'bash',
  py: 'python',
  yml: 'yaml',
  'c++': 'cpp',
  cs: 'csharp',
  'c#': 'csharp',
}

const languageLabels = {
  javascript: 'JavaScript',
  typescript: 'TypeScript',
  java: 'Java',
  python: 'Python',
  bash: 'Shell',
  json: 'JSON',
  xml: 'HTML / XML',
  css: 'CSS',
  sql: 'SQL',
  yaml: 'YAML',
  go: 'Go',
  cpp: 'C++',
  csharp: 'C#',
  js: 'JavaScript',
  jsx: 'JSX',
  ts: 'TypeScript',
  tsx: 'TSX',
  html: 'HTML',
  vue: 'Vue',
  svg: 'SVG',
  sh: 'Shell',
  py: 'Python',
  yml: 'YAML',
  cs: 'C#',
}

const props = defineProps({
  detail: { type: Object, default: null },
  models: { type: Array, default: () => [] },
  selectedModelId: { type: Number, default: null },
  sending: { type: Boolean, default: false },
  loading: { type: Boolean, default: false },
  sidebarCollapsed: { type: Boolean, default: false },
  themes: { type: Array, default: () => [] },
  themeId: { type: String, default: 'lime' },
})

const emit = defineEmits(['update:selectedModelId', 'send', 'stop', 'openSettings', 'openNotices', 'clearData', 'toggleSidebar', 'selectTheme'])

const input = ref('')
const textarea = ref()
const messageList = ref()
const themeControl = ref()
const modelControl = ref()
const copiedId = ref(null)
const stickToBottom = ref(true)
const themeMenuOpen = ref(false)
const modelMenuOpen = ref(false)
const questionMapOpen = ref(false)
const activeQuestionId = ref(null)
const markdownCache = new WeakMap()
const questionElements = new Map()
let scrollFrame = null
let activeQuestionFrame = null
let pinFrame = null
let lastScrollTop = 0
const messages = computed(() => props.detail?.messages ?? [])
const activeModel = computed(() => props.detail?.modelName || props.models.find((item) => item.id === props.selectedModelId)?.name)
const canSend = computed(() => input.value.trim().length > 0 && !props.sending && !props.loading)
const showWaiting = computed(() => {
  const last = messages.value[messages.value.length - 1]
  return props.sending && (!last || last.role !== 'assistant')
})
const currentTheme = computed(() => props.themes.find((theme) => theme.id === props.themeId))
const questions = computed(() => messages.value.filter((message) => message.role === 'user'))

marked.setOptions({ gfm: true, breaks: true })

function escapeHtml(value) {
  const entities = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }
  return value.replace(/[&<>"']/g, (character) => entities[character])
}

marked.use({
  renderer: {
    code({ text, lang }) {
      const rawLanguage = (lang || '').trim().split(/\s+/)[0].toLowerCase()
      const language = languageAliases[rawLanguage] || rawLanguage
      const definition = language ? hljs.getLanguage(language) : null
      const highlighted = definition
        ? hljs.highlight(text, { language, ignoreIllegals: true }).value
        : escapeHtml(text)
      const label = languageLabels[rawLanguage] || definition?.name || rawLanguage.toUpperCase() || 'CODE'
      return `<div class="code-block">
        <div class="code-block__header">
          <span class="code-block__lang">${escapeHtml(label)}</span>
          <button type="button" class="code-block__copy" title="复制代码">复制</button>
        </div>
        <pre><code class="hljs">${highlighted}</code></pre>
      </div>\n`
    },
  },
})

function normalizeMarkdown(content) {
  return (content || '').replace(/([^\s#])#{3,}(?=\s*(?:\r?\n|$))/g, '$1')
}

function renderMarkdown(content) {
  return DOMPurify.sanitize(marked.parse(normalizeMarkdown(content), { async: false }))
}

function renderMessageMarkdown(message) {
  const cached = markdownCache.get(message)
  if (cached?.content === message.content) return cached.html
  const html = renderMarkdown(message.content)
  markdownCache.set(message, { content: message.content, html })
  return html
}

async function handleMarkdownClick(event) {
  const button = event.target?.closest?.('.code-block__copy')
  if (!button) return
  const code = button.closest('.code-block')?.querySelector('code')?.textContent || ''
  try {
    await navigator.clipboard.writeText(code)
    button.textContent = '已复制'
    button.classList.add('is-copied')
    window.setTimeout(() => {
      button.textContent = '复制'
      button.classList.remove('is-copied')
    }, 1600)
  } catch {
    button.textContent = '复制失败'
    window.setTimeout(() => { button.textContent = '复制' }, 1600)
  }
}

function isStreamingMessage(message, index) {
  return props.sending && index === messages.value.length - 1 && message.role === 'assistant'
}

function isNearBottom(element) {
  return element.scrollHeight - element.scrollTop - element.clientHeight < 96
}

function scheduleScroll(force = false) {
  if (force) stickToBottom.value = true
  if (!stickToBottom.value || scrollFrame !== null) return
  scrollFrame = window.requestAnimationFrame(() => {
    scrollFrame = null
    const element = messageList.value
    if (element && stickToBottom.value) element.scrollTop = element.scrollHeight
  })
}

function setMessageElement(id, element) {
  if (element) questionElements.set(id, element)
  else questionElements.delete(id)
}

function updateActiveQuestion() {
  const container = messageList.value
  if (!container || !questions.value.length) return
  const topBoundary = container.getBoundingClientRect().top + 28
  let activeId = questions.value[0].id
  for (const question of questions.value) {
    const element = questionElements.get(question.id)
    if (element && element.getBoundingClientRect().top <= topBoundary) activeId = question.id
  }
  activeQuestionId.value = activeId
}

function scheduleActiveQuestionUpdate() {
  if (activeQuestionFrame !== null) return
  activeQuestionFrame = window.requestAnimationFrame(() => {
    activeQuestionFrame = null
    updateActiveQuestion()
  })
}

function handleMessageScroll() {
  const element = messageList.value
  if (!element) return
  const top = element.scrollTop
  if (top < lastScrollTop - 2) {
    // 只有用户主动向上滚动（滚轮、拖拽滚动条、键盘）才停止跟随
    if (!isNearBottom(element)) stickToBottom.value = false
  } else if (isNearBottom(element)) {
    stickToBottom.value = true
  }
  lastScrollTop = top
  scheduleActiveQuestionUpdate()
}

function stopPin() {
  if (pinFrame !== null) {
    window.cancelAnimationFrame(pinFrame)
    pinFrame = null
  }
}

function startPin() {
  if (pinFrame !== null) return
  const step = () => {
    pinFrame = null
    const element = messageList.value
    if (!element || !props.sending || !stickToBottom.value) return
    element.scrollTop = element.scrollHeight
    pinFrame = window.requestAnimationFrame(step)
  }
  pinFrame = window.requestAnimationFrame(step)
}

watch([() => props.sending, stickToBottom], ([sending, stick]) => {
  if (sending && stick) startPin()
  else if (!sending) stopPin()
}, { flush: 'post' })

function scrollToBottom() {
  const element = messageList.value
  if (!element) return
  stickToBottom.value = true
  element.scrollTo({ top: element.scrollHeight, behavior: props.sending ? 'auto' : 'smooth' })
}

function jumpToQuestion(question) {
  const container = messageList.value
  const target = questionElements.get(question.id)
  if (!container || !target) return
  stickToBottom.value = false
  const offset = target.getBoundingClientRect().top - container.getBoundingClientRect().top
  container.scrollTop += offset - 18
  activeQuestionId.value = question.id
  questionMapOpen.value = false
}

function formatQuestion(content) {
  return (content || '').replace(/[`*_>#]/g, ' ').replace(/\s+/g, ' ').trim() || '新的问题'
}

function toggleThemeMenu() {
  themeMenuOpen.value = !themeMenuOpen.value
  if (themeMenuOpen.value) modelMenuOpen.value = false
}

function selectTheme(id) {
  emit('selectTheme', id)
  themeMenuOpen.value = false
}

const currentModelId = computed(() => props.detail?.modelConfigId ?? props.selectedModelId)
const currentModelLabel = computed(() => {
  if (props.detail?.modelName) return props.detail.modelName
  return props.models.find((item) => item.id === props.selectedModelId)?.name || '请先配置模型'
})

function toggleModelMenu() {
  if (props.detail || props.sending) return
  if (!props.models.length) {
    emit('openSettings')
    return
  }
  modelMenuOpen.value = !modelMenuOpen.value
  if (modelMenuOpen.value) themeMenuOpen.value = false
}

function chooseModel(id) {
  emit('update:selectedModelId', id)
  modelMenuOpen.value = false
}

function closeMenus(event) {
  if (themeMenuOpen.value && !themeControl.value?.contains(event.target)) {
    themeMenuOpen.value = false
  }
  if (modelMenuOpen.value && !modelControl.value?.contains(event.target)) {
    modelMenuOpen.value = false
  }
}

watch(() => props.detail?.id, () => {
  stopPin()
  stickToBottom.value = true
  lastScrollTop = 0
  questionElements.clear()
  activeQuestionId.value = null
  questionMapOpen.value = false
  scheduleScroll(true)
  scheduleActiveQuestionUpdate()
}, { flush: 'post' })

watch(() => messages.value.length, () => {
  scheduleScroll(true)
  scheduleActiveQuestionUpdate()
}, { flush: 'post' })

watch(() => messages.value[messages.value.length - 1]?.content, () => {
  scheduleScroll()
}, { flush: 'post' })

onMounted(() => document.addEventListener('click', closeMenus))
onBeforeUnmount(() => {
  document.removeEventListener('click', closeMenus)
  if (scrollFrame !== null) window.cancelAnimationFrame(scrollFrame)
  if (activeQuestionFrame !== null) window.cancelAnimationFrame(activeQuestionFrame)
  stopPin()
})

function resizeTextarea() {
  if (!textarea.value) return
  textarea.value.style.height = 'auto'
  textarea.value.style.height = `${Math.min(textarea.value.scrollHeight, 180)}px`
}

function submit() {
  if (!canSend.value) return
  emit('send', input.value.trim())
  input.value = ''
  nextTick(() => {
    if (textarea.value) textarea.value.style.height = 'auto'
  })
}

function onEnter(event) {
  if (event.shiftKey || event.isComposing) return
  event.preventDefault()
  submit()
}

async function copyMessage(id, content) {
  await navigator.clipboard.writeText(content)
  copiedId.value = id
  window.setTimeout(() => { if (copiedId.value === id) copiedId.value = null }, 1600)
}

function formatTime(value) {
  return new Date(value).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
}

function formatTokens(value) {
  return Number(value).toLocaleString('zh-CN')
}

function formatDuration(value) {
  if (value < 1000) return `${value} ms`
  return `${(value / 1000).toFixed(value < 10000 ? 1 : 0)} s`
}
</script>

<template>
  <main class="chat-panel">
    <header class="chat-header">
      <button
        class="icon-button sidebar-toggle"
        :aria-label="sidebarCollapsed ? '展开侧栏' : '收起侧栏'"
        :title="sidebarCollapsed ? '展开侧栏' : '收起侧栏'"
        @click="emit('toggleSidebar')"
      >
        <PanelLeftOpen v-if="sidebarCollapsed" :size="20" />
        <PanelLeftClose v-else :size="20" />
      </button>
      <div class="chat-header__title">
        <h1>{{ detail?.title || '新会话' }}</h1>
        <span><i></i>{{ activeModel ? '模型已就绪' : '等待配置模型' }}</span>
      </div>
      <div class="model-picker">
        <button class="icon-button" title="清除本地数据" aria-label="清除本地数据" @click="emit('clearData')">
          <Trash2 :size="18" />
        </button>
        <button class="icon-button" title="使用须知" aria-label="使用须知" @click="emit('openNotices')">
          <Info :size="18" />
        </button>
        <div ref="modelControl" class="model-select">
          <button
            type="button"
            class="model-select__trigger"
            :class="{
              'model-select__trigger--open': modelMenuOpen,
              'model-select__trigger--disabled': !!detail || sending,
              'model-select__trigger--empty': !models.length,
            }"
            :disabled="!!detail || sending"
            aria-label="选择模型"
            aria-haspopup="listbox"
            :aria-expanded="modelMenuOpen"
            @click="toggleModelMenu"
          >
            <span>{{ currentModelLabel }}</span>
            <ChevronDown :size="14" />
          </button>
          <Transition name="popover">
            <div v-if="modelMenuOpen" class="model-select__menu" role="listbox" aria-label="选择模型">
              <div v-if="!models.length" class="model-select__empty">
                <p>还没有模型配置</p>
                <button type="button" class="model-select__empty-action" @click="emit('openSettings'); modelMenuOpen = false">
                  去添加模型
                </button>
              </div>
              <button
                v-for="model in models"
                :key="model.id"
                type="button"
                class="model-select__option"
                :class="{ active: model.id === currentModelId }"
                role="option"
                :aria-selected="model.id === currentModelId"
                @click="chooseModel(model.id)"
              >
                <span class="model-select__name">{{ model.name }}</span>
                <span class="model-select__model">{{ model.modelName }}</span>
                <Check v-if="model.id === currentModelId" :size="14" />
              </button>
            </div>
          </Transition>
        </div>
        <div ref="themeControl" class="theme-control">
          <button class="icon-button theme-trigger" title="主题颜色" aria-label="主题颜色" @click="toggleThemeMenu">
            <Palette :size="18" />
            <i :style="{ background: currentTheme?.accent }"></i>
          </button>
          <Transition name="popover">
            <div v-if="themeMenuOpen" class="theme-popover" @click.stop>
              <div class="theme-popover__head">
                <strong>主题颜色</strong>
                <span>选择界面强调色</span>
              </div>
              <button
                v-for="theme in themes"
                :key="theme.id"
                class="theme-option"
                :class="{ active: theme.id === themeId }"
                @click="selectTheme(theme.id)"
              >
                <span class="theme-option__swatch" :style="{ background: theme.accent }">
                  <Check v-if="theme.id === themeId" :size="12" />
                </span>
                <span>{{ theme.name }}</span>
                <span v-if="theme.id === themeId" class="theme-option__active">当前</span>
              </button>
            </div>
          </Transition>
        </div>
        <button class="icon-button" title="模型配置" @click="emit('openSettings')"><Settings2 :size="19" /></button>
      </div>
    </header>

    <div ref="messageList" class="message-scroll" @scroll.passive="handleMessageScroll">
      <div v-if="loading" class="chat-loading"><span></span><span></span><span></span></div>
      <div v-else-if="!messages.length && !sending" class="welcome">
        <div class="welcome__symbol"><Sparkles :size="30" /></div>
        <p class="welcome__eyebrow">YOUR AI ASSISTANT</p>
        <h2>今天想探索什么？</h2>
        <p class="welcome__description">从一个问题开始，让想法逐渐清晰。</p>
        <div class="suggestions">
          <button @click="emit('send', '帮我制定一份高效学习 Vue 3 的计划')">
            <span>学习与成长</span><strong>制定一份 Vue 3 学习计划</strong><ArrowUp :size="17" />
          </button>
          <button @click="emit('send', '请解释 LangChain4j 的核心概念，并给出示例')">
            <span>技术与开发</span><strong>了解 LangChain4j 核心概念</strong><ArrowUp :size="17" />
          </button>
          <button @click="emit('send', '帮我把一段产品想法整理成清晰的需求文档')">
            <span>创意与写作</span><strong>将产品想法整理成需求文档</strong><ArrowUp :size="17" />
          </button>
        </div>
      </div>

      <div v-else class="messages">
        <article
          v-for="(message, index) in messages"
          :key="message.id"
          :ref="(element) => setMessageElement(message.id, element)"
          class="message"
          :class="[`message--${message.role}`, { 'message--streaming': isStreamingMessage(message, index) }]"
        >
          <div class="message__avatar">
            <User v-if="message.role === 'user'" :size="17" />
            <Sparkles v-else :size="17" />
          </div>
          <div class="message__body">
            <div class="message__meta">
              <strong>{{ message.role === 'user' ? '你' : activeModel || 'AI 助手' }}</strong>
              <time>{{ formatTime(message.createdAt) }}</time>
              <span v-if="isStreamingMessage(message, index)">正在生成</span>
            </div>
            <div v-if="message.role === 'user'" class="message__text user-text">{{ message.content }}</div>
            <div
              v-else
              class="message__text markdown-body"
              :class="{ 'is-streaming': isStreamingMessage(message, index) }"
              @click="handleMarkdownClick"
              v-html="renderMessageMarkdown(message)"
            ></div>
            <div v-if="message.role === 'assistant' && message.stopped" class="message__stopped">
              <i></i>已停止生成
            </div>
            <div class="message__footer">
              <button class="copy-button" @click="copyMessage(message.id, message.content)">
                <Check v-if="copiedId === message.id" :size="14" />
                <Copy v-else :size="14" />
                {{ copiedId === message.id ? '已复制' : '复制' }}
              </button>
              <div
                v-if="message.role === 'assistant' && (message.inputTokens != null || message.outputTokens != null || message.durationMs != null)"
                class="message__usage"
              >
                <span v-if="message.inputTokens != null">输入 <b>{{ formatTokens(message.inputTokens) }}</b> tokens</span>
                <span v-if="message.outputTokens != null">输出 <b>{{ formatTokens(message.outputTokens) }}</b> tokens</span>
                <span v-if="message.durationMs != null">耗时 <b>{{ formatDuration(message.durationMs) }}</b></span>
              </div>
            </div>
          </div>
        </article>
        <article v-if="showWaiting" class="message message--assistant">
          <div class="message__avatar"><Sparkles :size="17" /></div>
          <div class="message__body">
            <div class="message__meta"><strong>{{ activeModel || 'AI 助手' }}</strong><span>正在思考</span></div>
            <div class="typing"><i></i><i></i><i></i></div>
          </div>
        </article>
      </div>
    </div>

    <Transition name="fade">
      <button
        v-if="messages.length && !stickToBottom"
        class="scroll-bottom"
        :class="{ 'is-streaming': sending }"
        title="回到底部"
        aria-label="回到底部"
        @click="scrollToBottom"
      >
        <ArrowDown :size="16" />
      </button>
    </Transition>

    <nav
      v-if="questions.length > 1"
      class="question-map"
      aria-label="对话定位"
      @mouseenter="questionMapOpen = true"
      @mouseleave="questionMapOpen = false"
    >
      <div class="question-map__rail">
        <button
          v-for="question in questions"
          :key="question.id"
          class="question-map__marker"
          :class="{ active: question.id === activeQuestionId }"
          :aria-label="formatQuestion(question.content).slice(0, 30)"
          @focus="questionMapOpen = true"
          @click="jumpToQuestion(question)"
        ><span></span></button>
      </div>
      <Transition name="popover">
        <div v-if="questionMapOpen" class="question-map__panel">
          <div class="question-map__title">
            <span>对话定位</span>
            <small>{{ questions.length }} 个问题</small>
          </div>
          <button
            v-for="question in questions"
            :key="question.id"
            class="question-map__item"
            :class="{ active: question.id === activeQuestionId }"
            @click="jumpToQuestion(question)"
          >
            <span>{{ formatQuestion(question.content) }}</span>
            <i></i>
          </button>
        </div>
      </Transition>
    </nav>

    <footer class="composer-area">
      <div class="composer" :class="{ 'composer--disabled': sending }">
        <textarea
          ref="textarea"
          v-model="input"
          rows="1"
          maxlength="20000"
          placeholder="输入你的问题，Enter 发送，Shift + Enter 换行"
          @input="resizeTextarea"
          @keydown.enter="onEnter"
        ></textarea>
        <div class="composer__bottom">
          <span>{{ activeModel || '请先在右上角配置模型' }}</span>
          <button v-if="sending" class="send-button send-button--stop" title="停止生成" aria-label="停止生成" @click="emit('stop')">
            <Square :size="13" fill="currentColor" />
          </button>
          <button v-else class="send-button" :disabled="!canSend" aria-label="发送消息" @click="submit"><ArrowUp :size="19" /></button>
        </div>
      </div>
      <p>内容由 AI 生成，请核对重要信息</p>
    </footer>
  </main>
</template>
