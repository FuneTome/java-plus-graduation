package ru.practicum.main.request.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.dto.ConfirmedRequestsCount;
import ru.practicum.dto.EventInternalDto;
import ru.practicum.dto.EventState;
import ru.practicum.dto.ParticipationRequestDto;
import ru.practicum.dto.RequestStatus;
import ru.practicum.main.client.EventClient;
import ru.practicum.main.client.UserClient;
import ru.practicum.main.exception.ConflictException;
import ru.practicum.main.exception.NotFoundException;
import ru.practicum.main.request.dto.mapper.RequestMapper;
import ru.practicum.main.request.model.ParticipationRequest;
import ru.practicum.main.request.repository.RequestRepository;
import ru.practicum.main.request.stats.CollectorActionClient;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RequestServiceImpl implements RequestService {

    private final RequestRepository requestRepository;
    private final UserClient userClient;
    private final EventClient eventClient;
    private final RequestMapper requestMapper;
    private final CollectorActionClient collectorActionClient;

    @Override
    public List<ParticipationRequestDto> getUserRequests(Long userId) {
        if (!userClient.exists(userId)) {
            throw new NotFoundException("User with id = " + userId + " was not found");
        }

        return requestRepository.findAllByRequesterId(userId).stream()
                .map(requestMapper::toDtoOut)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ParticipationRequestDto createRequest(Long userId, Long eventId) {
        if (!userClient.exists(userId)) {
            throw new NotFoundException("User with id = " + userId + " was not found");
        }

        EventInternalDto event = getEventOrThrow(eventId);

        if (requestRepository.existsByEventIdAndRequesterId(eventId, userId)) {
            throw new ConflictException("Request already exists for this user and event");
        }

        if (event.initiatorId().equals(userId)) {
            throw new ConflictException("Event initiator cannot request participation in own event");
        }

        if (event.state() != EventState.PUBLISHED) {
            throw new ConflictException("Cannot participate in unpublished event");
        }

        Integer limit = event.participantLimit();

        if (limit != null && limit > 0) {
            long confirmedCount = requestRepository.countByEventIdAndStatus(eventId, RequestStatus.CONFIRMED);
            if (confirmedCount >= limit) {
                throw new ConflictException("Event participant limit reached");
            }
        }

        RequestStatus startStatus = RequestStatus.PENDING;
        if (limit == null || limit == 0 || !Boolean.TRUE.equals(event.requestModeration())) {
            startStatus = RequestStatus.CONFIRMED;
        }

        ParticipationRequest request = ParticipationRequest.builder()
                .created(LocalDateTime.now())
                .eventId(eventId)
                .requesterId(userId)
                .status(startStatus)
                .build();

        ParticipationRequest savedRequest = requestRepository.save(request);
        collectorActionClient.collectRegister(userId, eventId);

        return requestMapper.toDtoOut(savedRequest);
    }

    @Override
    @Transactional
    public ParticipationRequestDto cancelRequest(Long userId, Long requestId) {
        ParticipationRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Request with id = " + requestId + " was not found"));

        if (!request.getRequesterId().equals(userId)) {
            throw new ConflictException("Only request owner can cancel it");
        }

        request.setStatus(RequestStatus.CANCELED);
        requestRepository.save(request);

        return requestMapper.toDtoOut(request);
    }

    @Override
    public List<ConfirmedRequestsCount> getConfirmedCounts(List<Long> eventIds, RequestStatus status) {
        if (eventIds == null || eventIds.isEmpty()) {
            return Collections.emptyList();
        }
        return requestRepository.countRequestsCountByEventIds(eventIds, status);
    }

    @Override
    public Long getConfirmedCount(Long eventId) {
        return requestRepository.countByEventIdAndStatus(eventId, RequestStatus.CONFIRMED);
    }

    @Override
    public List<ParticipationRequestDto> getEventRequests(Long eventId) {
        return requestRepository.findAllByEventId(eventId).stream()
                .map(requestMapper::toDtoOut)
                .toList();
    }

    @Override
    public List<ParticipationRequestDto> getRequestsByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        return requestRepository.findAllByIdIn(ids).stream()
                .map(requestMapper::toDtoOut)
                .toList();
    }

    @Override
    public boolean existsByParams(Long requesterId, Long eventId, RequestStatus status) {
        return requestRepository.existsByRequesterIdAndEventIdAndStatus(requesterId, eventId, status);
    }

    @Override
    @Transactional
    public List<ParticipationRequestDto> updateStatuses(List<Long> ids, RequestStatus status) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }

        List<ParticipationRequest> requests = requestRepository.findAllByIdIn(ids);
        requests.forEach(request -> request.setStatus(status));
        requestRepository.saveAll(requests);

        if (status == RequestStatus.CONFIRMED) {
            for (ParticipationRequest request : requests) {
                collectorActionClient.collectRegister(request.getRequesterId(), request.getEventId());
            }
        }

        return requests.stream()
                .map(requestMapper::toDtoOut)
                .toList();
    }

    @Override
    @Transactional
    public List<ParticipationRequestDto> rejectPendingRequests(Long eventId, List<Long> excludeIds) {
        Set<Long> excluded = excludeIds == null ? Collections.emptySet() : new HashSet<>(excludeIds);

        List<ParticipationRequest> pending = requestRepository.findAllByEventId(eventId).stream()
                .filter(request -> request.getStatus() == RequestStatus.PENDING)
                .filter(request -> !excluded.contains(request.getId()))
                .toList();

        pending.forEach(request -> request.setStatus(RequestStatus.REJECTED));
        requestRepository.saveAll(pending);

        return pending.stream()
                .map(requestMapper::toDtoOut)
                .toList();
    }

    private EventInternalDto getEventOrThrow(Long eventId) {
        try {
            return eventClient.getEvent(eventId);
        } catch (FeignException.NotFound e) {
            throw new NotFoundException("Event with id = " + eventId + " was not found");
        }
    }
}
