// 浏览器本地存储层：模型配置、会话、消息全部保存在 IndexedDB。
// 不依赖任何后端，也不会随浏览器同步到云端账号。

const DB_NAME = 'lingchat-pages'
const DB_VERSION = 1

let dbPromise = null

function openDatabase() {
  if (dbPromise) return dbPromise
  dbPromise = new Promise((resolve, reject) => {
    const request = indexedDB.open(DB_NAME, DB_VERSION)
    request.onupgradeneeded = () => {
      const database = request.result
      if (!database.objectStoreNames.contains('configs')) {
        database.createObjectStore('configs', { keyPath: 'id', autoIncrement: true })
      }
      if (!database.objectStoreNames.contains('conversations')) {
        database.createObjectStore('conversations', { keyPath: 'id', autoIncrement: true })
      }
      if (!database.objectStoreNames.contains('messages')) {
        const store = database.createObjectStore('messages', { keyPath: 'id', autoIncrement: true })
        store.createIndex('conversationId', 'conversationId')
      }
    }
    request.onsuccess = () => resolve(request.result)
    request.onerror = () => reject(request.error)
  })
  return dbPromise
}

async function run(storeName, mode, action) {
  const database = await openDatabase()
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(storeName, mode)
    const store = transaction.objectStore(storeName)
    let request
    try {
      request = action(store)
    } catch (error) {
      reject(error)
      return
    }
    transaction.oncomplete = () => resolve(request ? request.result : undefined)
    transaction.onerror = () => reject(transaction.error)
    transaction.onabort = () => reject(transaction.error)
  })
}

const byUpdatedAt = (a, b) => (b.updatedAt || '').localeCompare(a.updatedAt || '')

// autoIncrement 主键的表不能带 id: undefined（存在但不是合法 key，Chrome 会抛 DataError）
function withoutEmptyId(record) {
  const data = { ...record }
  if (data.id === undefined || data.id === null) delete data.id
  return data
}

export const configStore = {
  async list() {
    const items = await run('configs', 'readonly', (store) => store.getAll())
    return items.sort(byUpdatedAt)
  },
  save(config) {
    const now = new Date().toISOString()
    const record = withoutEmptyId({ ...config, updatedAt: now })
    if (record.id) return run('configs', 'readwrite', (store) => store.put(record))
    record.createdAt = now
    return run('configs', 'readwrite', (store) => store.add(record))
  },
  remove(id) {
    return run('configs', 'readwrite', (store) => store.delete(id))
  },
  clear() {
    return run('configs', 'readwrite', (store) => store.clear())
  },
}

export const conversationStore = {
  async list() {
    const items = await run('conversations', 'readonly', (store) => store.getAll())
    return items.sort(byUpdatedAt)
  },
  get(id) {
    return run('conversations', 'readonly', (store) => store.get(id))
  },
  create(data) {
    return run('conversations', 'readwrite', (store) => store.add(withoutEmptyId(data)))
  },
  update(record) {
    return run('conversations', 'readwrite', (store) => store.put(record))
  },
  async messages(conversationId) {
    const database = await openDatabase()
    return new Promise((resolve, reject) => {
      const transaction = database.transaction('messages', 'readonly')
      const request = transaction.objectStore('messages').index('conversationId').getAll(conversationId)
      request.onsuccess = () => resolve(request.result.sort((a, b) => (a.createdAt || '').localeCompare(b.createdAt || '')))
      request.onerror = () => reject(request.error)
    })
  },
  async addMessage(message) {
    const data = withoutEmptyId(message)
    const database = await openDatabase()
    return new Promise((resolve, reject) => {
      const transaction = database.transaction('messages', 'readwrite')
      const request = transaction.objectStore('messages').add(data)
      // add() 的 request.result 只是自增主键，这里返回完整记录，调用方才能直接渲染
      transaction.oncomplete = () => resolve({ ...data, id: request.result })
      transaction.onerror = () => reject(transaction.error)
      transaction.onabort = () => reject(transaction.error)
    })
  },
  async remove(id) {
    const database = await openDatabase()
    const messages = await this.messages(id)
    await new Promise((resolve, reject) => {
      const transaction = database.transaction(['conversations', 'messages'], 'readwrite')
      transaction.objectStore('conversations').delete(id)
      const messageStore = transaction.objectStore('messages')
      messages.forEach((message) => messageStore.delete(message.id))
      transaction.oncomplete = () => resolve()
      transaction.onerror = () => reject(transaction.error)
      transaction.onabort = () => reject(transaction.error)
    })
  },
  async clear() {
    const database = await openDatabase()
    await new Promise((resolve, reject) => {
      const transaction = database.transaction(['conversations', 'messages'], 'readwrite')
      transaction.objectStore('conversations').clear()
      transaction.objectStore('messages').clear()
      transaction.oncomplete = () => resolve()
      transaction.onerror = () => reject(transaction.error)
    })
  },
}

export async function requestPersistentStorage() {
  if (!navigator.storage?.persist) return
  try {
    const persisted = await navigator.storage.persisted()
    if (!persisted) await navigator.storage.persist()
  } catch {
    // 浏览器不支持或被拒绝时忽略，数据仍会保存，只是可能被清理。
  }
}
