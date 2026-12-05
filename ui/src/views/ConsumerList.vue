<template>
  <div>
    <el-card>
      <div class="toolbar">
        <el-input v-model="keyword" placeholder="按消费组名过滤" clearable style="width: 260px" :prefix-icon="Search" />
        <el-checkbox v-model="showSystem" label="显示系统消费组" />
        <div class="spacer" />
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button v-if="auth.isAdmin" type="primary" :icon="Plus" @click="openCreate">新建消费组</el-button>
      </div>

      <el-table v-loading="loading" :data="filteredGroups" stripe>
        <el-table-column prop="groupName" label="消费组" min-width="220" sortable />
        <el-table-column label="消费开关" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.consumeEnable ? 'success' : 'danger'">
              {{ row.consumeEnable ? '开启' : '暂停' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="广播模式" width="90" align="center">
          <template #default="{ row }">{{ row.consumeBroadcastEnable ? '是' : '否' }}</template>
        </el-table-column>
        <el-table-column prop="retryMaxTimes" label="最大重试" width="90" align="center" />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button link type="primary" @click="openVerify(row)">拨测</el-button>
            <el-button v-if="auth.isAdmin" link type="danger" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="createVisible" title="新建消费组" width="480px">
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="100px">
        <el-form-item label="消费组名" prop="groupName">
          <el-input v-model="createForm.groupName" placeholder="如 GROUP_ORDER_SERVICE" />
        </el-form-item>
        <el-form-item label="广播模式">
          <el-switch v-model="createForm.consumeBroadcastEnable" />
        </el-form-item>
        <el-form-item label="重试队列数">
          <el-input-number v-model="createForm.retryQueueNums" :min="1" :max="16" />
        </el-form-item>
        <el-form-item label="最大重试次数">
          <el-input-number v-model="createForm.retryMaxTimes" :min="0" :max="64" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="onCreate">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="verifyVisible" :title="`消费拨测：${current?.groupName}`" width="640px">
      <el-form :model="verifyForm" label-width="100px" inline>
        <el-form-item label="Topic" required>
          <el-select v-model="verifyForm.topic" filterable placeholder="选择要验证的 Topic" style="width: 240px">
            <el-option v-for="t in verifyTopics" :key="t.topic" :label="t.topic" :value="t.topic" />
          </el-select>
        </el-form-item>
        <el-form-item label="最大条数">
          <el-input-number v-model="verifyForm.maxMessages" :min="1" :max="32" style="width: 120px" />
        </el-form-item>
        <el-form-item label="超时(秒)">
          <el-input-number v-model="verifyForm.timeoutSeconds" :min="1" :max="60" style="width: 120px" />
        </el-form-item>
      </el-form>
      <div class="verify-actions">
        <el-button type="primary" :loading="verifying" @click="onVerify">开始拨测</el-button>
        <span v-if="verifyResult" class="verify-summary">
          收到 {{ verifyResult.received }} 条，耗时 {{ verifyResult.elapsedMs }} ms
        </span>
      </div>
      <el-table v-if="verifyResult?.messages?.length" :data="verifyResult.messages" border size="small" max-height="320">
        <el-table-column prop="msgId" label="msgId" width="180" show-overflow-tooltip />
        <el-table-column prop="keys" label="keys" width="120" show-overflow-tooltip />
        <el-table-column prop="queueId" label="队列" width="60" align="center" />
        <el-table-column prop="bodyPreview" label="消息体预览" show-overflow-tooltip />
      </el-table>
      <el-alert v-else-if="verifyResult" type="warning" :closable="false" title="超时内未收到消息" />
    </el-dialog>

    <el-drawer v-model="drawerVisible" :title="`消费组详情：${current?.groupName}`" size="640px">
      <template v-if="current">
        <el-descriptions :column="3" border size="small">
          <el-descriptions-item label="消费开关">{{ current.consumeEnable ? '开启' : '暂停' }}</el-descriptions-item>
          <el-descriptions-item label="广播模式">{{ current.consumeBroadcastEnable ? '是' : '否' }}</el-descriptions-item>
          <el-descriptions-item label="最大重试">{{ current.retryMaxTimes }}</el-descriptions-item>
          <el-descriptions-item label="重试队列数">{{ current.retryQueueNums }}</el-descriptions-item>
          <el-descriptions-item label="总堆积">
            <el-tag size="small" :type="stats?.totalLag > 0 ? 'danger' : 'success'">{{ stats?.totalLag ?? '-' }}</el-tag>
          </el-descriptions-item>
        </el-descriptions>

        <h4>在线连接</h4>
        <el-alert v-if="connectionsError" type="info" :closable="false" :title="connectionsError" />
        <el-table v-else :data="connections" border size="small">
          <el-table-column prop="clientId" label="客户端" min-width="180" show-overflow-tooltip />
          <el-table-column prop="clientAddr" label="地址" width="150" />
          <el-table-column prop="language" label="语言" width="80" />
          <el-table-column prop="version" label="版本" width="90" />
        </el-table>

        <h4>消费进度</h4>
        <el-table v-loading="statsLoading" :data="stats?.queues || []" border size="small" max-height="420">
          <el-table-column prop="topic" label="Topic" min-width="160" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tag v-if="row.topic.startsWith('%RETRY%')" size="small" type="warning" style="margin-right: 4px">重试</el-tag>{{ row.topic }}
            </template>
          </el-table-column>
          <el-table-column prop="queueId" label="队列" width="60" align="center" />
          <el-table-column prop="brokerOffset" label="broker位点" width="90" align="right" />
          <el-table-column prop="consumerOffset" label="消费位点" width="90" align="right" />
          <el-table-column label="堆积" width="80" align="right">
            <template #default="{ row }">
              <span :class="{ lag: row.lag > 0 }">{{ row.lag }}</span>
            </template>
          </el-table-column>
          <el-table-column label="最后消费时间" width="160">
            <template #default="{ row }">{{ row.lastTimestamp ? new Date(row.lastTimestamp).toLocaleString() : '-' }}</template>
          </el-table-column>
        </el-table>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import { consumerApi, topicApi } from '../api'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()

const groups = ref([])
const loading = ref(false)
const keyword = ref('')
const showSystem = ref(false)

function isSystemGroup(name) {
  return name.startsWith('CID_') || name.startsWith('SELF_TEST') || name === 'TOOLS_CONSUMER'
}

const filteredGroups = computed(() => {
  let list = groups.value
  if (!showSystem.value) {
    list = list.filter((g) => !isSystemGroup(g.groupName))
  }
  const kw = keyword.value.trim().toLowerCase()
  if (kw) {
    list = list.filter((g) => g.groupName.toLowerCase().includes(kw))
  }
  return list
})

async function load() {
  loading.value = true
  try {
    groups.value = await consumerApi.list()
  } finally {
    loading.value = false
  }
}

// ---- 新建 ----
const createVisible = ref(false)
const submitting = ref(false)
const createFormRef = ref()
const createForm = reactive({ groupName: '', consumeBroadcastEnable: false, retryQueueNums: 1, retryMaxTimes: 16 })
const createRules = {
  groupName: [
    { required: true, message: '请输入消费组名', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_-]+$/, message: '只允许字母、数字、_、-', trigger: 'blur' },
  ],
}

function openCreate() {
  Object.assign(createForm, { groupName: '', consumeBroadcastEnable: false, retryQueueNums: 1, retryMaxTimes: 16 })
  createVisible.value = true
}

async function onCreate() {
  await createFormRef.value.validate()
  submitting.value = true
  try {
    await consumerApi.create({ ...createForm })
    ElMessage.success('已创建')
    createVisible.value = false
    load()
  } catch {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function onDelete(row) {
  await ElMessageBox.confirm(`确认删除消费组「${row.groupName}」？`, '删除确认', { type: 'warning' })
  try {
    await consumerApi.remove(row.groupName)
    ElMessage.success('已删除')
    load()
  } catch {
    // 拦截器已提示
  }
}

// ---- 详情抽屉 ----
const drawerVisible = ref(false)
const current = ref(null)
const stats = ref(null)
const statsLoading = ref(false)
const connections = ref([])
const connectionsError = ref('')

async function openDetail(row) {
  current.value = row
  stats.value = null
  connections.value = []
  connectionsError.value = ''
  drawerVisible.value = true

  statsLoading.value = true
  consumerApi.consumeStats(row.groupName)
    .then((data) => { stats.value = data })
    .catch(() => {})
    .finally(() => { statsLoading.value = false })

  // 组不在线时后端返回 500，属于预期情况：静默请求，降级为提示条
  consumerApi.connections(row.groupName, { silent: true })
    .then((data) => { connections.value = data || [] })
    .catch((err) => {
      connectionsError.value = err.response?.data?.message?.includes('not online')
        ? '该消费组当前不在线（无活跃消费者连接）'
        : '连接信息获取失败'
    })
}

// ---- 拨测 ----
const verifyVisible = ref(false)
const verifying = ref(false)
const verifyForm = reactive({ topic: '', maxMessages: 10, timeoutSeconds: 10 })
const verifyResult = ref(null)
const verifyTopics = ref([])

async function openVerify(row) {
  current.value = row
  verifyResult.value = null
  verifyForm.topic = ''
  verifyVisible.value = true
  if (!verifyTopics.value.length) {
    const all = await topicApi.list()
    verifyTopics.value = all.filter((t) => !t.topic.startsWith('%') && !t.topic.startsWith('rmq_sys_'))
  }
}

async function onVerify() {
  if (!verifyForm.topic) {
    ElMessage.warning('请选择 Topic')
    return
  }
  verifying.value = true
  verifyResult.value = null
  try {
    verifyResult.value = await consumerApi.verify({
      group: current.value.groupName,
      topic: verifyForm.topic,
      maxMessages: verifyForm.maxMessages,
      timeoutSeconds: verifyForm.timeoutSeconds,
    })
  } catch {
    // 拦截器已提示
  } finally {
    verifying.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 16px;
}
.spacer {
  flex: 1;
}
h4 {
  margin: 20px 0 8px;
}
.lag {
  color: #f56c6c;
  font-weight: 600;
}
.verify-actions {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 12px;
}
.verify-summary {
  color: #67c23a;
  font-weight: 600;
}
</style>
