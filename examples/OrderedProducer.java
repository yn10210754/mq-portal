import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.MessageQueueSelector;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageQueue;

import java.nio.charset.StandardCharsets;
import java.util.List;

public class OrderedProducer {
    public static void main(String[] args) throws Exception {
        DefaultMQProducer producer = new DefaultMQProducer("order-producer");
        producer.setNamesrvAddr("127.0.0.1:9876");
        producer.start();

        String[] orderIds = {"ORDER-1001", "ORDER-1002", "ORDER-1003"};
        String[] steps = {"CREATE", "PAY", "SHIP", "DONE"};

        MessageQueueSelector selector = (mqs, msg, arg) -> {
            int index = Math.abs(arg.hashCode()) % mqs.size();
            return mqs.get(index);
        };

        for (String orderId : orderIds) {
            for (int i = 0; i < steps.length; i++) {
                String body = orderId + "#" + steps[i];
                Message msg = new Message("TRADE_ORDER_TOPIC", null, orderId + "-" + i,
                        body.getBytes(StandardCharsets.UTF_8));
                var result = producer.send(msg, selector, orderId);
                System.out.println(body + " -> queueId=" + result.getMessageQueue().getQueueId()
                        + " queueOffset=" + result.getQueueOffset());
            }
        }
        producer.shutdown();
        System.out.println("done");
    }
}
