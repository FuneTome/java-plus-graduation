package ru.practicum.main.event.dto;

public record ChangeRequestsStatusCommand(
        Long userId,
        Long eventId,
        EventRequestStatusUpdateRequest request
) {
}
