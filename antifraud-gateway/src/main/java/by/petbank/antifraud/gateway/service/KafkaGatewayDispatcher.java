package by.petbank.antifraud.gateway.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.*;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class KafkaGatewayDispatcher implements AutoCloseable{

    private final KafkaProducer<String, byte[]> producer;

    public void sendAsync(String topic, String retailId, byte[] rawJsonBytes){
        ProducerRecord<String, byte[]> record = new ProducerRecord<>(topic, retailId, rawJsonBytes);
        record.headers().add("x-retail-id", retailId.getBytes(StandardCharsets.UTF_8));
        producer.send(record, (recordMetadata, e) -> {
            if(e != null) {
                log.error("Ошибка отправки в топик {} для пользователя: {}", topic, retailId, e);
            } else {
                if(log.isTraceEnabled()) {
                    log.trace("Телеметрия успешно передана в Кафку. Топик: {}, Партиция: {}, Офсет: {}",
                            recordMetadata.topic(), recordMetadata.partition(), recordMetadata.offset());
                }
            }
        });
    }

    @Override
    public void close() throws Exception {
        if(producer != null){
            producer.close(Duration.ofSeconds(5));
        }
    }
}
