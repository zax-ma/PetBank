package by.petbank.antifraud.gateway;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.*;

import java.time.Duration;

@Slf4j
@RequiredArgsConstructor
public class KafkaTelemetryDispatcher implements AutoCloseable{

    private final KafkaProducer<String, byte[]> producer;
    private final String telemetryTopic;

    public void sendAsync(String retailId, byte[] rawJsonBytes){
        ProducerRecord<String, byte[]> record = new ProducerRecord<>(telemetryTopic, retailId, rawJsonBytes);
        producer.send(record, (recordMetadata, e) -> {
            if(e != null) {
                log.error("Ошибка отправки телеметрии для пользователя: {}", retailId, e);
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
