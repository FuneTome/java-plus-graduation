package ru.practicum.main.request.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.practicum.dto.ConfirmedRequestsCount;
import ru.practicum.dto.ParticipationRequestDto;
import ru.practicum.dto.RequestStatus;
import ru.practicum.main.request.service.RequestService;

import java.util.List;

@RestController
@RequestMapping("/internal/requests")
@RequiredArgsConstructor
public class InternalRequestController {
    private final RequestService requestService;

    @GetMapping("/counts")
    public List<ConfirmedRequestsCount> getCounts(@RequestParam("ids") List<Long> eventIds,
                                                  @RequestParam("status") RequestStatus status) {
        return requestService.getConfirmedCounts(eventIds, status);
    }

    @GetMapping("/confirmed-count/{eventId}")
    public Long getConfirmedCount(@PathVariable Long eventId) {
        return requestService.getConfirmedCount(eventId);
    }

    @GetMapping("/event/{eventId}")
    public List<ParticipationRequestDto> getEventRequests(@PathVariable Long eventId) {
        return requestService.getEventRequests(eventId);
    }

    @GetMapping("/by-ids")
    public List<ParticipationRequestDto> getRequestsByIds(@RequestParam("ids") List<Long> ids) {
        return requestService.getRequestsByIds(ids);
    }

    @GetMapping("/exists")
    public boolean exists(@RequestParam Long requesterId,
                          @RequestParam Long eventId,
                          @RequestParam RequestStatus status) {
        return requestService.existsByParams(requesterId, eventId, status);
    }

    @PostMapping("/status")
    public List<ParticipationRequestDto> updateStatuses(@RequestParam("ids") List<Long> ids,
                                                        @RequestParam("status") RequestStatus status) {
        return requestService.updateStatuses(ids, status);
    }

    @PostMapping("/event/{eventId}/reject-pending")
    public List<ParticipationRequestDto> rejectPending(@PathVariable Long eventId,
                                                       @RequestParam(value = "exclude", required = false) List<Long> excludeIds) {
        return requestService.rejectPendingRequests(eventId, excludeIds);
    }
}
