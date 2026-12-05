<template>
  <div>
    <el-card>
      <div class="toolbar">
        <el-input v-model="keyword" placeholder="按 Topic 名过滤" clearable style="width: 260px" :prefix-icon="Search" />
        <el-checkbox v-model="showSystem" label="显示系统 Topic" />
        <div class="spacer" />
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button v-if="auth.isAdmin" type="primary" :icon="Plus" @click="openCreate">新建 Topic</el-button>
      </div>

      <el-table v-loading="loading" :data="filteredTopics" stripe>
        <el-table-column prop="topic" label="Topic" min-width="220" sortable />
        <el-table-column label="负责人" width="110">
          <template #default="{ row }">{{ row.owner || '-' }}</template>
        </el-table-column>
        <el-table-column label="备注" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">{{ row.remark || '-' }}</template>
        </el-table-column>
        <el-table-column label="队列(读/写)" width="110" align="center">
          <template #default="{ row }">{{ firstBroker(row)?.readQueueNums ?? '-' }}/{{ firstBroker(row)?.writeQueueNums ?? '-' }}</template>
        </el-table-column>
        <el-table-column label="权限" width="90" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="permTag(firstBroker(row)?.perm)">{{ permText(firstBroker(row)?.perm) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="累计消息" width="100" align="right">
          <template #default="{ row }">{{ totalOffset(row) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-if="auth.isAdmin" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="auth.isAdmin" link type="danger" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑 Topic' : '新建 Topic'" width="480px">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
        <el-form-item label="Topic" prop="topic">
          <el-input v-model="form.topic" :disabled="editing" placeholder="如 ORDER_TOPIC" />
        </el-form-item>
        <template v-if="!editing">
          <el-form-item label="读队列数">
            <el-input-number v-model="form.readQueueNums" :min="1" :max="1024" />
          </el-form-item>
          <el-form-item label="写队列数">
            <el-input-number v-model="form.writeQueueNums" :min="1" :max="1024" />
          </el-form-item>
        </template>
        <el-form-item label="负责人">
          <el-input v-model="form.owner" placeholder="选填" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="选填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawerVisible" :title="`Topic 详情：${current?.topic}`" size="560px">
      <template v-if="current">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="负责人">{{ current.owner || '-' }}</el-descriptions-item>
          <el-descriptions-item label="备注">{{ current.remark || '-' }}</el-descriptions-item>
        </el-descriptions>
        <h4>Broker 路由</h4>
        <el-table :data="current.brokers" border size="small">
          <el-table-column prop="brokerName" label="Broker" width="100" />
          <el-table-column prop="cluster" label="集群" width="120" />
          <el-table-column label="队列(读/写)" width="100" align="center">
            <template #default="{ row }">{{ row.readQueueNums }}/{{ row.writeQueueNums }}</template>
          </el-table-column>
          <el-table-column label="最大位点" width="90" align="right">
            <template #default="{ row }">{{ row.maxOffset }}</template>
          </el-table-column>
          <el-table-column label="最后更新">
            <template #default="{ row }">{{ row.lastUpdateTimestamp ? new Date(row.lastUpdateTimestamp).toLocaleString() : '-' }}</template>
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
import { topicApi } from '../api'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()

const topics = ref([])
const loading = ref(false)
const keyword = ref('')
const showSystem = ref(false)

const SYSTEM_PREFIXES = ['%', 'rmq_sys_', 'BrokerFilter', 'OFFSET_MANAGE']
const SYSTEM_NAMES = ['BenchmarkTest', 'SELF_TEST_TOPIC', 'TBW102', 'DefaultHeartBeatSyncerTopic']

function isSystemTopic(name) {
  return SYSTEM_PREFIXES.some((p) => name.startsWith(p))
    || SYSTEM_NAMES.includes(name)
    || name.endsWith('_REPLY_TOPIC')
}

const filteredTopics = computed(() => {
  let list = topics.value
  if (!showSystem.value) {
    list = list.filter((t) => !isSystemTopic(t.topic))
  }
  const kw = keyword.value.trim().toLowerCase()
  if (kw) {
    list = list.filter((t) => t.topic.toLowerCase().includes(kw))
  }
  return list
})

function firstBroker(row) {
  return row.brokers?.[0]
}

function totalOffset(row) {
  return (row.brokers || []).reduce((sum, b) => sum + (b.maxOffset || 0), 0)
}

function permText(perm) {
  if (perm === 6) return '读写'
  if (perm === 4) return '只读'
  if (perm === 2) return '只写'
  return perm ?? '-'
}

function permTag(perm) {
  if (perm === 6) return 'success'
  if (perm === 4) return 'warning'
  return 'info'
}

async function load() {
  loading.value = true
  try {
    topics.value = await topicApi.list()
  } finally {
    loading.value = false
  }
}

const dialogVisible = ref(false)
const editing = ref(false)
const submitting = ref(false)
const formRef = ref()
const form = reactive({ topic: '', readQueueNums: 8, writeQueueNums: 8, owner: '', remark: '' })

const formRules = {
  topic: [
    { required: true, message: '请输入 Topic 名', trigger: 'blur' },
    { pattern: /^[%a-zA-Z0-9_-]+$/, message: '只允许字母、数字、_、-、%', trigger: 'blur' },
  ],
}

function openCreate() {
  editing.value = false
  Object.assign(form, { topic: '', readQueueNums: 8, writeQueueNums: 8, owner: '', remark: '' })
  dialogVisible.value = true
}

function openEdit(row) {
  editing.value = true
  Object.assign(form, { topic: row.topic, owner: row.owner || '', remark: row.remark || '' })
  dialogVisible.value = true
}

async function onSubmit() {
  await formRef.value.validate()
  submitting.value = true
  try {
    if (editing.value) {
      await topicApi.update(form.topic, { owner: form.owner, remark: form.remark })
      ElMessage.success('已更新')
    } else {
      await topicApi.create({ ...form })
      ElMessage.success('已创建')
    }
    dialogVisible.value = false
    load()
  } catch {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function onDelete(row) {
  await ElMessageBox.confirm(`确认删除 Topic「${row.topic}」？该操作不可恢复。`, '删除确认', { type: 'warning' })
  try {
    await topicApi.remove(row.topic)
    ElMessage.success('已删除')
    load()
  } catch {
    // 拦截器已提示
  }
}

const drawerVisible = ref(false)
const current = ref(null)

function openDetail(row) {
  current.value = row
  drawerVisible.value = true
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
</style>
