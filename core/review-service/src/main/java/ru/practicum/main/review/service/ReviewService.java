package ru.practicum.main.review.service;

import ru.practicum.dto.EventRatingCount;
import ru.practicum.dto.UserRating;
import ru.practicum.main.review.dto.NewEventReviewDto;
import ru.practicum.main.review.dto.NewUserReviewDto;
import ru.practicum.main.review.dto.OutputEventReviewDto;
import ru.practicum.main.review.dto.OutputUserReviewDto;

import java.util.List;

public interface ReviewService {
    OutputUserReviewDto createAuthorReview(Long raterId, Long eventId, Long authorId, NewUserReviewDto request);

    OutputEventReviewDto createEventReview(Long raterId, Long eventId, NewEventReviewDto request);

    List<EventRatingCount> getEventRatings(List<Long> ids);

    List<UserRating> getUserRatings(List<Long> ids);
}
