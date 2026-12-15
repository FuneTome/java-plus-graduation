package ru.practicum.stats.analyzer.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;
import ru.practicum.ewm.stats.avro.UserActionAvro;

@Slf4j
@Service
@RequiredArgsConstructor
public class StatsConsumer {

    private final RecommendationService recommendationService;

    @KafkaListener(
            topics = "${analyzer.kafka.user-actions-topic:stats.user-actions.v1}",
            containerFactory = "userActionListenerFactory")
    public void consumeUserAction(UserActionAvro action) {
        log.debug("Received user action: userId={}, eventId={}, action={}",
                action != null ? action.getUserId() : null,
                action != null ? action.getEventId() : null,
                action != null ? action.getActionType() : null);
        recommendationService.saveInteraction(action);
    }

    @KafkaListener(
            topics = "${analyzer.kafka.similarities-topic:stats.events-similarity.v1}",
            containerFactory = "similarityListenerFactory")
    public void consumeSimilarity(EventSimilarityAvro similarity) {
        log.debug("Received similarity: {}-{} score={}",
                similarity != null ? similarity.getEventA() : null,
                similarity != null ? similarity.getEventB() : null,
                similarity != null ? similarity.getScore() : null);
        recommendationService.saveSimilarity(similarity);
    }
}
