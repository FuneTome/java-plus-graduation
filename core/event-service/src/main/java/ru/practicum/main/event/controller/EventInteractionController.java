package ru.practicum.main.event.controller;

import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.practicum.main.event.stats.EventInteractionService;

@RestController
@RequestMapping("/events/{eventId}")
@RequiredArgsConstructor
@Validated
public class EventInteractionController {
    private final EventInteractionService eventInteractionService;

    @PutMapping("/like")
    @ResponseStatus(HttpStatus.OK)
    public void like(@PathVariable @Positive Long eventId,
                     @RequestHeader("X-EWM-USER-ID") @Positive Long userId) {
        eventInteractionService.recordLike(userId, eventId);
    }
}
