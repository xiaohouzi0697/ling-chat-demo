import axios from 'axios'

const http = axios.create({
  baseURL: '/api',
  timeout: 120000,
})

http.interceptors.response.use(
  (response) => response,
  (error) => {
    const message = error.response?.data?.message
      || (error.code === 'ECONNABORTED' ? '请求超时，请稍后重试' : '无法连接服务器，请检查后端是否已启动')
    return Promise.reject(new Error(message))
  },
)

export const modelApi = {
  list: () => http.get('/models').then((res) => res.data),
  create: (data) => http.post('/models', data).then((res) => res.data),
  update: (id, data) => http.put(`/models/${id}`, data).then((res) => res.data),
  remove: (id) => http.delete(`/models/${id}`),
  test: (data) => http.post('/models/test', data).then((res) => res.data),
  testSaved: (id, data) => http.post(`/models/${id}/test`, data).then((res) => res.data),
}

function parseSseBlock(block) {
  let event = 'message'
  const data = []
  for (const line of block.split(/\r?\n/)) {
    if (line.startsWith('event:')) event = line.slice(6).trim()
    else if (line.startsWith('data:')) data.push(line.slice(5).trimStart())
  }
  return { event, data: data.join('\n') }
}

async function streamConversation(id, content, handlers, signal) {
  const response = await fetch(`/api/conversations/${id}/messages/stream`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'text/event-stream' },
    body: JSON.stringify({ content }),
    signal,
  })
  if (!response.ok) {
    let message = '流式请求失败，请稍后重试'
    try {
      const payload = await response.json()
      message = payload.message || message
    } catch {
      // Keep the default message when the response is not JSON.
    }
    throw new Error(message)
  }
  if (!response.body) throw new Error('当前浏览器不支持流式响应')

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let completed = false

  const handleBlock = async (block) => {
    if (!block.trim()) return
    const { event, data } = parseSseBlock(block)
    if (!data) return
    const payload = JSON.parse(data)
    if (event === 'delta') handlers.onDelta?.(payload.content)
    else if (event === 'start') handlers.onStart?.(payload)
    else if (event === 'done') {
      completed = true
      handlers.onDone?.(payload)
    } else if (event === 'error') {
      throw new Error(payload.message || '模型响应失败')
    }
  }

  try {
    while (true) {
      const { value, done } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      const blocks = buffer.split(/\r?\n\r?\n/)
      buffer = blocks.pop() || ''
      for (const block of blocks) await handleBlock(block)
    }
    buffer += decoder.decode()
    if (buffer.trim()) await handleBlock(buffer)
    if (!completed) throw new Error('流式响应意外中断，请重试')
  } finally {
    reader.releaseLock()
  }
}

export const conversationApi = {
  list: () => http.get('/conversations').then((res) => res.data),
  get: (id) => http.get(`/conversations/${id}`).then((res) => res.data),
  create: (modelConfigId) => http.post('/conversations', { modelConfigId }).then((res) => res.data),
  send: (id, content) => http.post(`/conversations/${id}/messages`, { content }).then((res) => res.data),
  stream: streamConversation,
  remove: (id) => http.delete(`/conversations/${id}`),
}
