package ru.practicum.main.event.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.dto.CategoryDto;
import ru.practicum.dto.ConfirmedRequestsCount;
import ru.practicum.dto.EventFullDto;
import ru.practicum.dto.EventShortDto;
import ru.practicum.dto.RequestStatus;
import ru.practicum.dto.UserShortDto;
import ru.practicum.main.client.CategoryClient;
import ru.practicum.main.client.RequestClient;
import ru.practicum.main.client.ReviewClient;
import ru.practicum.main.client.UserClient;
import ru.practicum.main.event.dto.mapper.EventMapper;
import ru.practicum.main.event.model.Event;
import ru.practicum.main.event.stats.RecommendationsClient;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventStatsCollectorImpl implements EventStatsCollector {
    private final RecommendationsClient recommendationsClient;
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
                            confirmedRequestsByEventMap.getOrDefault(id, 0L),
                            ratingByEventMap.getOrDefault(id, 0.0));
                })
                .toList();
    }

    @Override
    public List<EventFullDto> getFullDtoListWithStats(List<Event> events) {
        if (events.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, Long> confirmedRequests = getConReqByEventMap(events);
        Map<Long, Double> ratings = getRatingMap(events);
        Map<Long, CategoryDto> categoryMap = getCategoryMap(events);
        Map<Long, UserShortDto> userMap = getUserMap(events);

        return events.stream()
                .map(event -> eventMapper.toFullDto(
                        event,
                        categoryMap.get(event.getCategory()),
                        userMap.get(event.getInitiator()),
                        confirmedRequests.getOrDefault(event.getId(), 0L),
                        ratings.getOrDefault(event.getId(), 0.0)
                ))
                .toList();
    }

    @Override
    public Map<Long, Long> getConReqByEventMap(List<Event> events) {
        List<Long> eventIds = events.stream().map(Event::getId).toList();

        if (eventIds.isEmpty()) {
            return Collections.emptyMap();
        }

        List<ConfirmedRequestsCount> confirmedRequestsCounts =
                requestClient.getCounts(eventIds, RequestStatus.CONFIRMED);

        return confirmedRequestsCounts.stream()
                .collect(Collectors.toMap(
                        ConfirmedRequestsCount::eventId,
                        ConfirmedRequestsCount::count
                ));
    }

    /**
     * Recommendations-stage "rating" is taken from analyzer interactions sum (max weight per user).
     * Falls back to review-service rating when analyzer has no data / is unavailable.
     */
    private Map<Long, Double> getRatingMap(List<Event> events) {
        List<Long> eventIds = events.stream().map(Event::getId).toList();
        if (eventIds.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<Long, Double> fromAnalyzer = recommendationsClient.getInteractionsScores(eventIds);
        if (fromAnalyzer != null && !fromAnalyzer.isEmpty()) {
            return fromAnalyzer;
        }

        try {
            List<ru.practicum.dto.EventRatingCount> eventRatingCountList = reviewClient.getEventRatings(eventIds);
            return eventRatingCountList.stream()
                    .collect(Collectors.toMap(
                            ru.practicum.dto.EventRatingCount::eventId,
                            ru.practicum.dto.EventRatingCount::rating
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
