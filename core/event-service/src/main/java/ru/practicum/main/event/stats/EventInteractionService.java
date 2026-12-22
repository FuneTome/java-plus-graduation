package ru.practicum.main.event.stats;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.main.event.model.EventView;
import ru.practicum.main.event.repository.EventViewRepository;
import ru.practicum.main.exception.ConflictException;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class EventInteractionService {
    private final EventViewRepository eventViewRepository;
    private final RecommendationsClient recommendationsClient;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordView(long userId, long eventId) {
        if (!eventViewRepository.existsByUserIdAndEventId(userId, eventId)) {
            eventViewRepository.save(EventView.builder()
                    .userId(userId)
                    .eventId(eventId)
                    .viewedAt(LocalDateTime.now())
                    .build());
        }

        // Collector must see the action (idempotency/weight logic is on analyzer/collector side).
        try {
            recommendationsClient.collectView(userId, eventId);
        } catch (RuntimeException exception) {
            log.warn("Failed to send VIEW action to collector: userId={}, eventId={}, reason={}",
                    userId, eventId, exception.getMessage());
        }
    }

    public void recordLike(long userId, long eventId) {
        if (!eventViewRepository.existsByUserIdAndEventId(userId, eventId)) {
            // Requirement: validate that LIKE is only for events user has viewed.
            throw new ConflictException("User can like only viewed events");
        }
        recommendationsClient.collectLike(userId, eventId);
    }
}