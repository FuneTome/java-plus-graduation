package ru.practicum.stats.aggregator.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Order(-1)
@RequiredArgsConstructor
public class AggregatorStateRecovery implements ApplicationRunner {

    private static final String RECOVERY_CONTAINER_ID = "aggregatorStateRecovery";

    private final KafkaListenerEndpointRegistry registry;

    @Override
    public void run(ApplicationArguments args) {
        MessageListenerContainer container = registry.getListenerContainer(RECOVERY_CONTAINER_ID);
        if (container == null) {
            log.warn("Aggregator recovery container '{}' was not found", RECOVERY_CONTAINER_ID);
            return;
        }
        container.start();
        log.info("Aggregator state is being rebuilt from Kafka topic before live processing");
    }
}
