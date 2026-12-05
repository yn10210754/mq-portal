<template>
  <el-card>
    <div class="toolbar">
      <el-input v-model="filters.username" placeholder="操作人" clearable style="width: 140px" @change="onSearch" />
      <el-select v-model="filters.module" placeholder="模块" clearable style="width: 140px" @change="onSearch">
        <el-option v-for="m in moduleOptions" :key="m" :label="m" :value="m" />
      </el-select>
      <el-input v-model="filters.action" placeholder="动作，如 send" clearable style="width: 160px" @change="onSearch" />
      <el-select v-model="filters.success" placeholder="结果" clearable style="width: 110px" @change="onSearch">
        <el-option label="成功" :value="true" />
        <el-option label="失败" :value="false" />
      </el-select>
      <div class="spacer" />
      <el-button :icon="Refresh" @click="load">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="page.records" stripe>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="username" label="操作人" width="100" />
      <el-table-column prop="module" label="模块" width="100">
        <template #default="{ row }"><el-tag size="small">{{ row.module }}</el-tag></template>
      </el-table-column>
      <el-table-column prop="action" label="动作" width="150" />
      <el-table-column label="结果" width="80" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="row.success ? 'success' : 'danger'">{{ row.success ? '成功' : '失败' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="durationMs" label="耗时(ms)" width="90" align="right" />
      <el-table-column prop="createdAt" label="时间" width="180">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="参数" min-width="200">
        <template #default="{ row }">
          <el-button link type="primary" @click="showParams(row)">查看</el-button>
          <el-tooltip v-if="row.errorMessage" :content="row.errorMessage" placement="top" :show-after="200">
            <span class="error-msg">失败原因</span>
          </el-tooltip>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination">
      <el-pagination v-model:current-page="pageNo" v-model:page-size="pageSize" :total="page.total"
                     :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next" @change="load" />
    </div>

    <el-dialog v-model="paramsVisible" :title="`参数详情：${current?.module}.${current?.action}`" width="560px">
      <pre class="params-body">{{ prettyParams }}</pre>
      <template v-if="current?.errorMessage">
        <h4>错误信息</h4>
        <pre class="params-body error-msg">{{ current.errorMessage }}</pre>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { auditApi } from '../api'

const loading = ref(false)
const page = ref({ records: [], total: 0 })
const pageNo = ref(1)
const pageSize = ref(20)
const filters = reactive({ username: '', module: '', action: '', success: null })

// 后端 AOP 切面覆盖的模块，写死比每次拉全量再 distinct 简单
const moduleOptions = ['topic', 'consumer', 'message']

function formatTime(iso) {
  return iso ? new Date(iso).toLocaleString() : '-'
}

async function load() {
  loading.value = true
  try {
    const params = { page: pageNo.value, size: pageSize.value }
    if (filters.username) params.username = filters.username
    if (filters.module) params.module = filters.module
    if (filters.action) params.action = filters.action
    if (filters.success !== null && filters.success !== '') params.success = filters.success
    page.value = await auditApi.logs(params)
  } finally {
    loading.value = false
  }
}

function onSearch() {
  pageNo.value = 1
  load()
}

const paramsVisible = ref(false)
const current = ref(null)

const prettyParams = computed(() => {
  if (!current.value?.params) return '(无参数)'
  try {
    return JSON.stringify(JSON.parse(current.value.params), null, 2)
  } catch {
    return current.value.params
  }
})

function showParams(row) {
  current.value = row
  paramsVisible.value = true
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
.spacer {
  flex: 1;
}
.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
.error-msg {
  color: #f56c6c;
  font-size: 12px;
}
.params-body {
  background: #f5f7fa;
  padding: 12px;
  border-radius: 4px;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 320px;
  overflow: auto;
  margin: 0;
}
h4 {
  margin: 16px 0 8px;
}
</style>
