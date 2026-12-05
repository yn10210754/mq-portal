<template>
  <div>
    <el-card>
      <div class="toolbar">
        <el-date-picker v-model="range" type="datetimerange" range-separator="至"
                        start-placeholder="开始" end-placeholder="结束" style="width: 340px" @change="loadAll" />
        <el-button :icon="Refresh" @click="loadAll">刷新</el-button>
        <span class="hint">采集器每分钟快照一次，默认展示最近 24 小时</span>
      </div>
    </el-card>

    <el-card class="chart-card">
      <template #header>
        <div class="chart-header">
          <span>Topic 消息累计量（maxOffset）</span>
          <el-select v-model="selectedTopics" multiple collapse-tags placeholder="选择 Topic" style="width: 360px"
                     @change="renderTopicChart">
            <el-option v-for="t in topicOptions" :key="t" :label="t" :value="t" />
          </el-select>
        </div>
      </template>
      <div ref="topicChartRef" class="chart" />
    </el-card>

    <el-card class="chart-card">
      <template #header>
        <div class="chart-header">
          <span>消费组堆积量（lag）</span>
          <el-select v-model="selectedGroups" multiple collapse-tags placeholder="选择消费组" style="width: 360px"
                     @change="renderGroupChart">
            <el-option v-for="g in groupOptions" :key="g" :label="g" :value="g" />
          </el-select>
        </div>
      </template>
      <div ref="groupChartRef" class="chart" />
    </el-card>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import * as echarts from 'echarts'
import { Refresh } from '@element-plus/icons-vue'
import { metricsApi } from '../api'

const range = ref(null)
const topicChartRef = ref()
const groupChartRef = ref()
// ECharts 实例是命令式对象，不能被 Vue 深度代理（性能差且可能出怪问题），用 shallowRef
const topicChart = shallowRef(null)
const groupChart = shallowRef(null)

const topicPoints = ref([])
const groupPoints = ref([])
const topicOptions = ref([])
const groupOptions = ref([])
const selectedTopics = ref([])
const selectedGroups = ref([])

function timeParams() {
  if (range.value?.[0]) {
    return { start: range.value[0].getTime(), end: range.value[1].getTime() }
  }
  return { start: Date.now() - 24 * 3600 * 1000 }
}

function toSeries(points, keyField) {
  const byKey = new Map()
  for (const p of points) {
    const key = p[keyField]
    if (!byKey.has(key)) byKey.set(key, [])
    byKey.get(key).push([p.timestamp, p.value])
  }
  return [...byKey.entries()].map(([name, data]) => ({
    name,
    type: 'line',
    showSymbol: false,
    data,
  }))
}

function chartOption(series, yName) {
  return {
    tooltip: { trigger: 'axis' },
    legend: { top: 0 },
    grid: { left: 60, right: 20, top: 40, bottom: 40 },
    xAxis: { type: 'time' },
    yAxis: { type: 'value', name: yName, minInterval: 1 },
    series,
  }
}

function renderTopicChart() {
  const filtered = topicPoints.value.filter((p) => selectedTopics.value.includes(p.topic))
  topicChart.value?.setOption(chartOption(toSeries(filtered, 'topic'), 'offset'), true)
}

function renderGroupChart() {
  const filtered = groupPoints.value.filter((p) => selectedGroups.value.includes(p.consumerGroup))
  groupChart.value?.setOption(chartOption(toSeries(filtered, 'consumerGroup'), 'lag'), true)
}

async function loadAll() {
  const params = timeParams()
  const [topicData, groupData] = await Promise.all([
    metricsApi.series({ ...params, metricType: 'TOPIC_OFFSET' }),
    metricsApi.series({ ...params, metricType: 'GROUP_LAG' }),
  ])
  topicPoints.value = topicData
  groupPoints.value = groupData
  topicOptions.value = [...new Set(topicData.map((p) => p.topic))]
  groupOptions.value = [...new Set(groupData.map((p) => p.consumerGroup))]
  // 默认选中前几个，避免首屏空白
  if (!selectedTopics.value.length) {
    selectedTopics.value = topicOptions.value.slice(0, 3)
  }
  if (!selectedGroups.value.length) {
    selectedGroups.value = groupOptions.value.slice(0, 3)
  }
  renderTopicChart()
  renderGroupChart()
}

function onResize() {
  topicChart.value?.resize()
  groupChart.value?.resize()
}

onMounted(() => {
  topicChart.value = echarts.init(topicChartRef.value)
  groupChart.value = echarts.init(groupChartRef.value)
  window.addEventListener('resize', onResize)
  loadAll()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  topicChart.value?.dispose()
  groupChart.value?.dispose()
})
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 16px;
}
.hint {
  color: #909399;
  font-size: 12px;
}
.chart-card {
  margin-top: 16px;
}
.chart-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.chart {
  height: 320px;
}
</style>
