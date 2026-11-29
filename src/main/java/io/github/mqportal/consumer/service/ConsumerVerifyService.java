package io.github.mqportal.consumer.service;

import io.github.mqportal.common.BizException;
import io.github.mqportal.config.RocketMqProperties;
import io.github.mqportal.consumer.dto.ConsumeVerifyRequest;
import io.github.mqportal.consumer.dto.ConsumeVerifyResultVO;
import io.github.mqportal.consumer.dto.VerifiedMessageVO;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.message.MessageExt;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Function;

@Service
public class ConsumerVerifyService {

    private static final int BODY_PREVIEW_MAX = 500;

    private final Function<String, DefaultMQPushConsumer> consumerFactory;

    @org.springframework.beans.factory.annotation.Autowired
    public ConsumerVerifyService(RocketMqProperties properties) {
        this(group -> {
            DefaultMQPushConsumer consumer = new DefaultMQPushConsumer(group);
            consumer.setNamesrvAddr(properties.getNamesrvAddr());
            consumer.setInstanceName("verify-" + UUID.randomUUID());
            consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
            return consumer;
        });
    }

    public ConsumerVerifyService(Function<String, DefaultMQPushConsumer> consumerFactory) {
        this.consumerFactory = consumerFactory;
    }

    public ConsumeVerifyResultVO verify(ConsumeVerifyRequest request) {
        DefaultMQPushConsumer consumer = consumerFactory.apply(request.getGroup());
        BlockingQueue<MessageExt> received = new LinkedBlockingQueue<>();
        long start = System.currentTimeMillis();
        try {
            consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
                received.addAll(msgs);
                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            });
            consumer.subscribe(request.getTopic(), "*");
            consumer.start();
            long deadline = start + request.getTimeoutSeconds() * 1000L;
            while (System.currentTimeMillis() < deadline && received.size() < request.getMaxMessages()) {
                Thread.sleep(200);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(500, "consume verify interrupted");
        } catch (Exception e) {
            throw new BizException(500, "consume verify failed: " + e.getMessage());
        } finally {
            consumer.shutdown();
        }

        List<VerifiedMessageVO> messages = new ArrayList<>();
        received.stream().limit(request.getMaxMessages()).forEach(msg -> messages.add(toVO(msg)));
        ConsumeVerifyResultVO result = new ConsumeVerifyResultVO();
        result.setReceived(messages.size());
        result.setElapsedMs(System.currentTimeMillis() - start);
        result.setMessages(messages);
        return result;
    }

    private VerifiedMessageVO toVO(MessageExt msg) {
        VerifiedMessageVO vo = new VerifiedMessageVO();
        vo.setMsgId(msg.getMsgId());
        vo.setKeys(msg.getKeys());
        vo.setQueueId(msg.getQueueId());
        vo.setQueueOffset(msg.getQueueOffset());
        String body = msg.getBody() == null ? "" : new String(msg.getBody(), StandardCharsets.UTF_8);
        vo.setBodyPreview(body.length() <= BODY_PREVIEW_MAX ? body : body.substring(0, BODY_PREVIEW_MAX));
        return vo;
    }
}
