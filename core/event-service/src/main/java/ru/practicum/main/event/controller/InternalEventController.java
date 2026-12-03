package ru.practicum.main.event.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.practicum.dto.EventInternalDto;
import ru.practicum.main.event.service.EventServiceInternal;

import java.util.List;

@RestController
@RequestMapping("/internal/events")
@RequiredArgsConstructor
public class InternalEventController {
    private final EventServiceInternal eventServiceInternal;

    @GetMapping("/{eventId}")
    public EventInternalDto getEvent(@PathVariable Long eventId) {
        return eventServiceInternal.getInternalById(eventId);
    }

    @GetMapping("/by-ids")
    public List<EventInternalDto> getEventsByIds(@RequestParam("ids") List<Long> ids) {
        return eventServiceInternal.getInternalByIds(ids);
    }

    @GetMapping("/{eventId}/exists")
    public boolean exists(@PathVariable Long eventId) {
        return eventServiceInternal.existsById(eventId);
    }
}
