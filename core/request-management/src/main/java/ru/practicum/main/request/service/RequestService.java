package ru.practicum.main.request.service;

import ru.practicum.dto.ConfirmedRequestsCount;
import ru.practicum.dto.ParticipationRequestDto;
import ru.practicum.dto.RequestStatus;

import java.util.List;

public interface RequestService {

    List<ParticipationRequestDto> getUserRequests(Long userId);

    ParticipationRequestDto createRequest(Long userId, Long eventId);

    ParticipationRequestDto cancelRequest(Long userId, Long requestId);

    List<ConfirmedRequestsCount> getConfirmedCounts(List<Long> eventIds, RequestStatus status);

    Long getConfirmedCount(Long eventId);

    List<ParticipationRequestDto> getEventRequests(Long eventId);

    List<ParticipationRequestDto> getRequestsByIds(List<Long> ids);

    boolean existsByParams(Long requesterId, Long eventId, RequestStatus status);

    List<ParticipationRequestDto> updateStatuses(List<Long> ids, RequestStatus status);

    List<ParticipationRequestDto> rejectPendingRequests(Long eventId, List<Long> excludeIds);
}
