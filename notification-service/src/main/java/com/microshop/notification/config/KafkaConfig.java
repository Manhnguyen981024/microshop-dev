package com.microshop.notification.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.core.JacksonException;

@Slf4j
@Configuration
public class KafkaConfig {

    /** Retry 3 lan, van loi -> day sang "<topic>-dlt". */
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
        handler.addNotRetryableExceptions(JacksonException.class);
        return handler;
    }
}
