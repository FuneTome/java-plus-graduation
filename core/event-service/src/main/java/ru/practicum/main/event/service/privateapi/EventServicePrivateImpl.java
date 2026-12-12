package ru.practicum.main.event.service.privateapi;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import ru.practicum.dto.CategoryDto;
import ru.practicum.dto.EventFullDto;
import ru.practicum.dto.EventShortDto;
import ru.practicum.dto.EventState;
import ru.practicum.dto.ParticipationRequestDto;
import ru.practicum.dto.RequestStatus;
import ru.practicum.dto.UserShortDto;
import ru.practicum.main.client.CategoryClient;
import ru.practicum.main.client.RequestClient;
import ru.practicum.main.client.UserClient;
import ru.practicum.main.event.dto.ChangeRequestsStatusCommand;
import ru.practicum.main.event.dto.EventRequestStatusUpdateRequest;
import ru.practicum.main.event.dto.EventRequestStatusUpdateResult;
import ru.practicum.main.event.dto.NewEventDto;
import ru.practicum.main.event.dto.StateActionUser;
import ru.practicum.main.event.dto.UpdateEventUserRequest;
import ru.practicum.main.event.dto.mapper.EventMapper;
import ru.practicum.main.event.model.Event;
import ru.practicum.main.event.repository.EventRepository;
import ru.practicum.main.event.service.EventStatsCollector;
import ru.practicum.main.exception.EventUpdateException;
import ru.practicum.main.exception.NotFoundException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static java.time.LocalDateTime.now;
import static ru.practicum.main.util.EwmConstants.DATE_TIME_FORMATTER;

@Service
@RequiredArgsConstructor
@Transactional
public class EventServicePrivateImpl implements EventServicePrivate {
    private final EventRepository eventRepository;
    private final UserClient userClient;
    private final CategoryClient categoryClient;
    private final RequestClient requestClient;

    private final EventMapper eventMapper;
    private final EventStatsCollector eventStatsCollector;

    @Override
    public EventFullDto create(Long userId, NewEventDto newEventDto) {
        getUser(userId);

        Long categoryId = newEventDto.getCategoryId();
        getCategory(categoryId);

        Event event = eventMapper.toEntity(newEventDto, userId, categoryId);

        event = eventRepository.save(event);

        return eventStatsCollector.getFullDtoListWithStats(List.of(event)).getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventShortDto> findAllByInitiatorId(Long userId, Integer from, Integer size) {
        getUser(userId); // only for user existence checking

        Pageable pageable = PageRequest.of(from / size, size);

        List<Event> events = eventRepository.findByInitiatorId(userId, pageable);

        if (events.isEmpty()) {
            return Collections.emptyList();
        }

        return eventStatsCollector.getShortDtoListWithStats(events);
    }

    /**
     * Retrieves full details of a specific event created by a specific initiator.
     *
     * @param userId  the unique identifier of the event initiator
     * @param eventId the unique identifier of the requested event
     * @return the populated {@link EventFullDto} with views and confirmed requests
     * @throws NotFoundException if user or event does not exist, or event does not belong to the user
     */
    @Override
    @Transactional(readOnly = true)
    public EventFullDto findByInitiatorAndEventIds(Long userId, Long eventId) {
        getUser(userId); // only for user existence checking

        Event event = getEventByIdAndInitiator(userId, eventId);

        List<EventFullDto> result = eventStatsCollector.getFullDtoListWithStats(List.of(event));

        return result.getFirst();
    }

    /**
     * Updates an existing event by its initiator.
     *
     * @param request the DTO containing updated event details
     * @param userId  the ID of the user initiating the update
     * @param eventId the ID of the event to be updated
     * @return the updated {@link EventFullDto} containing full event details and updated statistics
     */
    @Override
    public EventFullDto updateEventByInitiator(UpdateEventUserRequest request, Long userId, Long eventId) {
        Event event = getEventIfValidToUpdate(request, userId, eventId);

        updateEventFromNotNullDtoFields(request, event);

        eventRepository.save(event);

        List<EventFullDto> result = eventStatsCollector.getFullDtoListWithStats(List.of(event));

        return result.getFirst();
    }

    /**
     * Retrieves all participation requests submitted for a specific event.
     *
     * @param userId  the unique identifier of the event initiator
     * @param eventId the unique identifier of the target event
     * @return a {@link List} of {@link ParticipationRequestDto} representing the participation requests for the event
     * @throws NotFoundException if the user or event does not exist, or if the event does not belong to the user
     */
    @Transactional(readOnly = true)
    @Override
    public List<ParticipationRequestDto> getEventRequestsByInitiator(Long userId, Long eventId) {
        getUser(userId); // only for user existence checking
        getEventByIdAndInitiator(userId, eventId);

        return requestClient.getEventRequests(eventId);
    }

    @Override
    public EventRequestStatusUpdateResult changeRequestsStatus(ChangeRequestsStatusCommand command) {
        Event event = getEventByIdAndInitiator(command.userId(), command.eventId());
        long confirmedRequests = getConfirmedRequestsAmountOrThrow(event);
        List<ParticipationRequestDto> participationRequests =
                getRequestsIfExistOrThrow(command.request(), command.eventId());

        checkStatusIsPendingOrThrow(participationRequests);

        RequestsStatusChange statusChange = calculateStatusChanges(
                command.request().getStatus(),
                participationRequests,
                event,
                confirmedRequests);

        return applyStatusChanges(statusChange);
    }

    private UserShortDto getUser(Long userId) {
        try {
            return userClient.getUser(userId);
        } catch (FeignException.NotFound e) {
            throw new NotFoundException(String.format("User with id = %d not found", userId));
        }
    }

    private CategoryDto getCategory(Long categoryId) {
        try {
            return categoryClient.getCategory(categoryId);
        } catch (FeignException.NotFound e) {
            throw new NotFoundException(String.format("Category with id = %d not found", categoryId));
        }
    }

    /**
     * Retrieves an {@link Event} entity by its ID and ensures it belongs to the specified initiator.
     *
     * @param userId  the unique identifier of the event initiator
     * @param eventId the unique identifier of the event to fetch
     * @return the found {@link Event} entity
     * @throws NotFoundException if the event does not exist or does not belong to the specified user
     */
    private Event getEventByIdAndInitiator(Long userId, Long eventId) {
        return eventRepository.findByIdAndInitiator(eventId, userId)
                .orElseThrow(() -> new NotFoundException(
                        String.format("Event with id = %d not found for user with id = %d", eventId, userId)));
    }

    /**
     * Retrieves an event by its ID and initiator ID after validating that it exists,
     * belongs to the user, and meets all prerequisites for updating.
     *
     * @param request the DTO containing updated event details
     * @param userId  the ID of the user requesting the update
     * @param eventId the ID of the event to be updated
     * @return the validated {@link Event} entity ready for modification
     */
    private Event getEventIfValidToUpdate(UpdateEventUserRequest request, Long userId, Long eventId) {
        getUser(userId); // only for user existence checking
        Event event = getEventByIdAndInitiator(userId, eventId);

        if (event.getState() == EventState.PUBLISHED) {
            String message = String.format("Event with id = %d cannot be updated because its status is PUBLISHED", eventId);
            throw new EventUpdateException(message);
        }

        LocalDateTime deadline = now().plusHours(2);
        if (event.getEventDate().isBefore(deadline)
                && ((request.getEventDate() == null) || request.getEventDate().isBefore(deadline))) {
            String message = String.format(
                    "Event with id = %d cannot be updated because event date %s is less than 2 hours from now",
                    eventId, event.getEventDate().format(DATE_TIME_FORMATTER));
            throw new EventUpdateException(message);
        }
        return event;
    }

    /**
     * Updates non-null fields of the existing {@link Event} entity based on the provided
     * {@link UpdateEventUserRequest}.
     *
     * @param request the DTO containing updated event details
     * @param event   the target {@link Event} entity to be updated
     */
    private void updateEventFromNotNullDtoFields(UpdateEventUserRequest request, Event event) {
        eventMapper.updateEventFromUserDto(request, event);

        if (request.getCategoryId() != null) {
            getCategory(request.getCategoryId());
            event.setCategory(request.getCategoryId());
        }
        StateActionUser stateActionUser = request.getStateAction();

        switch (stateActionUser) {
            case CANCEL_REVIEW -> event.setState(EventState.CANCELED);
            case SEND_TO_REVIEW -> event.setState(EventState.PENDING);
            case null, default -> { }
        }
    }

    /**
     * Retrieves all participation requests specified in the status update request.
     * If the request does not contain explicit ids, all event requests are returned.
     */
    private List<ParticipationRequestDto> getRequestsIfExistOrThrow(
            EventRequestStatusUpdateRequest incomingRequestDto, Long eventId) {
        List<Long> requestIds = incomingRequestDto.getRequestsIds();

        if (CollectionUtils.isEmpty(requestIds)) {
            return requestClient.getEventRequests(eventId);
        }

        Set<Long> uniqueIds = new HashSet<>(requestIds);
        List<ParticipationRequestDto> participationRequests =
                requestClient.getByIds(new ArrayList<>(uniqueIds));

        if (participationRequests.size() != uniqueIds.size()) {
            String message = String.format("Some requests were not found among IDs: %s", requestIds);
            throw new NotFoundException(message);
        }

        return participationRequests;
    }

    /**
     * Finds all remaining pending participation requests for a given event, excluding the
     * specified ids.
     */
    private List<Long> findOtherPendingRequestIds(Long eventId, Set<Long> excludeIds) {
        return requestClient.getEventRequests(eventId).stream()
                .filter(request -> request.getStatus() == RequestStatus.PENDING)
                .filter(request -> !excludeIds.contains(request.getId()))
                .map(ParticipationRequestDto::getId)
                .toList();
    }

    /**
     * Validates whether the event requires request moderation and if the participant limit has been reached.
     *
     * @param event the {@link Event} entity to check
     * @return the current number of confirmed participation requests for the event
     */
    private long getConfirmedRequestsAmountOrThrow(Event event) {
        Integer limit = event.getParticipantLimit();
        Long eventId = event.getId();

        if (limit == null || limit == 0 || !Boolean.TRUE.equals(event.getRequestModeration())) {
            throw new EventUpdateException(
                    "Confirmation is not required for events with 0 limit or disabled moderation");
        }

        long confReq = requestClient.getConfirmedCount(eventId);

        if (confReq == limit.longValue()) {
            String message = String.format("The participant limit has been reached for event id = %d", eventId);
            throw new EventUpdateException(message);
        }

        return confReq;
    }

    /**
     * Ensures that all specified participation requests are in the {@link RequestStatus#PENDING} status.
     */
    private void checkStatusIsPendingOrThrow(List<ParticipationRequestDto> participationRequests) {
        participationRequests.forEach(request -> {
            if (!request.getStatus().equals(RequestStatus.PENDING)) {
                String message = String.format(
                        "Confirmation is required only for events (id = %d) with PENDING status",
                        request.getId());
                throw new EventUpdateException(message);
            }
        });
    }

    /**
     * Calculates which participation requests must be confirmed and rejected for the requested status.
     */
    private RequestsStatusChange calculateStatusChanges(
            RequestStatus newStatus,
            List<ParticipationRequestDto> participationRequests,
            Event event,
            long confirmedRequests) {
        return switch (newStatus) {
            case CONFIRMED -> calculateConfirmation(participationRequests, event, confirmedRequests);
            case REJECTED -> new RequestsStatusChange(Collections.emptyList(), getRequestIds(participationRequests));
            default -> throw new EventUpdateException(
                    String.format("Unsupported status action: %s", newStatus));
        };
    }

    /**
     * Calculates the confirmation result while respecting the event's participant limit.
     */
    private RequestsStatusChange calculateConfirmation(
            List<ParticipationRequestDto> participationRequests,
            Event event,
            long confirmedRequests) {
        int limit = event.getParticipantLimit();
        List<Long> confirmIds = new ArrayList<>();
        List<Long> rejectIds = new ArrayList<>();

        for (ParticipationRequestDto request : participationRequests) {
            if (confirmedRequests < limit) {
                confirmIds.add(request.getId());
                confirmedRequests++;
            } else {
                rejectIds.add(request.getId());
            }
        }

        if (confirmedRequests == limit) {
            Set<Long> selectedIds = new HashSet<>(getRequestIds(participationRequests));
            rejectIds.addAll(findOtherPendingRequestIds(event.getId(), selectedIds));
        }

        return new RequestsStatusChange(confirmIds, rejectIds);
    }

    /**
     * Applies previously calculated status changes through the request service.
     */
    private EventRequestStatusUpdateResult applyStatusChanges(RequestsStatusChange statusChange) {
        List<ParticipationRequestDto> confirmedRequests =
                updateStatuses(statusChange.confirmIds(), RequestStatus.CONFIRMED);
        List<ParticipationRequestDto> rejectedRequests =
                updateStatuses(statusChange.rejectIds(), RequestStatus.REJECTED);

        return getEventRequestStatusUpdateResult(rejectedRequests, confirmedRequests);
    }

    private List<ParticipationRequestDto> updateStatuses(List<Long> requestIds, RequestStatus status) {
        if (requestIds.isEmpty()) {
            return Collections.emptyList();
        }
        return requestClient.updateStatuses(requestIds, status);
    }

    private List<Long> getRequestIds(List<ParticipationRequestDto> participationRequests) {
        return participationRequests.stream()
                .map(ParticipationRequestDto::getId)
                .toList();
    }

    /**
     * Maps lists of rejected and confirmed request DTOs into an {@link EventRequestStatusUpdateResult}.
     */
    private EventRequestStatusUpdateResult getEventRequestStatusUpdateResult(
            List<ParticipationRequestDto> rejectedRequests,
            List<ParticipationRequestDto> newConfirmedRequests) {
        return EventRequestStatusUpdateResult.builder()
                .rejectedRequests(rejectedRequests)
                .confirmedRequests(newConfirmedRequests)
                .build();
    }

    private record RequestsStatusChange(List<Long> confirmIds, List<Long> rejectIds) {
    }
}
