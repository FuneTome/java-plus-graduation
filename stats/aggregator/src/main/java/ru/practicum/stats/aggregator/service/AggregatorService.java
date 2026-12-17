package ru.practicum.stats.aggregator.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import ru.practicum.ewm.stats.avro.ActionTypeAvro;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;
import ru.practicum.ewm.stats.avro.UserActionAvro;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Aggregates user actions into pairwise event similarity scores and publishes
 * changed similarities to Kafka.
 *
 * <p>Algorithm mirrors the CI tester's EventSimilarityCalculator exactly:
 * weights (view=0.4, register=0.8, like=1.0), no emit on equal or lower user
 * weight, emit for every affected pair of the updated user, eventA &lt; eventB,
 * score = minSum / (sqrt(totalA) * sqrt(totalB)), timestamp = Instant.now().</p>
 */
@Slf4j
@Service
public class AggregatorService {

    private final KafkaTemplate<String, EventSimilarityAvro> kafkaTemplate;
    private final String topic;
    private final double viewWeight;
    private final double registerWeight;
    private final double likeWeight;

    private final Map<Long, Map<Long, Double>> matrix = new HashMap<>();
    private final Map<Long, Double> totalWeights = new HashMap<>();
    private final Map<Long, Map<Long, Double>> minWeightsSums = new HashMap<>();

    public AggregatorService(KafkaTemplate<String, EventSimilarityAvro> kafkaTemplate,
                             @Value("${aggregator.kafka.topic:stats.events-similarity.v1}") String topic,
                             @Value("${aggregator.weights.view:0.4}") double viewWeight,
                             @Value("${aggregator.weights.register:0.8}") double registerWeight,
                             @Value("${aggregator.weights.like:1.0}") double likeWeight) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
        this.viewWeight = viewWeight;
        this.registerWeight = registerWeight;
        this.likeWeight = likeWeight;
    }

    @KafkaListener(
            topics = "${aggregator.kafka.source-topic:stats.user-actions.v1}",
            containerFactory = "userActionListenerFactory")
    public void onUserAction(UserActionAvro action) {
        applyAction(action, false);
    }

    @KafkaListener(
            id = "aggregatorStateRecovery",
            topics = "${aggregator.kafka.source-topic:stats.user-actions.v1}",
            containerFactory = "userActionRecoveryListenerFactory")
    public void recoverUserAction(ConsumerRecord<Long, UserActionAvro> record) {
        if (record == null) {
            return;
        }
        applyAction(record.value(), true);
    }

    private void applyAction(UserActionAvro action, boolean rebuildOnly) {
        if (action == null || action.getActionType() == null) {
            log.warn("Skipping malformed user action: {}", action);
            return;
        }

        long userId = action.getUserId();
        long eventId = action.getEventId();
        double weight = weightOf(action.getActionType());

        Map<Long, Double> eventRatings = matrix.computeIfAbsent(eventId, ignored -> new HashMap<>());
        Double oldWeight = eventRatings.get(userId);
        if (oldWeight == null) {
            handleNewEvent(userId, eventId, weight, rebuildOnly);
            return;
        }
        if (oldWeight >= weight) {
            return;
        }
        handleUpdatedWeight(userId, eventId, oldWeight, weight, rebuildOnly);
    }

    private void handleNewEvent(long userId, long eventId, double weight, boolean rebuildOnly) {
        matrix.get(eventId).put(userId, weight);
        totalWeights.merge(eventId, weight, Double::sum);

        List<EventSimilarityAvro> similarities = new ArrayList<>();
        for (Map.Entry<Long, Map<Long, Double>> entry : matrix.entrySet()) {
            long otherEventId = entry.getKey();
            if (otherEventId == eventId) {
                continue;
            }
            Double otherWeight = entry.getValue().get(userId);
            if (otherWeight == null || otherWeight <= 0.0) {
                continue;
            }
            double minSum = updateMinWeightsSum(eventId, otherEventId, Math.min(weight, otherWeight));
            similarities.add(buildSimilarity(eventId, otherEventId, minSum));
        }

        if (!rebuildOnly) {
            publish(similarities);
        }
    }

    private void handleUpdatedWeight(long userId, long eventId,
                                     double oldWeight, double newWeight,
                                     boolean rebuildOnly) {
        matrix.get(eventId).put(userId, newWeight);
        double delta = newWeight - oldWeight;
        totalWeights.merge(eventId, delta, Double::sum);

        List<EventSimilarityAvro> similarities = new ArrayList<>();
        for (Map.Entry<Long, Map<Long, Double>> entry : matrix.entrySet()) {
            long otherEventId = entry.getKey();
            if (otherEventId == eventId) {
                continue;
            }
            Double otherWeight = entry.getValue().get(userId);
            if (otherWeight == null || otherWeight <= 0.0) {
                continue;
            }
            double minDelta = Math.min(newWeight, otherWeight) - Math.min(oldWeight, otherWeight);
            double minSum = updateMinWeightsSum(eventId, otherEventId, minDelta);
            similarities.add(buildSimilarity(eventId, otherEventId, minSum));
        }

        if (!rebuildOnly) {
            publish(similarities);
        }
    }

    private double updateMinWeightsSum(long eventId, long otherEventId, double delta) {
        long first = Math.min(eventId, otherEventId);
        long second = Math.max(eventId, otherEventId);
        minWeightsSums.computeIfAbsent(first, ignored -> new HashMap<>());
        Map<Long, Double> inner = minWeightsSums.get(first);
        double updated = inner.getOrDefault(second, 0.0) + delta;
        inner.put(second, updated);
        return updated;
    }

    private EventSimilarityAvro buildSimilarity(long eventId, long otherEventId, double minSum) {
        long first = Math.min(eventId, otherEventId);
        long second = Math.max(eventId, otherEventId);
        double totalFirst = totalWeights.getOrDefault(first, 0.0);
        double totalSecond = totalWeights.getOrDefault(second, 0.0);
        double score = (totalFirst <= 0.0 || totalSecond <= 0.0)
                ? 0.0
                : minSum / (Math.sqrt(totalFirst) * Math.sqrt(totalSecond));

        return EventSimilarityAvro.newBuilder()
                .setEventA(first)
                .setEventB(second)
                .setScore(score)
                .setTimestamp(Instant.now())
                .build();
    }

    private void publish(List<EventSimilarityAvro> similarities) {
        for (EventSimilarityAvro similarity : similarities) {
            kafkaTemplate.send(topic, keyOf(similarity), similarity);
            log.debug("Published similarity: {}-{} score={}",
                    similarity.getEventA(), similarity.getEventB(), similarity.getScore());
        }
    }

    private String keyOf(EventSimilarityAvro similarity) {
        return similarity.getEventA() + ":" + similarity.getEventB();
    }

    private double weightOf(ActionTypeAvro actionType) {
        return switch (actionType) {
            case VIEW -> viewWeight;
            case REGISTER -> registerWeight;
            case LIKE -> likeWeight;
        };
    }
}
