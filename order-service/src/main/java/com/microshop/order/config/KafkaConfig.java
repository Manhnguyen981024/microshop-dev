package com.microshop.order.config;

import com.microshop.order.event.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.core.JacksonException;

@Slf4j
@Configuration
public class KafkaConfig {

    /** order-service SO HUU topic order-events -> tu tao (3 partition). Kafka tat auto-create topic. */
    @Bean
    NewTopic orderEventsTopic() {
        return TopicBuilder.name(Topics.ORDER_EVENTS).partitions(3).replicas(1).build();
    }

    /** Xu ly loi listener: retry 3 lan (cach 1s), van loi -> day sang topic "<ten-topic>-dlt" de dieu tra sau. */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> template) {
        var recoverer = new DeadLetterPublishingRecoverer(template,
                (record, ex) -> {
                    log.error("action=KAFKA_SEND_TO_DLT topic={} partition={} offset={} key={} dltTopic={} error=\"{}\"",
                            record.topic(), record.partition(), record.offset(), record.key(),
                            record.topic() + "-dlt", ex.getMessage());
                    return new TopicPartition(record.topic() + "-dlt", -1);
                });
        var handler = new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3));
        handler.addNotRetryableExceptions(JacksonException.class);   // JSON hong: retry vo ich
        return handler;
    }
}
