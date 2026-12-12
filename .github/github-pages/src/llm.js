// 浏览器直连 OpenAI 兼容接口的客户端。
// 注意：能否在浏览器中调用取决于服务端是否允许跨域（CORS）。

const DEFAULT_TIMEOUT = 120000

function normalizeBase(baseUrl) {
  return (baseUrl || '').trim().replace(/\/+$/, '')
}

function describeHttpError(status, text) {
  const detail = (text || '').slice(0, 300)
  if (status === 401 || status === 403) return `认证失败：API Key 无效或无权限${detail ? `（${detail}）` : ''}`
  if (status === 404) return '接口不存在：请检查 Base URL 是否以 /v1 结尾，以及模型名称是否正确'
  if (status === 429) return '请求过于频繁或额度不足，请稍后再试'
  if (status >= 500) return `模型服务暂时不可用（HTTP ${status}）${detail ? `：${detail}` : ''}`
  return `模型调用失败（HTTP ${status}）${detail ? `：${detail}` : ''}`
}

function readUsage(chunk) {
  const usage = chunk?.usage
  if (!usage) return null
  return {
    inputTokens: usage.prompt_tokens ?? usage.input_tokens ?? null,
    outputTokens: usage.completion_tokens ?? usage.output_tokens ?? null,
  }
}

function handleEventBlock(block, handlers) {
  const dataLines = block
    .split(/\r?\n/)
    .filter((line) => line.startsWith('data:'))
    .map((line) => line.slice(5).trim())
  if (!dataLines.length) return null
  const data = dataLines.join('')
  if (!data || data === '[DONE]') return null

  let chunk
  try {
    chunk = JSON.parse(data)
  } catch {
    return null
  }
  if (chunk.error) {
    throw new Error(chunk.error.message || '模型返回了错误')
  }
  const choice = chunk.choices?.[0]
  const delta = choice?.delta?.content ?? choice?.message?.content
  if (delta) handlers.onDelta(delta)
  return readUsage(chunk)
}

export async function streamChat(config, messages, handlers, signal) {
  const base = normalizeBase(config.baseUrl)
  if (!base) throw new Error('请先在模型配置中填写接口地址')
  if (!config.apiKey) throw new Error('请先在模型配置中填写 API Key')
  if (!config.modelName) throw new Error('请先在模型配置中填写模型名称')

  const payload = {
    model: config.modelName,
    messages,
    stream: true,
  }
  if (config.temperature != null && config.temperature !== '') payload.temperature = config.temperature
  if (config.maxTokens) payload.max_tokens = config.maxTokens

  const timeout = new AbortController()
  const timer = window.setTimeout(() => timeout.abort(), DEFAULT_TIMEOUT)
  const mergedSignal = combineSignals(signal, timeout.signal)

  let response
  try {
    response = await fetch(`${base}/chat/completions`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${config.apiKey}`,
      },
      body: JSON.stringify(payload),
      signal: mergedSignal,
    })
  } catch (error) {
    if (error?.name === 'AbortError') {
      if (signal?.aborted) throw error
      throw new Error('请求超时：模型服务在规定时间内没有响应')
    }
    throw new Error('无法连接模型服务：请检查接口地址是否正确，以及该服务是否允许浏览器直连（CORS）')
  } finally {
    window.clearTimeout(timer)
  }

  if (!response.ok) {
    const text = await response.text().catch(() => '')
    throw new Error(describeHttpError(response.status, text))
  }
  if (!response.body) throw new Error('当前浏览器不支持流式响应')

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let usage = null

  try {
    while (true) {
      const { value, done } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      const blocks = buffer.split(/\r?\n\r?\n/)
      buffer = blocks.pop() || ''
      for (const block of blocks) {
        const next = handleEventBlock(block, handlers)
        if (next) usage = next
      }
    }
    buffer += decoder.decode()
    if (buffer.trim()) {
      const next = handleEventBlock(buffer, handlers)
      if (next) usage = next
    }
  } finally {
    reader.releaseLock?.()
  }

  await handlers.onDone?.(usage)
}

function combineSignals(userSignal, timeoutSignal) {
  if (!userSignal) return timeoutSignal
  if (window.AbortSignal?.any) return window.AbortSignal.any([userSignal, timeoutSignal])
  const controller = new AbortController()
  const abort = () => controller.abort()
  userSignal.addEventListener('abort', abort)
  timeoutSignal.addEventListener('abort', abort)
  return controller.signal
}

export async function testConfig(config) {
  const base = normalizeBase(config.baseUrl)
  if (!base) throw new Error('请先填写接口地址')
  if (!config.apiKey) throw new Error('请先填写 API Key')

  let response
  try {
    response = await fetch(`${base}/chat/completions`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${config.apiKey}`,
      },
      body: JSON.stringify({
        model: config.modelName,
        messages: [{ role: 'user', content: '请仅回复：连接成功' }],
        max_tokens: 16,
        stream: false,
      }),
    })
  } catch {
    throw new Error('无法连接模型服务：请检查接口地址，或该服务是否允许浏览器直连（CORS）')
  }

  if (!response.ok) {
    const text = await response.text().catch(() => '')
    throw new Error(describeHttpError(response.status, text))
  }
  const result = await response.json().catch(() => null)
  const answer = result?.choices?.[0]?.message?.content
  return answer ? String(answer).trim() : '连接成功'
}
