package ru.practicum.stats.aggregator.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.PartitionInfo;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.LongDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.stereotype.Component;
import ru.practicum.ewm.stats.avro.UserActionAvro;
import ru.practicum.kafka.deserializer.UserActionDeserializer;
import ru.practicum.stats.aggregator.service.AggregatorService;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Component
@Order(-1)
@RequiredArgsConstructor
public class AggregatorStateRecovery implements ApplicationRunner {

    private static final Duration POLL_TIMEOUT = Duration.ofSeconds(1);
    private static final long EMPTY_POLLS_LIMIT = 5;
    private static final String LIVE_CONTAINER_ID = "aggregatorUserActions";

    private final AggregatorService aggregatorService;
    private final KafkaListenerEndpointRegistry registry;

    @Value("${spring.kafka.bootstrap-servers:localhost:9092}")
    private String bootstrapServers;

    @Value("${aggregator.kafka.source-topic:stats.user-actions.v1}")
    private String sourceTopic;

    @Value("${aggregator.kafka.consumer-group:aggregator-user-actions}")
    private String consumerGroup;

    @Override
    public void run(ApplicationArguments args) {
        long rebuilt;
        try {
            rebuilt = rebuildFromCommittedOffsets();
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Aggregator state rebuild failed; refusing to start live consumer with incomplete state", e);
        }

        log.info("Aggregator state rebuild completed from topic {} ({} records replayed)", sourceTopic, rebuilt);

        MessageListenerContainer container = registry.getListenerContainer(LIVE_CONTAINER_ID);
        if (container == null) {
            throw new IllegalStateException("Aggregator live listener container '" + LIVE_CONTAINER_ID + "' not found");
        }
        container.start();
        log.info("Aggregator live consumer started after state rebuild");
    }

    private long rebuildFromCommittedOffsets() {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, LongDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, UserActionDeserializer.class.getName());
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        try (Consumer<Long, UserActionAvro> consumer = new org.apache.kafka.clients.consumer.KafkaConsumer<>(props)) {
            List<PartitionInfo> partitions = consumer.partitionsFor(sourceTopic);
            if (partitions == null || partitions.isEmpty()) {
                return 0;
            }

            List<TopicPartition> topicPartitions = partitions.stream()
                    .map(p -> new TopicPartition(p.topic(), p.partition()))
                    .collect(Collectors.toList());

            Map<TopicPartition, OffsetAndMetadata> committed = readCommittedOffsets(topicPartitions);
            if (committed.isEmpty()) {
                // Fresh run: no committed offsets means no previously processed state to rebuild.
                return 0;
            }

            consumer.assign(topicPartitions);
            Map<TopicPartition, Long> beginningOffsets = consumer.beginningOffsets(topicPartitions);

            Map<TopicPartition, Long> rebuildTo = new HashMap<>();
            for (TopicPartition tp : topicPartitions) {
                OffsetAndMetadata meta = committed.get(tp);
                long committedOffset = meta != null ? meta.offset() : beginningOffsets.getOrDefault(tp, 0L);
                long begin = beginningOffsets.getOrDefault(tp, 0L);
                if (committedOffset > begin) {
                    rebuildTo.put(tp, committedOffset);
                    consumer.seek(tp, begin);
                }
            }

            if (rebuildTo.isEmpty()) {
                return 0;
            }

            long processed = 0;
            long emptyPolls = 0;
            while (!isCaughtUp(consumer, rebuildTo)) {
                ConsumerRecords<Long, UserActionAvro> records = consumer.poll(POLL_TIMEOUT);
                if (records.isEmpty()) {
                    emptyPolls++;
                    if (emptyPolls >= EMPTY_POLLS_LIMIT) {
                        break;
                    }
                    continue;
                }
                emptyPolls = 0;
                for (ConsumerRecord<Long, UserActionAvro> record : records) {
                    long target = rebuildTo.getOrDefault(new TopicPartition(record.topic(), record.partition()), Long.MIN_VALUE);
                    if (record.offset() >= target) {
                        continue;
                    }
                    aggregatorService.rebuildState(record.value());
                    processed++;
                }
            }

            return processed;
        }
    }

    private Map<TopicPartition, OffsetAndMetadata> readCommittedOffsets(List<TopicPartition> topicPartitions) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, consumerGroup);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, LongDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, UserActionDeserializer.class.getName());
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");

        try (Consumer<Long, UserActionAvro> consumer = new org.apache.kafka.clients.consumer.KafkaConsumer<>(props)) {
            Map<TopicPartition, OffsetAndMetadata> committed = consumer.committed(new HashSet<>(topicPartitions));
            if (committed == null) {
                return Map.of();
            }
            return committed.entrySet().stream()
                    .filter(e -> e.getValue() != null)
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        }
    }

    private boolean isCaughtUp(Consumer<Long, UserActionAvro> consumer, Map<TopicPartition, Long> rebuildTo) {
        for (Map.Entry<TopicPartition, Long> entry : rebuildTo.entrySet()) {
            long position = consumer.position(entry.getKey());
            if (position < entry.getValue()) {
                return false;
            }
        }
        return true;
    }
}
