package io.github.mqportal.consumer;

import io.github.mqportal.consumer.dto.ConsumeVerifyRequest;
import io.github.mqportal.consumer.dto.ConsumeVerifyResultVO;
import io.github.mqportal.consumer.service.ConsumerVerifyService;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.common.message.MessageExt;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ConsumerVerifyServiceTest {

    @Test
    void verifyShouldCollectMessagesAndShutdownGracefully() throws Exception {
        DefaultMQPushConsumer consumer = mock(DefaultMQPushConsumer.class);
        AtomicReference<MessageListenerConcurrently> listenerRef = new AtomicReference<>();
        doAnswer(invocation -> {
            listenerRef.set(invocation.getArgument(0));
            return null;
        }).when(consumer).registerMessageListener(any(MessageListenerConcurrently.class));

        ConsumerVerifyService service = new ConsumerVerifyService(group -> consumer);

        new Thread(() -> {
            try {
                Thread.sleep(300);
                listenerRef.get().consumeMessage(List.of(fakeMessage("k1", "hello-1", 2, 41L)), null);
                listenerRef.get().consumeMessage(List.of(fakeMessage("k2", "hello-2", 5, 42L)), null);
            } catch (Exception ignored) {
            }
        }).start();

        ConsumeVerifyRequest request = new ConsumeVerifyRequest();
        request.setTopic("ORDER_TOPIC");
        request.setGroup("GROUP_A");
        request.setTimeoutSeconds(5);
        ConsumeVerifyResultVO result = service.verify(request);

        verify(consumer).subscribe(eq("ORDER_TOPIC"), eq("*"));
        verify(consumer).start();
        verify(consumer).shutdown();
        assertEquals(2, result.getReceived());
        assertEquals("hello-1", result.getMessages().get(0).getBodyPreview());
        assertEquals(5, result.getMessages().get(1).getQueueId());
        assertEquals(42L, result.getMessages().get(1).getQueueOffset());
    }

    private MessageExt fakeMessage(String keys, String body, int queueId, long queueOffset) {
        MessageExt msg = new MessageExt();
        msg.setMsgId("ID-" + keys);
        msg.setKeys(keys);
        msg.setQueueId(queueId);
        msg.setQueueOffset(queueOffset);
        msg.setBody(body.getBytes(StandardCharsets.UTF_8));
        return msg;
    }
}
