package ru.practicum.stats.analyzer.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.stats.avro.ActionTypeAvro;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;
import ru.practicum.ewm.stats.avro.UserActionAvro;
import ru.practicum.ewm.stats.proto.RecommendedEventProto;
import ru.practicum.stats.analyzer.model.EventSimilarity;
import ru.practicum.stats.analyzer.model.EventSimilarityId;
import ru.practicum.stats.analyzer.model.UserInteraction;
import ru.practicum.stats.analyzer.model.UserInteractionId;
import ru.practicum.stats.analyzer.repository.EventSimilarityRepository;
import ru.practicum.stats.analyzer.repository.UserInteractionRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecommendationService {

    private static final int SIBLINGS_LIMIT = 20;

    private final UserInteractionRepository interactionRepository;
    private final EventSimilarityRepository similarityRepository;

    @Transactional
    public void saveInteraction(UserActionAvro action) {
        if (action == null || action.getActionType() == null) {
            return;
        }

        double weight = weightOf(action.getActionType());
        Instant timestamp = action.getTimestamp() != null ? action.getTimestamp() : Instant.now();
        UserInteractionId id = new UserInteractionId(action.getUserId(), action.getEventId());

        UserInteraction interaction = interactionRepository.findById(id).orElse(null);
        if (interaction == null) {
            interactionRepository.save(UserInteraction.builder()
                    .userId(action.getUserId())
                    .eventId(action.getEventId())
                    .rating(weight)
                    .timestamp(timestamp)
                    .build());
            return;
        }

        if (interaction.getRating() < weight) {
            interaction.setRating(weight);
        }
        interaction.setTimestamp(timestamp);
        interactionRepository.save(interaction);
    }

    @Transactional
    public void saveSimilarity(EventSimilarityAvro avro) {
        if (avro == null) {
            return;
        }

        long first = Math.min(avro.getEventA(), avro.getEventB());
        long second = Math.max(avro.getEventA(), avro.getEventB());
        EventSimilarityId id = new EventSimilarityId(first, second);
        Instant timestamp = avro.getTimestamp() != null ? avro.getTimestamp() : Instant.now();

        EventSimilarity similarity = similarityRepository.findById(id).orElse(null);
        if (similarity == null) {
            similarityRepository.save(EventSimilarity.builder()
                    .eventA(first)
                    .eventB(second)
                    .score((double) avro.getScore())
                    .timestamp(timestamp)
                    .build());
            return;
        }

        similarity.setScore((double) avro.getScore());
        similarity.setTimestamp(timestamp);
        similarityRepository.save(similarity);
    }

    public List<RecommendedEventProto> getSimilarEvents(long eventId, long userId, int limit) {
        List<EventSimilarity> siblings = findNotInteractedSiblings(List.of(eventId), userId, limit);
        return siblings.stream()
                .map(sim -> RecommendedEventProto.newBuilder()
                        .setEventId(opposite(sim, eventId))
                        .setScore(sim.getScore())
                        .build())
                .collect(Collectors.toList());
    }

    public List<RecommendedEventProto> getRecommendationsForUser(long userId, int maxResults) {
        if (maxResults <= 0) {
            return List.of();
        }

        List<UserInteraction> recent = findRecentUserInteractions(userId, maxResults);
        List<Long> baseEventIds = recent.stream()
                .map(UserInteraction::getEventId)
                .collect(Collectors.toList());
        if (baseEventIds.isEmpty()) {
            return List.of();
        }

        List<EventSimilarity> siblings = findNotInteractedSiblings(baseEventIds, userId, maxResults);
        List<RecommendedEventProto> result = new ArrayList<>();
        for (EventSimilarity similarity : siblings) {
            long candidateEventId = baseEventIds.contains(similarity.getEventA())
                    ? similarity.getEventB()
                    : similarity.getEventA();
            double predicted = predictRating(candidateEventId, userId);
            result.add(RecommendedEventProto.newBuilder()
                    .setEventId(candidateEventId)
                    .setScore(predicted)
                    .build());
        }
        return result;
    }

    public List<RecommendedEventProto> getInteractionsCount(List<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return List.of();
        }
        List<UserInteraction> interactions = interactionRepository.findByEventIdIn(eventIds);
        Map<Long, Double> sums = new HashMap<>();
        Set<Long> requested = new HashSet<>(eventIds);
        for (UserInteraction interaction : interactions) {
            if (!requested.contains(interaction.getEventId())) {
                continue;
            }
            sums.merge(interaction.getEventId(), interaction.getRating(), Double::sum);
        }
        return sums.entrySet().stream()
                .map(e -> RecommendedEventProto.newBuilder()
                        .setEventId(e.getKey())
                        .setScore(e.getValue())
                        .build())
                .collect(Collectors.toList());
    }

    private double predictRating(long eventId, long userId) {
        List<EventSimilarity> neighbors = findInteractedSiblings(eventId, userId, SIBLINGS_LIMIT);
        Map<Long, EventSimilarity> similarityByNeighbor = neighbors.stream()
                .collect(Collectors.toMap(sim -> opposite(sim, eventId), sim -> sim, (a, b) -> a));

        if (similarityByNeighbor.isEmpty()) {
            return 0.0;
        }

        List<UserInteraction> interactions = interactionRepository.findByUserIdAndEventIdIn(
                userId, similarityByNeighbor.keySet());
        Map<Long, Double> ratingByEvent = interactions.stream()
                .collect(Collectors.toMap(UserInteraction::getEventId, UserInteraction::getRating, (a, b) -> a));

        double weightedSum = 0.0;
        double similaritySum = 0.0;
        for (Map.Entry<Long, EventSimilarity> entry : similarityByNeighbor.entrySet()) {
            Double userRating = ratingByEvent.get(entry.getKey());
            if (userRating == null) {
                continue;
            }
            double score = entry.getValue().getScore();
            weightedSum += score * userRating;
            similaritySum += score;
        }

        if (similaritySum == 0.0) {
            return 0.0;
        }
        return weightedSum / similaritySum;
    }

    private List<UserInteraction> findRecentUserInteractions(long userId, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return interactionRepository.findByUserIdOrderByTimestampDesc(userId, PageRequest.of(0, limit));
    }

    private List<EventSimilarity> findInteractedSiblings(long eventId, long userId, int limit) {
        if (limit <= 0) {
            return List.of();
        }

        List<EventSimilarity> candidates = similarityRepository.findByEventAOrEventB(eventId, eventId).stream()
                .filter(sim -> similarTo(sim, eventId))
                .collect(Collectors.toList());
        if (candidates.isEmpty()) {
            return List.of();
        }

        Set<Long> candidateEventIds = candidates.stream()
                .map(sim -> opposite(sim, eventId))
                .collect(Collectors.toSet());
        Set<Long> interactedEventIds = interactionRepository.findByUserIdAndEventIdIn(userId, candidateEventIds).stream()
                .map(UserInteraction::getEventId)
                .collect(Collectors.toSet());

        return candidates.stream()
                .filter(sim -> interactedEventIds.contains(opposite(sim, eventId)))
                .sorted(Comparator.comparingDouble(EventSimilarity::getScore).reversed())
                .limit(limit)
                .collect(Collectors.toList());
    }

    private List<EventSimilarity> findNotInteractedSiblings(List<Long> baseEventIds, long userId, int limit) {
        if (baseEventIds == null || baseEventIds.isEmpty() || limit <= 0) {
            return List.of();
        }

        Set<Long> base = new HashSet<>(baseEventIds);
        List<EventSimilarity> candidates = similarityRepository.findByEventAInOrEventBIn(base, base).stream()
                .filter(sim -> containsIn(sim, base))
                .collect(Collectors.toList());
        if (candidates.isEmpty()) {
            return List.of();
        }

        Set<Long> candidateEventIds = candidates.stream()
                .map(sim -> oppositeCandidate(sim, base))
                .collect(Collectors.toSet());
        Set<Long> interactedEventIds = interactionRepository.findByUserIdAndEventIdIn(userId, candidateEventIds).stream()
                .map(UserInteraction::getEventId)
                .collect(Collectors.toSet());

        return candidates.stream()
                .filter(sim -> !interactedEventIds.contains(oppositeCandidate(sim, base)))
                .sorted(Comparator.comparingDouble(EventSimilarity::getScore).reversed())
                .limit(limit)
                .collect(Collectors.toList());
    }

    private long oppositeCandidate(EventSimilarity similarity, Set<Long> baseEventIds) {
        boolean aIsBase = baseEventIds.contains(similarity.getEventA());
        boolean bIsBase = baseEventIds.contains(similarity.getEventB());
        if (aIsBase && !bIsBase) {
            return similarity.getEventB();
        }
        if (!aIsBase && bIsBase) {
            return similarity.getEventA();
        }
        // Both sides are in the base history; treat either side as a non-recommendable candidate.
        return similarity.getEventA();
    }

    private boolean containsIn(EventSimilarity similarity, Set<Long> eventIds) {
        return eventIds.contains(similarity.getEventA()) || eventIds.contains(similarity.getEventB());
    }

    private boolean similarTo(EventSimilarity similarity, long eventId) {
        return similarity.getEventA() == eventId || similarity.getEventB() == eventId;
    }

    private long opposite(EventSimilarity similarity, long eventId) {
        return similarity.getEventA() == eventId ? similarity.getEventB() : similarity.getEventA();
    }

    private double weightOf(ActionTypeAvro actionType) {
        return switch (actionType) {
            case VIEW -> 0.4;
            case REGISTER -> 0.8;
            case LIKE -> 1.0;
        };
    }
}
