package ru.practicum.main.event.service;

import ru.practicum.dto.EventInternalDto;
import ru.practicum.dto.EventShortDto;

import java.util.List;

public interface EventServiceInternal {
    boolean existsByCategoryId(Long categoryId);

    boolean existsById(Long eventId);

    List<EventShortDto> getShortDtosByIds(List<Long> ids);

    EventInternalDto getInternalById(Long eventId);

    List<EventInternalDto> getInternalByIds(List<Long> ids);
}
