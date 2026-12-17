package ru.practicum.main.event.service.publicapi;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import ru.practicum.dto.EventShortDto;
import ru.practicum.main.event.dto.EventQueryParams;
import ru.practicum.main.event.dto.EventSort;
import ru.practicum.main.event.model.Event;
import ru.practicum.main.event.repository.EventRepository;
import ru.practicum.main.event.service.EventStatsCollector;
import ru.practicum.main.event.stats.RecommendationsClient;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServicePublicImplTest {
    @Mock
    private EventRepository eventRepository;

    @Mock
    private RecommendationsClient recommendationsClient;

    @Mock
    private EventStatsCollector eventStatsCollector;

    @InjectMocks
    private EventServicePublicImpl eventServicePublic;

    @Test
    void getAllWithParamsShouldUseDatabasePaginationWithExactFrom() {
        LocalDateTime start = LocalDateTime.of(2026, 1, 1, 12, 0);

        List<Event> events = List.of(
                event(3L, start.plusDays(2), 0),
                event(1L, start, 0),
                event(5L, start.plusDays(4), 0),
                event(2L, start.plusDays(1), 0),
                event(4L, start.plusDays(3), 0)
        );
        List<Event> sortedEvents = events.stream()
                .sorted(Comparator.comparing(Event::getEventDate).thenComparing(Event::getId))
                .toList();

        when(eventRepository.findAllWithParams(
                any(), any(), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenAnswer(invocation -> getPage(sortedEvents, invocation.getArgument(8, Pageable.class)));
        when(eventStatsCollector.getShortDtoListWithStats(any()))
                .thenAnswer(invocation -> {
                    List<Event> pageEvents = invocation.getArgument(0);
                    return pageEvents.stream()
                            .map(event -> shortDto(event, 0L, 0.0))
                            .toList();
                });

        List<EventShortDto> firstPage = eventServicePublic.getAllWithParams(
                EventQueryParams.ofPublic(null, null, null, start, null, false,
                        EventSort.EVENT_DATE, 0, 2));
        List<EventShortDto> secondPage = eventServicePublic.getAllWithParams(
                EventQueryParams.ofPublic(null, null, null, start, null, false,
                        EventSort.EVENT_DATE, 3, 2));

        assertThat(firstPage.stream().map(EventShortDto::getId).toList())
                .containsExactly(1L, 2L);
        assertThat(secondPage.stream().map(EventShortDto::getId).toList())
                .containsExactly(4L, 5L);
    }

    @Test
    void getAllWithParamsShouldFilterAndSortFullSelectionBeforePagination() {
        LocalDateTime start = LocalDateTime.of(2026, 1, 1, 12, 0);

        List<Event> events = List.of(
                event(1L, start, 1),
                event(2L, start.plusDays(1), 0),
                event(3L, start.plusDays(2), 5),
                event(4L, start.plusDays(3), 2),
                event(5L, start.plusDays(4), 3)
        );
        List<EventShortDto> shortDtos = List.of(
                shortDto(events.get(0), 1L, 100.0),
                shortDto(events.get(1), 99L, 10.0),
                shortDto(events.get(2), 4L, 30.0),
                shortDto(events.get(3), 0L, 20.0),
                shortDto(events.get(4), 3L, 50.0)
        );

        when(eventRepository.findAllWithParams(
                any(), any(), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(events);
        when(eventStatsCollector.getShortDtoListWithStats(events)).thenReturn(shortDtos);

        List<EventShortDto> result = eventServicePublic.getAllWithParams(
                EventQueryParams.ofPublic(null, null, null, start, null, true,
                        EventSort.RATING, 1, 2));

        assertThat(result.stream().map(EventShortDto::getId).toList())
                .containsExactly(4L, 2L);
    }

    private List<Event> getPage(List<Event> events, Pageable pageable) {
        int pageStart = (int) pageable.getOffset();

        if (pageStart >= events.size()) {
            return List.of();
        }

        int pageEnd = Math.min(pageStart + pageable.getPageSize(), events.size());

        return events.subList(pageStart, pageEnd);
    }

    private Event event(Long id, LocalDateTime eventDate, int participantLimit) {
        return Event.builder()
                .id(id)
                .eventDate(eventDate)
                .participantLimit(participantLimit)
                .build();
    }

    private EventShortDto shortDto(Event event, Long confirmedRequests, Double rating) {
        return EventShortDto.builder()
                .id(event.getId())
                .eventDate(event.getEventDate())
                .confirmedRequests(confirmedRequests)
                .rating(rating)
                .build();
    }
}
