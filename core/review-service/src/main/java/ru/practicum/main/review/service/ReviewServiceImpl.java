package ru.practicum.main.review.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.dto.EventInternalDto;
import ru.practicum.dto.EventRatingCount;
import ru.practicum.dto.EventShortDto;
import ru.practicum.dto.RequestStatus;
import ru.practicum.dto.UserRating;
import ru.practicum.dto.UserShortDto;
import ru.practicum.main.exception.ConflictException;
import ru.practicum.main.exception.NotFoundException;
import ru.practicum.main.review.client.EventClient;
import ru.practicum.main.review.client.RequestClient;
import ru.practicum.main.review.client.UserClient;
import ru.practicum.main.review.dto.NewEventReviewDto;
import ru.practicum.main.review.dto.NewUserReviewDto;
import ru.practicum.main.review.dto.OutputEventReviewDto;
import ru.practicum.main.review.dto.OutputUserReviewDto;
import ru.practicum.main.review.dto.mapper.ReviewMapper;
import ru.practicum.main.review.model.EventReview;
import ru.practicum.main.review.model.UserReview;
import ru.practicum.main.review.repository.EventReviewRepository;
import ru.practicum.main.review.repository.UserReviewRepository;
import ru.practicum.main.time.TimeProvider;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static ru.practicum.main.util.EwmConstants.HOURS_OFFSET_FOR_REVIEWS_CREATING;

@Service
@RequiredArgsConstructor
@Transactional
public class ReviewServiceImpl implements ReviewService {
    private final UserClient userClient;
    private final EventClient eventClient;
    private final RequestClient requestClient;

    private final UserReviewRepository userReviewRepository;
    private final EventReviewRepository eventReviewRepository;

    private final ReviewMapper reviewMapper;

    private final TimeProvider timeProvider;

    @Override
    public OutputUserReviewDto createAuthorReview(Long raterId, Long eventId, Long authorId, NewUserReviewDto request) {
        UserShortDto rater = findUserOrThrow(raterId);
        UserShortDto target = findUserOrThrow(authorId);
        EventInternalDto event = findEventOrThrow(eventId);

        validateAuthorReviewRules(event, raterId, authorId);

        UserReview review = reviewMapper.toUserReview(request, raterId, authorId, eventId);

        review = userReviewRepository.save(review);

        EventShortDto eventShort = findEventShort(eventId);

        return reviewMapper.toUserReviewOutDto(review, rater, target, eventShort);
    }

    @Override
    public OutputEventReviewDto createEventReview(Long raterId, Long eventId, NewEventReviewDto request) {
        UserShortDto rater = findUserOrThrow(raterId);
        EventInternalDto event = findEventOrThrow(eventId);

        validateEventReviewRules(event, raterId);

        EventReview review = reviewMapper.toEventReview(request, raterId, eventId);

        review = eventReviewRepository.save(review);

        EventShortDto eventShort = findEventShort(eventId);

        return reviewMapper.toEventReviewOutDto(review, rater, eventShort);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventRatingCount> getEventRatings(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return eventReviewRepository.countRatingByIds(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserRating> getUserRatings(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return userReviewRepository.findAverageScoresByTargetIds(ids);
    }

    private UserShortDto findUserOrThrow(Long userId) {
        try {
            return userClient.getUser(userId);
        } catch (FeignException.NotFound e) {
            throw new NotFoundException(String.format("User with id = %d not found", userId));
        }
    }

    private EventInternalDto findEventOrThrow(Long eventId) {
        try {
            return eventClient.getEvent(eventId);
        } catch (FeignException.NotFound e) {
            throw new NotFoundException(String.format("Event with id=%d not found", eventId));
        }
    }

    private EventShortDto findEventShort(Long eventId) {
        return eventClient.getEventsByIds(List.of(eventId)).stream()
                .findFirst()
                .orElse(null);
    }

    private void validateEventReviewRules(EventInternalDto event, Long raterId) {
        Long eventId = event.id();

        validateDateTime(event.eventDate());

        validateParticipation(eventId, raterId);

        if (isReviewExist(eventId, raterId)) {
            String m = String.format(
                    "Пользователь с id = %d уже оставил оценку событию с id = %d", raterId, eventId);
            throw new ConflictException(m);
        }
    }

    private void validateAuthorReviewRules(EventInternalDto event, Long raterId, Long authorId) {
        Long eventId = event.id();

        validateDateTime(event.eventDate());

        if (!event.initiatorId().equals(authorId)) {
            throw new ConflictException("Автор с id = " + authorId + " не является создателем события");
        }

        validateParticipation(eventId, raterId);

        if (isReviewExist(eventId, raterId, authorId)) {
            String m = String.format(
                    "Пользователь с id = %d уже оставил оценку автору с id = %d на мероприятие с id = %d",
                    raterId, authorId, eventId);
            throw new ConflictException(m);
        }
    }

    private void validateDateTime(LocalDateTime eventDate) {
        LocalDateTime allowedTime = eventDate.plusHours(HOURS_OFFSET_FOR_REVIEWS_CREATING);

        if (timeProvider.now().isBefore(allowedTime)) {
            String m = String.format(
                    "Оставить отзыв о событии можно только спустя %d часов после окончания",
                    HOURS_OFFSET_FOR_REVIEWS_CREATING);
            throw new ConflictException(m);
        }
    }

    private void validateParticipation(Long eventId, Long userId) {
        boolean isParticipant = requestClient.exists(userId, eventId, RequestStatus.CONFIRMED);

        if (!isParticipant) {
            String m = String.format(
                    "Пользователь с id = %d не является участником события с id = %d", userId, eventId);
            throw new ConflictException(m);
        }
    }

    private boolean isReviewExist(Long eventId, Long raterId, Long authorId) {
        return userReviewRepository.existsByParams(raterId, eventId, authorId);
    }

    private boolean isReviewExist(Long eventId, Long raterId) {
        return eventReviewRepository.existsByParams(raterId, eventId);
    }
}
