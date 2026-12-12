package ru.practicum.main.event.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.dto.EventInternalDto;
import ru.practicum.dto.EventShortDto;
import ru.practicum.main.event.model.Event;
import ru.practicum.main.event.repository.EventRepository;
import ru.practicum.main.exception.NotFoundException;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventServiceInternalImpl implements EventServiceInternal {
    private final EventRepository eventRepository;
    private final EventStatsCollector eventStatsCollector;

    @Override
    public boolean existsByCategoryId(Long categoryId) {
        return eventRepository.existsByCategory(categoryId);
    }

    @Override
    public boolean existsById(Long eventId) {
        return eventRepository.existsById(eventId);
    }

    @Override
    public List<EventShortDto> getShortDtosByIds(List<Long> ids) {
        List<Event> events = eventRepository.findAllByIdIn(ids);
        return eventStatsCollector.getShortDtoListWithStats(events);
    }

    @Override
    public EventInternalDto getInternalById(Long eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException(
                        String.format("Event with id = %d not found", eventId)));
        return toInternalDto(event);
    }

    @Override
    public List<EventInternalDto> getInternalByIds(List<Long> ids) {
        return eventRepository.findAllByIdIn(ids).stream()
                .map(this::toInternalDto)
                .toList();
    }

    private EventInternalDto toInternalDto(Event event) {
        Double lat = event.getLocation() != null ? event.getLocation().getLat() : null;
        Double lon = event.getLocation() != null ? event.getLocation().getLon() : null;

        return new EventInternalDto(
                event.getId(),
                event.getTitle(),
                event.getAnnotation(),
                event.getDescription(),
                event.getCategory(),
                event.getInitiator(),
                event.getCreatedOn(),
                event.getEventDate(),
                event.getPublishedOn(),
                lat,
                lon,
                event.getPaid(),
                event.getParticipantLimit(),
                event.getRequestModeration(),
                event.getState()
        );
    }
}
