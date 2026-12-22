package ru.practicum.main.event.service.publicapi;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
import ru.practicum.main.event.stats.EventInteractionService;
import ru.practicum.main.exception.NotFoundException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@RequiredArgsConstructor
@Service
@Transactional(readOnly = true)
public class EventServicePublicImpl implements EventServicePublic {
    private final EventRepository eventRepository;
    private final EventStatsCollector eventStatsCollector;
    private final EventInteractionService eventInteractionService;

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
     * Availability filtering and sorting by rating are calculated outside of the database,
     * so for those modes the full selection still has to be loaded before the page is cut.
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
            case VIEWS, RATING -> events.stream()
                    .sorted(Comparator.comparing(
                            EventShortDto::getRating,
                            Comparator.nullsLast(Comparator.reverseOrder()))
                            .thenComparing(EventShortDto::getId, Comparator.nullsLast(Comparator.naturalOrder())))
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
    public EventFullDto getEventFullInformation(Long id, Long userId) {
        Event event = eventRepository.findByIdAndState(id, EventState.PUBLISHED)
                .orElseThrow(() -> new NotFoundException(String.format("Event with id = %d was not found", id)));

        EventFullDto result = eventStatsCollector.getFullDtoListWithStats(List.of(event)).getFirst();

        // X-EWM-USER-ID means authorized event view; record local VIEW and send action to Collector.
        if (userId != null && userId > 0) {
            try {
                eventInteractionService.recordView(userId, id);
            } catch (RuntimeException exception) {
                log.warn("Failed to record event view userId={}, eventId={}: {}", userId, id, exception.getMessage());
            }
        }

        return result;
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