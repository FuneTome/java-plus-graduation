package ru.practicum.main.review.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.practicum.dto.EventRatingCount;
import ru.practicum.dto.UserRating;
import ru.practicum.main.review.service.ReviewService;

import java.util.List;

@RestController
@RequestMapping("/internal/ratings")
@RequiredArgsConstructor
public class InternalReviewController {
    private final ReviewService reviewService;

    @GetMapping("/events")
    public List<EventRatingCount> getEventRatings(@RequestParam("ids") List<Long> ids) {
        return reviewService.getEventRatings(ids);
    }

    @GetMapping("/users")
    public List<UserRating> getUserRatings(@RequestParam("ids") List<Long> ids) {
        return reviewService.getUserRatings(ids);
    }
}
