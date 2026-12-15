package ru.practicum.main.event.stats;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.main.event.model.EventView;
import ru.practicum.main.event.repository.EventViewRepository;
import ru.practicum.main.exception.ConflictException;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class EventInteractionService {
    private final EventViewRepository eventViewRepository;
    private final RecommendationsClient recommendationsClient;

    @Transactional
    public void recordView(long userId, long eventId) {
        if (!eventViewRepository.existsByUserIdAndEventId(userId, eventId)) {
            eventViewRepository.save(EventView.builder()
                    .userId(userId)
                    .eventId(eventId)
                    .viewedAt(LocalDateTime.now())
                    .build());
        }
        // Collector must see the action (idempotency/weight logic is on analyzer/collector side).
        recommendationsClient.collectView(userId, eventId);
    }

    public void recordLike(long userId, long eventId) {
        if (!eventViewRepository.existsByUserIdAndEventId(userId, eventId)) {
            // Requirement: validate that LIKE is only for events user has viewed.
            throw new ConflictException("User can like only viewed events");
        }
        recommendationsClient.collectLike(userId, eventId);
    }
}
