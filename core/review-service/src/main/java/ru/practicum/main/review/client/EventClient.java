package ru.practicum.main.review.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import ru.practicum.dto.EventInternalDto;
import ru.practicum.dto.EventShortDto;

import java.util.List;

@FeignClient(name = "event-management")
public interface EventClient {
    @GetMapping("/internal/events/{eventId}")
    EventInternalDto getEvent(@PathVariable("eventId") Long eventId);

    @GetMapping("/admin/events/receive")
    List<EventShortDto> getEventsByIds(@RequestParam("ids") List<Long> ids);
}
