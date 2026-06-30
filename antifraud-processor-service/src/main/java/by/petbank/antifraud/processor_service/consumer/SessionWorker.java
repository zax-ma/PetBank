package by.petbank.antifraud.processor_service.consumer;

import io.lettuce.core.api.StatefulRedisConnection;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.KafkaProducer;
import tools.jackson.databind.ObjectMapper;


public class SessionWorker {
    private final StatefulRedisConnection<String, String> redisConnection;
    private final KafkaProducer<String, byte[]> producer; // Отправляем byte[] для скорости
    private final ObjectMapper mapper;

    public SessionWorker(StatefulRedisConnection<String, String> redisConnection, KafkaProducer<String, byte[]> producer) {
        this.redisConnection = redisConnection;
        this.producer = producer;

        // Оптимизируем Jackson с помощью Blackbird (замена Afterburner под новые Java)
        this.mapper = (ObjectMapper) new ObjectMapper().registeredModules();
    }

    public void processEvent(ConsumerRecord<String, byte[]> record) {
        try {
            // 1. Быстро парсим входящий JSON от мобилки из байт-массива
            MobileActionRaw mobileData = mapper.readValue(record.value(), MobileActionRaw.class);
            String retailId = mobileData.retailId();

            RedisCommands<String, String> redis = redisConnection.sync();
            String sessionKey = "session:" + mobileData.sessionId();

            // 2. Параллельно обогащаем/обновляем профиль в Redis (время входа, устройство)
            // Используем транзакцию или пайплайн Redis, если полей много
            redis.hset(sessionKey, Map.of(
                    "deviceId", mobileData.deviceId(),
                    "isEmulator", String.valueOf(mobileData.isEmulator()),
                    "lastIp", mobileData.ip()
            ));
            redis.expire(sessionKey, 1800); // 30 мин TTL

            // 3. Создаем финальный плоский или вложенный JSON для ML
            // Мы можем просто добавить метаданные из Redis в существующий объект или отправить как есть,
            // если мобилка и так присылает всё необходимое.
            byte[] payloadToSend = mapper.writeValueAsBytes(mobileData);

            // 4. Отправляем в Kafka. Ключ = retailId (гарантирует строгий порядок для юзера)
            producer.send(new ProducerRecord<>("enriched-actions", retailId, payloadToSend));

        } catch (Exception e) {
            System.err.println("Ошибка парсинга или обработки: " + e.getMessage());
        }
    }
}
