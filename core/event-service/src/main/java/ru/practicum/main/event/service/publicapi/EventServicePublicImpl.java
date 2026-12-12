package ru.practicum.main.event.service.publicapi;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import ru.practicum.dto.EventFullDto;
import ru.practicum.dto.EventShortDto;
import ru.practicum.dto.EventState;
import ru.practicum.main.event.dto.EventQueryParams;
import ru.practicum.main.event.dto.EventSort;
import ru.practicum.main.event.model.Event;
import ru.practicum.main.event.repository.EventRepository;
import ru.practicum.main.event.service.EventStatsCollector;
import ru.practicum.main.exception.NotFoundException;
import ru.practicum.stats.client.StatsClient;
import ru.practicum.stats.dto.EndpointHitDto;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static java.time.LocalDateTime.now;

@RequiredArgsConstructor
@Service
@Transactional(readOnly = true)
public class EventServicePublicImpl implements EventServicePublic {
    private final EventRepository eventRepository;
    private final StatsClient statsRepository;

    private final EventStatsCollector eventStatsCollector;

    @Override
    public List<EventShortDto> getAllWithParams(EventQueryParams params) {
        if (canUseDatabasePagination(params)) {
            return getDatabasePage(params);
        }

        List<EventShortDto> shortDtos = getFilteredAndSortedSelection(params);

        return getPage(shortDtos, params.from(), params.size());
    }

    private List<EventShortDto> getDatabasePage(EventQueryParams params) {
        List<Event> events = getEventsPageFromRepository(params);

        if (events.isEmpty()) {
            return List.of();
        }

        return eventStatsCollector.getShortDtoListWithStats(events);
    }

    private List<EventShortDto> getFilteredAndSortedSelection(EventQueryParams params) {
        List<Event> events = getEventsWithParamsFromRepository(params, Pageable.unpaged());

        if (events.isEmpty()) {
            return List.of();
        }

        List<EventShortDto> shortDtos = eventStatsCollector.getShortDtoListWithStats(events);

        if (Boolean.TRUE.equals(params.onlyAvailable())) {
            Map<Long, Event> eventMap = events.stream()
                    .collect(Collectors.toMap(Event::getId, Function.identity()));

            shortDtos = shortDtos.stream()
                    .filter(dto -> isAvailable(eventMap.get(dto.getId()), dto))
                    .toList();
        }

        return sortEvents(shortDtos, params.sort());
    }

    /**
     * Pagination can be delegated to the database only when no in-memory post-processing is required.
     * Availability filtering and sorting by views or rating are calculated outside of the database,
     * so for those modes the full selection still has to be loaded before the page is cut.
     *
     * @param params the {@link EventQueryParams} record containing request filters and sorting strategy
     * @return {@code true} if the database can select the requested page with an exact offset
     */
    private boolean canUseDatabasePagination(EventQueryParams params) {
        if (Boolean.TRUE.equals(params.onlyAvailable())) {
            return false;
        }

        return params.sort() != EventSort.VIEWS && params.sort() != EventSort.RATING;
    }

    /**
     * Loads the exact {@code from}-{@code size} window from the database. Spring Data pagination
     * is page-based, so when {@code from} is not a multiple of {@code size} the covering pages are
     * fetched and the leading remainder is skipped in memory.
     *
     * @param params the {@link EventQueryParams} record containing pagination options
     * @return the {@link Event} entities of the requested page
     */
    private List<Event> getEventsPageFromRepository(EventQueryParams params) {
        int pageNumber = params.from() / params.size();
        int pageOffset = params.from() % params.size();

        Pageable pageable = PageRequest.of(pageNumber, params.size());
        List<Event> events = new ArrayList<>(getEventsWithParamsFromRepository(params, pageable));

        if (pageOffset == 0) {
            return events;
        }

        Pageable nextPageable = PageRequest.of(pageNumber + 1, params.size());
        events.addAll(getEventsWithParamsFromRepository(params, nextPageable));

        return events.stream()
                .skip(pageOffset)
                .limit(params.size())
                .toList();
    }

    private List<EventShortDto> sortEvents(List<EventShortDto> events, EventSort sort) {
        if (sort == null) {
            return events;
        }

        return switch (sort) {
            case EVENT_DATE -> events.stream()
                    .sorted(Comparator
                            .comparing(EventShortDto::getEventDate, Comparator.nullsLast(Comparator.naturalOrder()))
                            .thenComparing(EventShortDto::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList();
            case VIEWS -> events.stream()
                    .sorted(Comparator.comparingLong(
                            (EventShortDto dto) -> dto.getViews() == null ? 0L : dto.getViews()).reversed())
                    .toList();
            case RATING -> events.stream()
                    .sorted(Comparator.comparing(
                            EventShortDto::getRating,
                            Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();
        };
    }

    private List<EventShortDto> getPage(List<EventShortDto> events, int from, int size) {
        return events.stream()
                .skip(from)
                .limit(size)
                .toList();
    }

    private boolean isAvailable(Event event, EventShortDto dto) {
        if (event == null || event.getParticipantLimit() == null) {
            return true;
        }
        return event.getParticipantLimit() == 0
                || dto.getConfirmedRequests() == null
                || dto.getConfirmedRequests() < event.getParticipantLimit();
    }

    @Override
    public EventFullDto getEventFullInformation(Long id) {
        Event event = eventRepository.findByIdAndState(id, EventState.PUBLISHED)
                .orElseThrow(() -> new NotFoundException(String.format("Event with id = %d was not found", id)));

        List<Event> events = List.of(event);

        return eventStatsCollector.getFullDtoListWithStats(events).getFirst();
    }

    @Override
    public void hitStat(String uri, String ip) {
        statsRepository.hit(EndpointHitDto.builder()
                .app("main-service")
                .ip(ip)
                .uri(uri)
                .timestamp(now())
                .build());
    }

    private List<Event> getEventsWithParamsFromRepository(EventQueryParams params, Pageable pageable) {
        String text = (params.text() == null || params.text().isBlank()) ? null : params.text().toLowerCase();

        List<Long> categories = CollectionUtils.isEmpty(params.categories()) ? null : params.categories();

        String sort = (params.sort() != null) ? params.sort().name() : null;

        List<EventState> states = params.states();

        return eventRepository.findAllWithParams(
                text,
                categories,
                params.paid(),
                params.rangeStart(),
                params.rangeEnd(),
                sort,
                params.users(),
                states,
                pageable);
    }
}
