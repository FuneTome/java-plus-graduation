package ru.practicum.main.review.dto.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import ru.practicum.dto.EventShortDto;
import ru.practicum.dto.UserShortDto;
import ru.practicum.main.review.dto.NewEventReviewDto;
import ru.practicum.main.review.dto.NewUserReviewDto;
import ru.practicum.main.review.dto.OutputEventReviewDto;
import ru.practicum.main.review.dto.OutputUserReviewDto;
import ru.practicum.main.review.model.EventReview;
import ru.practicum.main.review.model.UserReview;

@Mapper(componentModel = "spring")
public interface ReviewMapper {
    @Mapping(target = "raterId", source = "raterId")
    @Mapping(target = "eventId", source = "eventId")
    @Mapping(target = "score", source = "request.score")
    @Mapping(target = "comment", source = "request.comment")
    EventReview toEventReview(NewEventReviewDto request, Long raterId, Long eventId);

    @Mapping(target = "rater", source = "rater")
    @Mapping(target = "event", source = "event")
    @Mapping(target = "score", source = "eventReview.score")
    @Mapping(target = "comment", source = "eventReview.comment")
    OutputEventReviewDto toEventReviewOutDto(EventReview eventReview, UserShortDto rater, EventShortDto event);

    @Mapping(target = "raterId", source = "raterId")
    @Mapping(target = "targetId", source = "targetId")
    @Mapping(target = "eventId", source = "eventId")
    @Mapping(target = "score", source = "request.score")
    @Mapping(target = "comment", source = "request.comment")
    UserReview toUserReview(NewUserReviewDto request, Long raterId, Long targetId, Long eventId);

    @Mapping(target = "rater", source = "rater")
    @Mapping(target = "target", source = "target")
    @Mapping(target = "event", source = "event")
    @Mapping(target = "score", source = "userReview.score")
    @Mapping(target = "comment", source = "userReview.comment")
    OutputUserReviewDto toUserReviewOutDto(UserReview userReview, UserShortDto rater, UserShortDto target, EventShortDto event);
}
