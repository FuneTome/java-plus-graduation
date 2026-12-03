package ru.practicum.main.event.service.publicapi;

import ru.practicum.dto.EventFullDto;
import ru.practicum.dto.EventShortDto;
import ru.practicum.main.event.dto.EventQueryParams;

import java.util.List;

public interface EventServicePublic {
    List<EventShortDto> getAllWithParams(EventQueryParams params);

    EventFullDto getEventFullInformation(Long id);

    void hitStat(String uri, String ip);
}
