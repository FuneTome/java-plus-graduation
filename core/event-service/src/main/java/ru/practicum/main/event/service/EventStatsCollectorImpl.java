package ru.practicum.main.event.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.dto.CategoryDto;
import ru.practicum.dto.ConfirmedRequestsCount;
import ru.practicum.dto.EventFullDto;
import ru.practicum.dto.EventRatingCount;
import ru.practicum.dto.EventShortDto;
import ru.practicum.dto.RequestStatus;
import ru.practicum.dto.UserShortDto;
import ru.practicum.main.client.CategoryClient;
import ru.practicum.main.client.RequestClient;
import ru.practicum.main.client.ReviewClient;
import ru.practicum.main.client.UserClient;
import ru.practicum.main.event.dto.mapper.EventMapper;
import ru.practicum.main.event.model.Event;
import ru.practicum.stats.client.StatsClient;
import ru.practicum.stats.dto.ViewStatsDto;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static java.time.LocalDateTime.now;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventStatsCollectorImpl implements EventStatsCollector {
    private final StatsClient statsClient;
    private final RequestClient requestClient;
    private final ReviewClient reviewClient;
    private final CategoryClient categoryClient;
    private final UserClient userClient;

    private final EventMapper eventMapper;

    @Override
    public List<EventShortDto> getShortDtoListWithStats(List<Event> events) {
        if (events.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, Long> viewsByEventMap = getViewsByEventMap(events);
        Map<Long, Long> confirmedRequestsByEventMap = getConReqByEventMap(events);
        Map<Long, Double> ratingByEventMap = getRatingMap(events);
        Map<Long, CategoryDto> categoryMap = getCategoryMap(events);
        Map<Long, UserShortDto> userMap = getUserMap(events);

        return events.stream()
                .map(event -> {
                    Long id = event.getId();
                    return eventMapper.toShortDto(event,
                            categoryMap.get(event.getCategory()),
                            userMap.get(event.getInitiator()),
                            viewsByEventMap.getOrDefault(id, 0L),
                            confirmedRequestsByEventMap.getOrDefault(id, 0L),
                            ratingByEventMap.getOrDefault(id, 5.0));
                })
                .toList();
    }

    @Override
    public List<EventFullDto> getFullDtoListWithStats(List<Event> events) {
        if (events.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, Long> views = getViewsByEventMap(events);
        Map<Long, Long> confirmedRequests = getConReqByEventMap(events);
        Map<Long, Double> ratings = getRatingMap(events);
        Map<Long, CategoryDto> categoryMap = getCategoryMap(events);
        Map<Long, UserShortDto> userMap = getUserMap(events);

        return events.stream()
                .map(event -> eventMapper.toFullDto(
                        event,
                        categoryMap.get(event.getCategory()),
                        userMap.get(event.getInitiator()),
                        views.getOrDefault(event.getId(), 0L),
                        confirmedRequests.getOrDefault(event.getId(), 0L),
                        ratings.getOrDefault(event.getId(), 5.0)
                ))
                .toList();
    }

    /**
     * Maps each event ID to its total number of views collected from the statistics service.
     *
     * @param events the list of {@link Event} entities to fetch statistics for
     * @return a {@link Map} where the key is the event ID and the value is the total view count
     */
    @Override
    public Map<Long, Long> getViewsByEventMap(List<Event> events) {
        List<ViewStatsDto> viewStatsDto = getViewStatsDtoList(events);

        return viewStatsDto.stream()
                .collect(Collectors.toMap(
                        dto -> extractIdFromUri(dto.getUri()),
                        dto -> dto.getHits() != null ? dto.getHits() : 0L,
                        Long::max
                ));
    }

    /**
     * Requests view statistics from the remote stats service for a collection of events.
     *
     * @param events the list of {@link Event} entities for which to query view statistics
     * @return a list of {@link ViewStatsDto} containing hit counts for the provided event URIs
     */
    private List<ViewStatsDto> getViewStatsDtoList(List<Event> events) {
        LocalDateTime now = now();

        List<String> uris = events.stream()
                .map(event -> String.format("/events/%d", event.getId()))
                .toList();

        LocalDateTime minDate = events.stream()
                .map(Event::getCreatedOn)
                .filter(Objects::nonNull)
                .min(LocalDateTime::compareTo)
                .orElse(now.minusYears(10));

        return statsClient.getStats(minDate, now, uris, true);
    }

    /**
     * Extracts the event entity ID from an endpoint URI string (e.g., "/events/42" -> 42L).
     *
     * @param uri the URI path containing the event identifier at the end
     * @return the extracted event ID as a {@link Long}
     */
    private Long extractIdFromUri(String uri) {
        return Long.parseLong(uri.substring((uri.lastIndexOf('/') + 1)));
    }

    /**
     * Maps each event ID to the total number of its confirmed participation requests.
     *
     * @param events the list of {@link Event} entities to aggregate requests for
     * @return a {@link Map} where the key is the event ID and the value is the confirmed request count
     */
    @Override
    public Map<Long, Long> getConReqByEventMap(List<Event> events) {
        List<Long> eventIds = events.stream().map(Event::getId).toList();

        if (eventIds.isEmpty()) {
            return Collections.emptyMap();
        }

        List<ConfirmedRequestsCount> confirmedRequestsCounts = requestClient.getCounts(eventIds, RequestStatus.CONFIRMED);

        return confirmedRequestsCounts.stream()
                .collect(Collectors.toMap(
                        ConfirmedRequestsCount::eventId,
                        ConfirmedRequestsCount::count
                ));
    }

    /**
     * Retrieves a mapping of event IDs to their average ratings for the specified list of events.
     *
     * @param events the list of events for which to calculate and fetch ratings
     * @return a map where the key is the event ID and the value is its average rating
     */
    private Map<Long, Double> getRatingMap(List<Event> events) {
        List<Long> eventIds = events.stream().map(Event::getId).toList();

        if (eventIds.isEmpty()) {
            return Collections.emptyMap();
        }

        try {
            List<EventRatingCount> eventRatingCountList = reviewClient.getEventRatings(eventIds);

            return eventRatingCountList.stream()
                    .collect(Collectors.toMap(
                            EventRatingCount::eventId,
                            EventRatingCount::rating
                    ));
        } catch (RuntimeException exception) {
            log.warn("Failed to fetch event ratings, default ratings will be used: {}", exception.getMessage());
            return Collections.emptyMap();
        }
    }

    private Map<Long, CategoryDto> getCategoryMap(List<Event> events) {
        List<Long> categoryIds = events.stream()
                .map(Event::getCategory)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (categoryIds.isEmpty()) {
            return Collections.emptyMap();
        }

        return categoryClient.getCategoriesByIds(categoryIds).stream()
                .collect(Collectors.toMap(CategoryDto::getId, Function.identity()));
    }

    private Map<Long, UserShortDto> getUserMap(List<Event> events) {
        List<Long> userIds = events.stream()
                .map(Event::getInitiator)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }

        return userClient.getUsersByIds(userIds).stream()
                .collect(Collectors.toMap(UserShortDto::getId, Function.identity()));
    }
}
