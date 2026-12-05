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

    @Override
    public List<ParticipationRequestDto> getUserRequests(Long userId) {
        if (!userClient.exists(userId)) {
            throw new NotFoundException("Пользователь с id = " + userId + " не найден!");
        }

        return requestRepository.findAllByRequesterId(userId).stream()
                .map(requestMapper::toDtoOut)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ParticipationRequestDto createRequest(Long userId, Long eventId) {
        if (!userClient.exists(userId)) {
            throw new NotFoundException("Пользователь с id = " + userId + " не найден!");
        }

        EventInternalDto event = getEventOrThrow(eventId);

        if (requestRepository.existsByEventIdAndRequesterId(eventId, userId)) {
            throw new ConflictException("Вы уже подали заявку на участие в этом событии!");
        }

        if (event.initiatorId().equals(userId)) {
            throw new ConflictException("Инициатор события не может подать заявку на участие в нём!");
        }

        if (event.state() != EventState.PUBLISHED) {
            throw new ConflictException("Подать заявку на участие можно только в опубликованном событии!");
        }

        Integer limit = event.participantLimit();

        if (limit != null && limit > 0) {
            long confirmedCount = requestRepository.countByEventIdAndStatus(eventId, RequestStatus.CONFIRMED);
            if (confirmedCount >= limit) {
                throw new ConflictException("На это событие больше нет свободных мест!");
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
        return requestMapper.toDtoOut(savedRequest);
    }

    @Override
    @Transactional
    public ParticipationRequestDto cancelRequest(Long userId, Long requestId) {
        ParticipationRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Запрос с id = " + requestId + " не найден!"));

        if (!request.getRequesterId().equals(userId)) {
            throw new ConflictException("Вы не можете отменить чужой запрос на участие!");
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
            throw new NotFoundException("Событие с id = " + eventId + " не найдено!");
        }
    }
}
