# RocketMQ 运维命令速查表（mqadmin cheat sheet）

> 本文件所有命令都在本地 kind 集群实测过。
> 本机固定前缀（进入 broker pod 执行）：
> `kubectl -n rocketmq exec deploy/broker -- sh /home/rocketmq/rocketmq-5.1.4/bin/mqadmin <子命令> -n 127.0.0.1:9876 ...`
> PowerShell 里过滤用 `findstr` 不是 `grep`；Git Bash 里路径加 `MSYS_NO_PATHCONV=1` 前缀防路径被转换。

## 路由与拓扑（查 NameServer）

```bash
# 集群拓扑 + broker 运行统计（TPS、版本、上线时间）
mqadmin clusterList -n 127.0.0.1:9876

# 某 topic 的路由（在哪些 broker、读写队列数、perm）
mqadmin topicRoute -n 127.0.0.1:9876 -t ORDER_TOPIC

# 全部 topic 列表
mqadmin topicList -n 127.0.0.1:9876
```

## Topic 管理（写 broker master）

```bash
# 各队列 offset 水位（Min/Max/最后写入时间）
mqadmin topicStatus -n 127.0.0.1:9876 -t ORDER_TOPIC

# 手动建/改 topic（-b 指定 broker；-r/-w 读写队列数；-p 权限 6=RW 4=R 2=W）
mqadmin updateTopic -n 127.0.0.1:9876 -b 127.0.0.1:10911 -t MY_TOPIC -r 8 -w 8

# 删 topic（CLI 一条命令内部会同时清 broker 数据和 nameserver 路由；
# mq-portal 在 Java 侧分两步调 API：deleteTopicInBroker + deleteTopicInNameServer）
mqadmin deleteTopic -n 127.0.0.1:9876 -c DefaultCluster -t MY_TOPIC
```

## 消费组（broker 侧）

```bash
# 消费进度：Broker Offset / Consumer Offset / Diff（堆积量）
mqadmin consumerProgress -n 127.0.0.1:9876 -g GROUP_A

# 消费者连接与订阅关系（谁在线、订了什么）
mqadmin consumerStatus -n 127.0.0.1:9876 -g GROUP_A

# 建/改消费组
mqadmin updateSubGroup -n 127.0.0.1:9876 -b 127.0.0.1:10911 -g GROUP_X

# 位点重置（拨回某时间点；-f true 强写；5.1.4 需要 broker 开 useServerSideResetOffset=true 才能离线重置）
mqadmin resetOffsetByTime -n 127.0.0.1:9876 -t ORDER_TOPIC -g GROUP_A -s 1699999999999 -f true
```

## 消息操作

```bash
# 按 key 查消息（走 index）
mqadmin queryMsgByKey -n 127.0.0.1:9876 -t ORDER_TOPIC -k fail-0

# 按 msgId 查详情（含消息体）
mqadmin queryMsgById -n 127.0.0.1:9876 -i <msgId>

# 按 offset 直接查某队列
mqadmin queryMsgByOffset -b broker-a -i 0 -o 42 -t ORDER_TOPIC

# 命令行发消息（压测/造数据用）
mqadmin sendMessage -n 127.0.0.1:9876 -t ORDER_TOPIC -p "hello" -k test-key

# 命令行消费（野路子验证，注意：不提交 offset）
mqadmin consumeMessage -n 127.0.0.1:9876 -t ORDER_TOPIC -g GROUP_A
```

## Broker 自身

```bash
# 查看 broker 全部配置（找 useServerSideResetOffset 这类开关）
mqadmin getBrokerConfig -n 127.0.0.1:9876 -b 127.0.0.1:10911

# 运行时统计（put/tps、page cache、延迟分布）
mqadmin brokerStatus -n 127.0.0.1:9876 -b 127.0.0.1:10911
```

## 本周实测踩坑记录

| 现象 | 原因 | 解法 |
|------|------|------|
| `No topic route info: %RETRY%GROUP_X` | 重试 topic 懒创建，组从未被真实消费者注册 | 先跑一次真实消费，或手动 `updateTopic -t %RETRY%GROUP_X` |
| `THe consumer group not exist`（文案误导） | 该组从未提交过 offset（账本为空） | 先让真实消费者消费并提交 |
| `Consumer not online` 位点重置失败 | 5.1.4 老路径要求消费者在线 | broker.conf 加 `useServerSideResetOffset=true` |
| 组配置 retryMaxTimes 不生效 | 并发消费的重试上限由客户端 maxReconsumeTimes 决定 | `consumer.setMaxReconsumeTimes(n)` |
