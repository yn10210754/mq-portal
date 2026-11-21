# RocketMQ 学习笔记（Week 1）

> 2026-11-16 ~ 11-21，基于本地 kind 集群 + mq-portal 实操。
> 原则：每条都是亲手验证过的，附实验证据。

## 1. 架构四角色

- NameServer / Broker / Producer / Consumer 各自的职责：
nameserver是注册中心，每10s扫描注册上来的broker的健康状态
broker是消息存储组件，负责分配队列和存储消费
producer是发送客户端：会轮询有写权限的broker队列，按队列顺序写入
consumer是消费客户端：会按消费位点进行消费，需要提交进度，否则会反复消费
  - （你的理解）
- 路由请求链路：Producer/Consumer 先问谁、再连谁？  先问 NameServer 拿路由，再直连 Broker
- 心跳机制：broker 每 _30_ 秒上报，NameServer 超过 _120_ 秒没收到就剔除
- 实验证据：`kubectl -n rocketmq logs deploy/nameserver` 里看到的注册日志

## 2. Topic 与 Queue 模型

- topic 是逻辑概念，queue 是物理分片；queue 数 = 消费组最大并行度（为什么？）
- 生产者默认 _轮询_ 策略把消息铺到各队列
- 自动创建的 topic 默认 _4_ 个队列（`defaultTopicQueueNums`），生产环境应关闭自动创建（`autoCreateTopicEnable=false`），为什么？
不能自己控制队列数
- 实验证据：`mqadmin topicStatus` 输出对比

## 3. 消息存储三层结构

- commitlog：（特点：__顺序_ 写、预分配 _1G大小__、全 topic 共用——为什么共用？）顺序写快很多，一直追加到队列尾部是O（1），如果分topic，会有很多小文件变随机写
- consumequeue：（每条记录 _20_ 字节，内容：物理偏移 + 大小 + tags 哈希；作用：逻辑偏移 → 物理位置）
- index：（支撑按 key 查询）
- 目录证据：`~/store/` 下的三层结构截图/ls 输出

## 4. 消费模型与 Offset

- 消息消费后不删除，按 _fileReservedTime_ 过期清理（我的集群配置：48h）
- 消费组是订阅单位；组间隔离（各记各的 offset），组内竞争（集群模式）
- **消费 ≠ 提交**：offset 由消费者异步提交（默认 5s 一次 + 关闭时），→ at-least-once → 消费端必须幂等
- 踩坑证据：命令行消费者反复从头消费，因为    没有提交offset

## 5. 堆积、重试与位点重置

- 堆积 = Broker Offset − Consumer Offset（consumerProgress 的 Diff 列）
- 重试链路：消费失败 → `%RETRY%组名`（延迟递增，16 级）→ 仍失败 → `%DLQ%组名`（死信，人工处理）
- 位点重置：把组的 offset 拨回某个时间点 → 消息重放。前提：_ 该组已有提交过的 offset__（我踩的坑：5.1.4 需要 broker 配置 `useServerSideResetOffset=true` 走服务端直写，否则要求消费者在线）
- 排障三板斧（自创口诀）：路由 → 注册 → 账本

## 6. 主从与刷盘

- brokerRole：SYNC_MASTER / ASYNC_MASTER / SLAVE 的取舍
- flushDiskType：SYNC_FLUSH / ASYNC_FLUSH 的取舍
- 主挂后 slave 能干嘛不能干嘛（读 vs 写）；5.x 的自动选主方案叫什么    叫Dledger
- 可靠性是端到端的：broker 配置 + _发送端兜底__ + _消费端幂等__ + 对账
- 我的集群是双异步，意味着哪两个丢消息窗口？
机器断电丢pagecache、broker-master宕机未同步

## 7. 部署运维经验（K8s 相关）

- kind 集群的坑：宿主机端口映射可能丢失（症状与处理）
- hostNetwork + 滚动更新 = 端口冲突 CrashLoopBackOff → 解法：_ Deployment 改 Recreate 策略__
- 容器存储是临时的 → PVC 持久化（我的修复 commit：3ee2440）
- RocketMQ 资源的"懒创建"哲学：_需要自己创建重试topic__（例子：%RETRY% topic）

## 本周金句（面试可直接用）

- （挑三条你觉得最能讲的，用自己的话写）
 MQ 的可靠性是账本来的，不是删除来的
