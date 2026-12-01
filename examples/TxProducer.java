import org.apache.rocketmq.client.producer.LocalTransactionState;
import org.apache.rocketmq.client.producer.TransactionListener;
import org.apache.rocketmq.client.producer.TransactionMQProducer;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;

import java.nio.charset.StandardCharsets;

public class TxProducer {
    public static void main(String[] args) throws Exception {
        TransactionMQProducer producer = new TransactionMQProducer("tx-producer");
        producer.setNamesrvAddr("127.0.0.1:9876");

        producer.setTransactionListener(new TransactionListener() {
            @Override
            public LocalTransactionState executeLocalTransaction(Message msg, Object arg) {
                String keys = msg.getKeys();
                System.out.println("executeLocalTransaction: " + keys);
                if ("tx-ok".equals(keys)) return LocalTransactionState.COMMIT_MESSAGE;
                if ("tx-bad".equals(keys)) return LocalTransactionState.ROLLBACK_MESSAGE;
                return LocalTransactionState.UNKNOW;
            }

            @Override
            public LocalTransactionState checkLocalTransaction(MessageExt msg) {
                System.out.println(">>> checkLocalTransaction (broker 回查): " + msg.getKeys() + " -> COMMIT");
                return LocalTransactionState.COMMIT_MESSAGE;
            }
        });

        producer.start();
        for (String keys : new String[]{"tx-ok", "tx-bad", "tx-slow"}) {
            Message msg = new Message("TX_TOPIC", null, keys,
                    ("payload of " + keys).getBytes(StandardCharsets.UTF_8));
            var result = producer.sendMessageInTransaction(msg, null);
            System.out.println("sent " + keys + " sendStatus=" + result.getSendStatus());
        }
        System.out.println("all sent, waiting for check-back...");
        Thread.sleep(90000);
        producer.shutdown();
        System.out.println("shutdown done");
    }
}
