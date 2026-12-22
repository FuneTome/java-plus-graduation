package ru.practicum.main.event.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.practicum.main.event.model.EventView;

public interface EventViewRepository extends JpaRepository<EventView, Long> {
    boolean existsByUserIdAndEventId(Long userId, Long eventId);
}
