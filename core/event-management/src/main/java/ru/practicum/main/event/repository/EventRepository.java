package ru.practicum.main.event.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.practicum.dto.EventState;
import ru.practicum.main.event.model.Event;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {
    @SuppressWarnings("all")
    @Query("""
            SELECT e
            FROM Event e
            WHERE e.initiator = :userId
            ORDER BY e.id ASC
            """)
    List<Event> findByInitiatorId(@Param("userId") Long userId,
                                  Pageable pageable);

    Optional<Event> findByIdAndInitiator(Long id, Long initiatorId);

    @Query("select count(e) from Event e where e.category = :catId")
    long countEventBySelectCategory(@Param("catId") long catId);

    boolean existsByCategory(Long categoryId);

    @SuppressWarnings("all")
    @Query("""
            SELECT e
            FROM Event e
            WHERE (:users IS NULL OR e.initiator IN :users)
              AND (:states IS NULL OR e.state IN :states)
              AND (CAST(:text AS string) IS NULL OR (LOWER(e.annotation) LIKE CAST(:text AS string) OR LOWER(e.description) LIKE CAST(:text AS string)))
              AND (:paid IS NULL OR e.paid = :paid)
              AND (CAST(:rangeStart AS timestamp) IS NULL OR e.eventDate >= :rangeStart)
              AND (CAST(:rangeEnd AS timestamp) IS NULL OR e.eventDate <= :rangeEnd)
              AND (:categories IS NULL OR e.category IN :categories)
            ORDER BY
                CASE WHEN :sort = 'EVENT_DATE' THEN e.eventDate END ASC,
                e.id ASC
            """)
    List<Event> findAllWithParams(
            @Param("text") String text,
            @Param("categories") List<Long> categories,
            @Param("paid") Boolean paid,
            @Param("rangeStart") LocalDateTime rangeStart,
            @Param("rangeEnd") LocalDateTime rangeEnd,
            @Param("sort") String sort,
            @Param("users") List<Long> users,
            @Param("states") List<EventState> states,
            Pageable pageable
    );

    Optional<Event> findByIdAndState(Long id, EventState state);

    List<Event> findAllByIdIn(List<Long> ids);
}
