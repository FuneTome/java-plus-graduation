package ru.practicum.main.compilation.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.practicum.main.compilation.model.Compilation;

import java.util.List;

public interface CompilationRepository extends JpaRepository<Compilation, Long> {

    boolean existsByTitle(String title);

    List<Compilation> findAllByPinned(Boolean pinned, Pageable pageable);

    @Query("""
            SELECT new ru.practicum.main.compilation.repository.CompilationEventId(c.id, eventId)
            FROM Compilation c
            JOIN c.eventIds eventId
            WHERE c.id IN :compilationIds
            """)
    List<CompilationEventId> findEventIdsByCompilationIds(
            @Param("compilationIds") List<Long> compilationIds);
}
