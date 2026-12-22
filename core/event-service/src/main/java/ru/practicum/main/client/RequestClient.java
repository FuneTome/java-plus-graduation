package ru.practicum.main.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import ru.practicum.dto.ConfirmedRequestsCount;
import ru.practicum.dto.ParticipationRequestDto;
import ru.practicum.dto.RequestStatus;

import java.util.List;

@FeignClient(name = "request-service")
public interface RequestClient {
    @GetMapping("/internal/requests/counts")
    List<ConfirmedRequestsCount> getCounts(@RequestParam("ids") List<Long> eventIds,
                                           @RequestParam("status") RequestStatus status);

    @GetMapping("/internal/requests/confirmed-count/{eventId}")
    Long getConfirmedCount(@PathVariable("eventId") Long eventId);

    @GetMapping("/internal/requests/event/{eventId}")
    List<ParticipationRequestDto> getEventRequests(@PathVariable("eventId") Long eventId);

    @GetMapping("/internal/requests/by-ids")
    List<ParticipationRequestDto> getByIds(@RequestParam("ids") List<Long> ids);

    @GetMapping("/internal/requests/exists")
    boolean existsByParams(@RequestParam("requesterId") Long requesterId,
                           @RequestParam("eventId") Long eventId,
                           @RequestParam("status") RequestStatus status);

    @PostMapping("/internal/requests/status")
    List<ParticipationRequestDto> updateStatuses(@RequestParam("ids") List<Long> ids,
                                                 @RequestParam("status") RequestStatus status);

    @PostMapping("/internal/requests/event/{eventId}/reject-pending")
    List<ParticipationRequestDto> rejectPending(@PathVariable("eventId") Long eventId,
                                                @RequestParam(value = "exclude", required = false) List<Long> excludeIds);
}
