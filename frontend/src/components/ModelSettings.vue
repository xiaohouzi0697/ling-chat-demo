<script setup>
import { onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { Check, KeyRound, Plus, Save, Trash2, X, Zap } from 'lucide-vue-next'
import { modelApi } from '../api'

const props = defineProps({
  open: { type: Boolean, default: false },
  models: { type: Array, default: () => [] },
})
const emit = defineEmits(['close', 'changed', 'notify'])

const selectedId = ref(null)
const saving = ref(false)
const testing = ref(false)
const deleting = ref(false)
const testPassed = ref(false)
const form = reactive({
  name: '', baseUrl: '', apiKey: '', modelName: '', temperature: 0.7, maxTokens: 2048, limitTokens: false,
  systemPrompt: '',
})

function fillForm(model) {
  selectedId.value = model?.id ?? null
  form.name = model?.name ?? ''
  form.baseUrl = model?.baseUrl ?? ''
  form.modelName = model?.modelName ?? ''
  form.systemPrompt = model?.systemPrompt ?? ''
  form.temperature = model?.temperature ?? 0.7
  form.limitTokens = model?.maxTokens != null
  form.maxTokens = model?.maxTokens ?? 2048
  form.apiKey = ''
  testPassed.value = false
}

function payload() {
  return {
    name: form.name,
    baseUrl: form.baseUrl,
    apiKey: form.apiKey,
    modelName: form.modelName,
    temperature: form.temperature,
    maxTokens: form.limitTokens ? form.maxTokens : null,
    systemPrompt: form.systemPrompt.trim() || null,
  }
}

watch(() => props.open, (open) => { if (open) fillForm(props.models[0]) })

function validate() {
  if (!form.name.trim() || !form.baseUrl.trim() || !form.modelName.trim()) {
    emit('notify', '请完整填写配置名称、接口地址和模型名称', 'error')
    return false
  }
  if (form.limitTokens && (!form.maxTokens || form.maxTokens < 1 || form.maxTokens > 32768)) {
    emit('notify', '最大 Token 需在 1 至 32768 之间', 'error')
    return false
  }
  // 编辑已有配置时允许留空：后端会沿用数据库中保存的密钥
  if (!selectedId.value && !form.apiKey.trim()) {
    emit('notify', '请填写 API Key', 'error')
    return false
  }
  return true
}

async function save() {
  if (!validate()) return
  saving.value = true
  try {
    const saved = selectedId.value
      ? await modelApi.update(selectedId.value, payload())
      : await modelApi.create(payload())
    selectedId.value = saved.id
    form.apiKey = ''
    emit('changed', selectedId.value ? '模型配置已保存' : '模型配置已创建')
    emit('notify', '模型配置已保存', 'success')
  } catch (error) {
    emit('notify', error.message, 'error')
  } finally {
    saving.value = false
  }
}

async function testConnection() {
  if (!validate()) return
  testing.value = true
  testPassed.value = false
  try {
    // 编辑态且未重新输入密钥时，走后端已保存的配置进行测试
    const useSavedKey = selectedId.value && !form.apiKey.trim()
    const result = useSavedKey
      ? await modelApi.testSaved(selectedId.value, payload())
      : await modelApi.test(payload())
    testPassed.value = true
    emit('notify', result.message || '连接成功', 'success')
  } catch (error) {
    emit('notify', error.message, 'error')
  } finally {
    testing.value = false
  }
}

async function remove() {
  if (!selectedId.value || !window.confirm('确定删除这个模型配置吗？')) return
  deleting.value = true
  try {
    await modelApi.remove(selectedId.value)
    selectedId.value = null
    emit('changed', '模型配置已删除')
    emit('notify', '模型配置已删除', 'success')
    fillForm()
  } catch (error) {
    emit('notify', error.message, 'error')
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
            <div><span>MODEL PROVIDERS</span><h2>模型配置</h2><p>接入任意 OpenAI 兼容的大模型服务</p></div>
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
                :class="{ active: selectedId === model.id }"
                @click="fillForm(model)"
              >
                <span class="model-list__logo">{{ model.name.slice(0, 1).toUpperCase() }}</span>
                <span><strong>{{ model.name }}</strong><small>{{ model.modelName }}</small></span>
              </button>
            </aside>

            <form class="model-form" @submit.prevent="save">
              <div class="model-form__heading">
                <div><KeyRound :size="19" /><strong>{{ selectedId ? '编辑配置' : '新建配置' }}</strong></div>
                <button v-if="selectedId" type="button" class="danger-button" :disabled="deleting" @click="remove">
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
                  <input v-model="form.baseUrl" placeholder="例如：https://your-api-host/v1" />
                  <small>需兼容 OpenAI Chat Completions 协议</small>
                </label>
                <label class="form-field form-field--full">
                  <span>API Key</span>
                  <input v-model="form.apiKey" type="password" :placeholder="selectedId ? '留空则保持原密钥不变' : '例如：sk-xxxxxxxx'" autocomplete="off" />
                </label>
                <label class="form-field form-field--full">
                  <span>模型名称 <small>Model</small></span>
                  <input v-model="form.modelName" placeholder="例如：your-model-name" />
                </label>
                <label class="form-field form-field--full">
                  <span>系统提示词 <small>System Prompt · 可选</small></span>
                  <textarea
                    v-model="form.systemPrompt"
                    rows="3"
                    maxlength="2000"
                    placeholder="留空则使用全局默认提示词"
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
              <div class="model-form__tip">API Key 仅保存在你的 MySQL 数据库中，接口响应不会返回完整密钥。</div>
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
