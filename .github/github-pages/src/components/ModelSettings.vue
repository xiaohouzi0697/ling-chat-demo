<script setup>
import { onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { Check, KeyRound, Plus, Save, Trash2, X, Zap } from 'lucide-vue-next'
import { configStore, conversationStore } from '../storage'
import { testConfig } from '../llm'

const props = defineProps({
  open: { type: Boolean, default: false },
  models: { type: Array, default: () => [] },
})
const emit = defineEmits(['close', 'changed', 'notify'])

const saving = ref(false)
const testing = ref(false)
const deleting = ref(false)
const testPassed = ref(false)
const form = reactive({
  id: null,
  name: '',
  baseUrl: '',
  apiKey: '',
  modelName: '',
  systemPrompt: '',
  temperature: 0.7,
  maxTokens: 2048,
  limitTokens: false,
})

function fillForm(model) {
  form.id = model?.id ?? null
  form.name = model?.name ?? ''
  form.baseUrl = model?.baseUrl ?? ''
  form.apiKey = model?.apiKey ?? ''
  form.modelName = model?.modelName ?? ''
  form.systemPrompt = model?.systemPrompt ?? ''
  form.temperature = model?.temperature ?? 0.7
  form.limitTokens = model?.maxTokens != null
  form.maxTokens = model?.maxTokens ?? 2048
  testPassed.value = false
}

function payload() {
  return {
    id: form.id ?? undefined,
    name: form.name.trim(),
    baseUrl: form.baseUrl.trim(),
    apiKey: form.apiKey.trim(),
    modelName: form.modelName.trim(),
    systemPrompt: form.systemPrompt.trim() || null,
    temperature: form.temperature,
    maxTokens: form.limitTokens ? form.maxTokens : null,
  }
}

watch(() => props.open, (open) => { if (open) fillForm(props.models[0]) })

function validate(requireKey = false) {
  if (!form.name.trim() || !form.baseUrl.trim() || !form.modelName.trim()) {
    emit('notify', '请完整填写配置名称、接口地址和模型名称', 'error')
    return false
  }
  if (form.limitTokens && (!form.maxTokens || form.maxTokens < 1 || form.maxTokens > 32768)) {
    emit('notify', '最大 Token 需在 1 至 32768 之间', 'error')
    return false
  }
  if ((requireKey || !form.id) && !form.apiKey.trim()) {
    emit('notify', '请填写 API Key', 'error')
    return false
  }
  return true
}

async function save() {
  if (!validate()) return
  saving.value = true
  try {
    const id = await configStore.save(payload())
    form.id = form.id ?? id
    emit('changed')
    emit('notify', '模型配置已保存', 'success')
  } catch (error) {
    emit('notify', `保存失败：${error.message}`, 'error')
  } finally {
    saving.value = false
  }
}

async function testConnection() {
  if (!validate(true)) return
  testing.value = true
  testPassed.value = false
  try {
    const message = await testConfig(payload())
    testPassed.value = true
    emit('notify', message || '连接成功', 'success')
  } catch (error) {
    emit('notify', error.message, 'error')
  } finally {
    testing.value = false
  }
}

async function remove() {
  if (!form.id) return
  deleting.value = true
  try {
    // 与后端一致：已被历史会话使用的配置不允许删除，避免出现悬空引用
    const conversations = await conversationStore.list()
    const used = conversations.filter((conversation) => conversation.modelConfigId === form.id).length
    if (used > 0) {
      emit('notify', `该模型已用于 ${used} 个历史会话，不能删除`, 'error',
        '请先删除历史会话，或使用顶部的「清除本地数据」全部删除')
      return
    }
    if (!window.confirm('确定删除这个模型配置吗？')) return
    await configStore.remove(form.id)
    emit('changed')
    emit('notify', '模型配置已删除', 'success')
    fillForm()
  } catch (error) {
    emit('notify', `删除失败：${error.message}`, 'error')
  } finally {
    deleting.value = false
  }
}

function onKeydown(event) {
  if (event.key === 'Escape' && props.open) emit('close')
}
onMounted(() => window.addEventListener('keydown', onKeydown))
onUnmounted(() => window.removeEventListener('keydown', onKeydown))
</script>

<template>
  <Teleport to="body">
    <Transition name="fade">
      <div v-if="open" class="modal-backdrop" @mousedown.self="emit('close')">
        <section class="settings-modal" role="dialog" aria-modal="true" aria-label="模型配置">
          <header class="settings-modal__header">
            <div>
              <span>LOCAL MODEL PROVIDERS</span>
              <h2>模型配置</h2>
              <p>配置仅保存在本机浏览器，请求直接发送给模型服务</p>
            </div>
            <button class="icon-button" aria-label="关闭" @click="emit('close')"><X :size="21" /></button>
          </header>
          <div class="settings-modal__content">
            <aside class="model-list">
              <button class="model-list__add" @click="fillForm()"><Plus :size="16" /> 添加模型</button>
              <div v-if="!models.length" class="model-list__empty">添加你的第一个模型配置</div>
              <button
                v-for="model in models"
                :key="model.id"
                class="model-list__item"
                :class="{ active: form.id === model.id }"
                @click="fillForm(model)"
              >
                <span class="model-list__logo">{{ model.name.slice(0, 1).toUpperCase() }}</span>
                <span><strong>{{ model.name }}</strong><small>{{ model.modelName }}</small></span>
              </button>
            </aside>

            <form class="model-form" @submit.prevent="save">
              <div class="model-form__heading">
                <div><KeyRound :size="19" /><strong>{{ form.id ? '编辑配置' : '新建配置' }}</strong></div>
                <button v-if="form.id" type="button" class="danger-button" :disabled="deleting" @click="remove">
                  <Trash2 :size="15" /> {{ deleting ? '删除中' : '删除' }}
                </button>
              </div>
              <div class="form-grid">
                <label class="form-field form-field--full">
                  <span>配置名称</span>
                  <input v-model="form.name" placeholder="例如：我的 AI 模型" maxlength="100" />
                </label>
                <label class="form-field form-field--full">
                  <span>接口地址 <small>Base URL</small></span>
                  <input v-model="form.baseUrl" placeholder="例如：https://api.deepseek.com/v1" />
                  <small>需兼容 OpenAI Chat Completions 协议，且允许浏览器直连（CORS）</small>
                </label>
                <label class="form-field form-field--full">
                  <span>API Key</span>
                  <input v-model="form.apiKey" type="password" placeholder="例如：sk-xxxxxxxx" autocomplete="off" />
                  <small>密钥只保存在本机 IndexedDB，不会上传到任何服务器</small>
                </label>
                <label class="form-field form-field--full">
                  <span>模型名称 <small>Model</small></span>
                  <input v-model="form.modelName" placeholder="例如：deepseek-chat" />
                </label>
                <label class="form-field form-field--full">
                  <span>系统提示词 <small>System Prompt · 可选</small></span>
                  <textarea
                    v-model="form.systemPrompt"
                    rows="3"
                    maxlength="2000"
                    placeholder="留空则使用内置默认提示词"
                  ></textarea>
                  <small>定义该模型的角色、语气与回答规则，仅对本配置生效</small>
                </label>
                <label class="form-field">
                  <span>温度 <b>{{ form.temperature }}</b></span>
                  <input v-model.number="form.temperature" type="range" min="0" max="2" step="0.1" />
                  <small>越低越严谨，越高越发散</small>
                </label>
                <div class="form-field">
                  <div class="form-field__head">
                    <span>最大 Token</span>
                    <button
                      type="button"
                      class="switch"
                      :class="{ 'switch--on': form.limitTokens }"
                      role="switch"
                      :aria-checked="form.limitTokens"
                      aria-label="限制最大 Token"
                      @click="form.limitTokens = !form.limitTokens"
                    ><i></i></button>
                  </div>
                  <input v-if="form.limitTokens" v-model.number="form.maxTokens" type="number" min="1" max="32768" />
                  <div v-else class="token-unlimited">不限制 Token</div>
                  <small>{{ form.limitTokens ? '单次回复的最大长度' : '关闭时由模型服务决定输出长度' }}</small>
                </div>
              </div>
              <div class="model-form__tip">纯静态模式：所有配置与会话仅存于本机浏览器，清除浏览器数据会一并丢失，建议自行备份。</div>
              <div class="model-form__actions">
                <button type="button" class="secondary-button" :disabled="testing" @click="testConnection">
                  <Check v-if="testPassed" :size="16" /><Zap v-else :size="16" />
                  {{ testing ? '正在测试…' : testPassed ? '连接正常' : '测试连接' }}
                </button>
                <button type="submit" class="primary-button" :disabled="saving">
                  <Save :size="16" /> {{ saving ? '保存中…' : '保存配置' }}
                </button>
              </div>
            </form>
          </div>
        </section>
      </div>
    </Transition>
  </Teleport>
</template>
