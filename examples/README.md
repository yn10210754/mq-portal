# examples/ — RocketMQ 机制实验脚本

这些脚本不是工程代码，是**学习 RocketMQ 机制时用的实验道具**（不进打包，独立 javac/java 运行）。
每个脚本对应一次实测实验，结论见 `docs/rocketmq-week1-notes.md` 和 `docs/mqadmin-cheatsheet.md`。

| 脚本 | 实验 | 观察点 |
|------|------|--------|
| `OrderedProducer.java` | 分区有序生产：MessageQueueSelector 按订单号选队列 | 同订单号 → 同队列，queueOffset 按序递增 |
| `OrderedConsumer.java` | 有序消费：MessageListenerOrderly | 队列内严格 CREATE→PAY→SHIP→DONE，跨队列交错 |
| `FailConsumer.java` | 重试与死信：永远返回 RECONSUME_LATER | reconsumeTimes 递增、延迟 10s/30s/1m、最终进 %DLQ% |
| `TxProducer.java` | 事务消息：三种本地事务结局 | COMMIT 可见 / ROLLBACK 丢弃 / UNKNOW 等 broker 回查 |

## 运行方式

```bash
# 编译（classpath 从 mq-portal 的依赖里来）
cd mq-portal
mvn -q dependency:build-classpath -Dmdep.outputFile=/tmp/cp.txt
javac -cp "$(cat /tmp/cp.txt)" -d /tmp examples/TxProducer.java

# 运行
java -cp "/tmp;$(cat /tmp/cp.txt)" TxProducer
```

> 需要集群在跑：`kubectl -n rocketmq get pods` 确认 broker/nameserver Running。
> Windows 注意：java 的 classpath 分隔符是分号，Git Bash 的 /tmp 要给 Windows 风格路径。
