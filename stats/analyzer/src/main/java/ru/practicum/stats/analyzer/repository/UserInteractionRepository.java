package ru.practicum.stats.analyzer.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.practicum.stats.analyzer.model.UserInteraction;
import ru.practicum.stats.analyzer.model.UserInteractionId;

import java.util.Collection;
import java.util.List;

public interface UserInteractionRepository extends JpaRepository<UserInteraction, UserInteractionId> {

    List<UserInteraction> findByUserId(Long userId);

    List<UserInteraction> findByUserIdOrderByTimestampDesc(Long userId, Pageable pageable);

    List<UserInteraction> findByUserIdAndEventIdIn(Long userId, Collection<Long> eventIds);

    List<UserInteraction> findByEventIdIn(Collection<Long> eventIds);
}
