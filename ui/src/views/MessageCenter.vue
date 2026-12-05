<template>
  <el-card>
    <el-tabs v-model="activeTab">
      <el-tab-pane label="消息查询" name="query">
        <el-form inline>
          <el-form-item label="Topic" required>
            <el-select v-model="queryForm.topic" filterable placeholder="选择 Topic" style="width: 220px">
              <el-option v-for="t in normalTopics" :key="t.topic" :label="t.topic" :value="t.topic" />
            </el-select>
          </el-form-item>
          <el-form-item label="Key" required>
            <el-input v-model="queryForm.key" placeholder="消息 key" style="width: 180px" clearable />
          </el-form-item>
          <el-form-item label="时间范围">
            <el-date-picker v-model="queryForm.range" type="datetimerange" range-separator="至"
                            start-placeholder="开始" end-placeholder="结束" style="width: 340px" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :icon="Search" :loading="querying" @click="onQuery">查询</el-button>
          </el-form-item>
        </el-form>
        <el-form inline @submit.prevent>
          <el-form-item label="按 msgId">
            <el-input v-model="msgIdInput" placeholder="直接输入 msgId 查详情" style="width: 340px" clearable
                      @keyup.enter="onQueryByMsgId" />
          </el-form-item>
          <el-form-item>
            <el-button :loading="querying" @click="onQueryByMsgId">查详情</el-button>
          </el-form-item>
        </el-form>

        <el-table v-loading="querying" :data="queryResults" stripe>
          <el-table-column prop="msgId" label="msgId" width="200" show-overflow-tooltip />
          <el-table-column prop="keys" label="keys" width="130" show-overflow-tooltip />
          <el-table-column prop="tags" label="tags" width="100">
            <template #default="{ row }">{{ row.tags || '-' }}</template>
          </el-table-column>
          <el-table-column label="队列/位点" width="90" align="center">
            <template #default="{ row }">{{ row.queueId }}/{{ row.queueOffset }}</template>
          </el-table-column>
          <el-table-column label="生产时间" width="170">
            <template #default="{ row }">{{ formatTime(row.bornTimestamp) }}</template>
          </el-table-column>
          <el-table-column prop="bodyPreview" label="消息体预览" min-width="180" show-overflow-tooltip />
          <el-table-column label="操作" width="90" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row.msgId, row.topic)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="queried && !queryResults.length" description="未查询到消息" />
      </el-tab-pane>

      <el-tab-pane v-if="auth.isAdmin" label="发送消息" name="send">
        <el-form ref="sendFormRef" :model="sendForm" :rules="sendRules" label-width="90px" style="max-width: 640px">
          <el-form-item label="Topic" prop="topic">
            <el-select v-model="sendForm.topic" filterable placeholder="选择 Topic" style="width: 260px">
              <el-option v-for="t in normalTopics" :key="t.topic" :label="t.topic" :value="t.topic" />
            </el-select>
          </el-form-item>
          <el-form-item label="Tags">
            <el-input v-model="sendForm.tags" placeholder="选填" style="width: 260px" />
          </el-form-item>
          <el-form-item label="Keys">
            <el-input v-model="sendForm.keys" placeholder="选填，查询要靠它" style="width: 260px" />
          </el-form-item>
          <el-form-item label="消息体" prop="body">
            <el-input v-model="sendForm.body" type="textarea" :rows="5" placeholder="消息内容" />
          </el-form-item>
          <el-form-item label="发送条数">
            <el-input-number v-model="sendForm.count" :min="1" :max="100" />
            <span class="hint">批量发送用于制造测试数据 / 堆积场景</span>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="sending" @click="onSend">发送</el-button>
          </el-form-item>
        </el-form>

        <template v-if="sendResults.length">
          <el-alert type="success" :closable="false" :title="`成功发送 ${sendResults.length} 条`" style="margin-bottom: 12px" />
          <el-table :data="sendResults" border size="small" max-height="300">
            <el-table-column prop="msgId" label="msgId" width="220" show-overflow-tooltip />
            <el-table-column prop="sendStatus" label="状态" width="110" />
            <el-table-column label="队列/位点" width="100" align="center">
              <template #default="{ row }">{{ row.queueId }}/{{ row.queueOffset }}</template>
            </el-table-column>
          </el-table>
        </template>
      </el-tab-pane>

      <el-tab-pane v-if="auth.isAdmin" label="运维操作" name="ops">
        <el-row :gutter="24">
          <el-col :span="12">
            <el-card shadow="never">
              <template #header>位点重置（跳过堆积 / 回溯重消费）</template>
              <el-form ref="resetFormRef" :model="resetForm" :rules="resetRules" label-width="90px">
                <el-form-item label="消费组" prop="group">
                  <el-select v-model="resetForm.group" filterable placeholder="选择消费组" style="width: 100%">
                    <el-option v-for="g in groups" :key="g.groupName" :label="g.groupName" :value="g.groupName" />
                  </el-select>
                </el-form-item>
                <el-form-item label="Topic" prop="topic">
                  <el-select v-model="resetForm.topic" filterable placeholder="选择 Topic" style="width: 100%">
                    <el-option v-for="t in normalTopics" :key="t.topic" :label="t.topic" :value="t.topic" />
                  </el-select>
                </el-form-item>
                <el-form-item label="重置到" prop="timestamp">
                  <el-date-picker v-model="resetForm.timestamp" type="datetime" placeholder="选择时间点" style="width: 100%" />
                </el-form-item>
                <el-form-item label="强制重置">
                  <el-switch v-model="resetForm.force" />
                  <span class="hint">消费者在线时服务端重置可能失败，强制模式直接改位点</span>
                </el-form-item>
                <el-form-item>
                  <el-button type="warning" :loading="operating" @click="onResetOffset">执行重置</el-button>
                </el-form-item>
              </el-form>
            </el-card>
          </el-col>
          <el-col :span="12">
            <el-card shadow="never">
              <template #header>死信重发（%DLQ% 消息救回）</template>
              <el-form ref="dlqFormRef" :model="dlqForm" :rules="dlqRules" label-width="90px">
                <el-form-item label="msgId" prop="msgId">
                  <el-input v-model="dlqForm.msgId" placeholder="死信消息的 msgId" />
                </el-form-item>
                <el-form-item label="消费组" prop="consumerGroup">
                  <el-select v-model="dlqForm.consumerGroup" filterable placeholder="原消费组" style="width: 100%">
                    <el-option v-for="g in groups" :key="g.groupName" :label="g.groupName" :value="g.groupName" />
                  </el-select>
                </el-form-item>
                <el-form-item label="Broker">
                  <el-input v-model="dlqForm.brokerName" placeholder="选填，如 broker-a" />
                </el-form-item>
                <el-form-item>
                  <el-button type="warning" :loading="operating" @click="onResendDlq">重发死信</el-button>
                </el-form-item>
              </el-form>
              <el-alert v-if="dlqResult" type="success" :closable="false"
                        :title="`重发成功：${dlqResult.received ?? ''} ${dlqResult.message || '已投递给消费者'}`" />
            </el-card>
          </el-col>
        </el-row>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="detailVisible" title="消息详情" width="640px">
      <template v-if="detail">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="msgId" :span="2">{{ detail.msgId }}</el-descriptions-item>
          <el-descriptions-item label="Topic">{{ detail.topic }}</el-descriptions-item>
          <el-descriptions-item label="tags">{{ detail.tags || '-' }}</el-descriptions-item>
          <el-descriptions-item label="keys">{{ detail.keys || '-' }}</el-descriptions-item>
          <el-descriptions-item label="队列/位点">{{ detail.queueId }}/{{ detail.queueOffset }}</el-descriptions-item>
          <el-descriptions-item label="生产时间">{{ formatTime(detail.bornTimestamp) }}</el-descriptions-item>
          <el-descriptions-item label="存储时间">{{ formatTime(detail.storeTimestamp) }}</el-descriptions-item>
          <el-descriptions-item label="存储节点" :span="2">{{ detail.storeHost }}</el-descriptions-item>
        </el-descriptions>
        <h4>消息体</h4>
        <pre class="msg-body">{{ detail.body || detail.bodyPreview }}</pre>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { consumerApi, messageApi, topicApi } from '../api'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const activeTab = ref('query')

const topics = ref([])
const groups = ref([])
const normalTopics = computed(() =>
  topics.value.filter((t) => !t.topic.startsWith('%') && !t.topic.startsWith('rmq_sys_')))

function formatTime(ts) {
  return ts ? new Date(ts).toLocaleString() : '-'
}

// ---- 查询 ----
const queryForm = reactive({ topic: '', key: '', range: null })
const querying = ref(false)
const queried = ref(false)
const queryResults = ref([])
const msgIdInput = ref('')

async function onQuery() {
  if (!queryForm.topic || !queryForm.key) {
    ElMessage.warning('Topic 和 Key 必填（RocketMQ 按 key 建哈希索引，不支持全表扫）')
    return
  }
  querying.value = true
  try {
    const params = { topic: queryForm.topic, key: queryForm.key }
    if (queryForm.range?.[0]) params.begin = queryForm.range[0].getTime()
    if (queryForm.range?.[1]) params.end = queryForm.range[1].getTime()
    queryResults.value = await messageApi.query(params)
    queried.value = true
  } catch {
    // 拦截器已提示
  } finally {
    querying.value = false
  }
}

async function onQueryByMsgId() {
  const msgId = msgIdInput.value.trim()
  if (!msgId) return
  await openDetail(msgId, queryForm.topic)
}

// ---- 详情 ----
const detailVisible = ref(false)
const detail = ref(null)

async function openDetail(msgId, topic) {
  try {
    detail.value = await messageApi.byMsgId(msgId, topic)
    detailVisible.value = true
  } catch {
    // 拦截器已提示
  }
}

// ---- 发送 ----
const sendFormRef = ref()
const sending = ref(false)
const sendForm = reactive({ topic: '', tags: '', keys: '', body: '', count: 1 })
const sendResults = ref([])
const sendRules = {
  topic: [{ required: true, message: '请选择 Topic', trigger: 'change' }],
  body: [{ required: true, message: '请输入消息体', trigger: 'blur' }],
}

async function onSend() {
  await sendFormRef.value.validate()
  sending.value = true
  try {
    sendResults.value = await messageApi.send({ ...sendForm })
    ElMessage.success(`已发送 ${sendResults.value.length} 条`)
  } catch {
    // 拦截器已提示
  } finally {
    sending.value = false
  }
}

// ---- 运维 ----
const operating = ref(false)
const resetFormRef = ref()
const resetForm = reactive({ group: '', topic: '', timestamp: null, force: false })
const resetRules = {
  group: [{ required: true, message: '请选择消费组', trigger: 'change' }],
  topic: [{ required: true, message: '请选择 Topic', trigger: 'change' }],
  timestamp: [{ required: true, message: '请选择时间点', trigger: 'change' }],
}

async function onResetOffset() {
  await resetFormRef.value.validate()
  await ElMessageBox.confirm(
    `确认将「${resetForm.group}」在「${resetForm.topic}」的位点重置到 ${resetForm.timestamp.toLocaleString()}？`,
    '位点重置确认',
    { type: 'warning' },
  )
  operating.value = true
  try {
    await messageApi.resetOffset({
      group: resetForm.group,
      topic: resetForm.topic,
      timestamp: resetForm.timestamp.getTime(),
      force: resetForm.force,
    })
    ElMessage.success('位点已重置')
  } catch {
    // 拦截器已提示
  } finally {
    operating.value = false
  }
}

const dlqFormRef = ref()
const dlqForm = reactive({ msgId: '', consumerGroup: '', brokerName: '' })
const dlqResult = ref(null)
const dlqRules = {
  msgId: [{ required: true, message: '请输入 msgId', trigger: 'blur' }],
  consumerGroup: [{ required: true, message: '请选择消费组', trigger: 'change' }],
}

async function onResendDlq() {
  await dlqFormRef.value.validate()
  operating.value = true
  dlqResult.value = null
  try {
    dlqResult.value = await messageApi.resendDeadLetter({ ...dlqForm })
    ElMessage.success('死信已重发')
  } catch {
    // 拦截器已提示
  } finally {
    operating.value = false
  }
}

onMounted(async () => {
  const [topicList, groupList] = await Promise.all([topicApi.list(), consumerApi.list()])
  topics.value = topicList
  groups.value = groupList
})
</script>

<style scoped>
.hint {
  margin-left: 10px;
  color: #909399;
  font-size: 12px;
}
h4 {
  margin: 16px 0 8px;
}
.msg-body {
  background: #f5f7fa;
  padding: 12px;
  border-radius: 4px;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 260px;
  overflow: auto;
  margin: 0;
}
</style>
