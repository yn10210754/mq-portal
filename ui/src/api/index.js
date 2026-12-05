import request from './request'

export const authApi = {
  login: (username, password) => request.post('/auth/login', { username, password }),
  me: () => request.get('/auth/me'),
}

export const clusterApi = {
  overview: () => request.get('/cluster/overview'),
}

export const topicApi = {
  list: () => request.get('/topics'),
  detail: (topic) => request.get(`/topics/${encodeURIComponent(topic)}`),
  create: (body) => request.post('/topics', body),
  update: (topic, body) => request.put(`/topics/${encodeURIComponent(topic)}`, body),
  remove: (topic) => request.delete(`/topics/${encodeURIComponent(topic)}`),
}

export const consumerApi = {
  list: () => request.get('/consumer/groups'),
  detail: (group) => request.get(`/consumer/groups/${encodeURIComponent(group)}`),
  create: (body) => request.post('/consumer/groups', body),
  remove: (group) => request.delete(`/consumer/groups/${encodeURIComponent(group)}`),
  connections: (group, config) => request.get(`/consumer/groups/${encodeURIComponent(group)}/connections`, config),
  consumeStats: (group) => request.get(`/consumer/groups/${encodeURIComponent(group)}/consume-stats`),
  retryTopics: (group) => request.get(`/consumer/groups/${encodeURIComponent(group)}/retry-topics`),
  verify: (body) => request.post('/consumer/groups/verify', body),
}

export const messageApi = {
  send: (body) => request.post('/message/send', body),
  query: (params) => request.get('/message/query', { params }),
  byMsgId: (msgId, topic) => request.get(`/message/${encodeURIComponent(msgId)}`, { params: topic ? { topic } : {} }),
  resendDeadLetter: (body) => request.post('/message/dead-letter/resend', body),
  resetOffset: (body) => request.post('/message/reset-offset', body),
}

export const metricsApi = {
  series: (params) => request.get('/metrics/series', { params }),
}

export const auditApi = {
  logs: (params) => request.get('/audit/logs', { params }),
}
