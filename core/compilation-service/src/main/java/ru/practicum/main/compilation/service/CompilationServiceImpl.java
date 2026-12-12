package ru.practicum.main.compilation.service;

import lombok.AllArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import ru.practicum.dto.EventShortDto;
import ru.practicum.main.compilation.client.EventClient;
import ru.practicum.main.compilation.dto.CompilationDto;
import ru.practicum.main.compilation.dto.CompilationMapper;
import ru.practicum.main.compilation.dto.NewCompilationDto;
import ru.practicum.main.compilation.dto.UpdateCompilationRequest;
import ru.practicum.main.compilation.model.Compilation;
import ru.practicum.main.compilation.repository.CompilationEventId;
import ru.practicum.main.compilation.repository.CompilationRepository;
import ru.practicum.main.exception.ConflictException;
import ru.practicum.main.exception.NotFoundException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@AllArgsConstructor
@Service
@Transactional
public class CompilationServiceImpl implements CompilationService {
    private final CompilationRepository compilationRepository;
    private final EventClient eventClient;
    private final CompilationMapper mapper;

    @Override
    public CompilationDto createCompilation(NewCompilationDto compilationDto) {
        if (compilationRepository.existsByTitle(compilationDto.getTitle())) {
            throw new ConflictException("Подборка с заголовком = " + compilationDto.getTitle() + " уже существует");
        }

        List<Long> eventIds = compilationDto.getEvents();
        if (eventIds == null) {
            eventIds = Collections.emptyList();
        }

        Compilation comp = mapper.toCompilation(compilationDto, eventIds);
        Compilation savedComp = compilationRepository.save(comp);
        List<EventShortDto> eventsDto = getEventsFromRemote(eventIds);

        return mapper.toDto(savedComp, eventsDto);
    }

    private List<EventShortDto> getEventsFromRemote(List<Long> eventIds) {
        if (CollectionUtils.isEmpty(eventIds)) {
            return new ArrayList<>();
        }
        return eventClient.getEventsByIds(eventIds);
    }

    @Override
    public void deleteCompilation(long compId) {
        checkAndReturnCompilation(compId);
        compilationRepository.deleteById(compId);
    }

    @Override
    public CompilationDto updateCompilation(long compId, UpdateCompilationRequest update) {
        Compilation compilation = checkAndReturnCompilation(compId);

        if (update.getTitle() != null
                && !update.getTitle().equals(compilation.getTitle())
                && compilationRepository.existsByTitle(update.getTitle())) {
            throw new ConflictException("Подборка с заголовком = " + update.getTitle() + " уже существует");
        }
        if (update.getTitle() != null) {
            compilation.setTitle(update.getTitle());
        }
        if (update.getEvents() != null) {
            compilation.setEventIds(update.getEvents());
        }
        if (update.getPinned() != null) {
            compilation.setPinned(update.getPinned());
        }
        Compilation updatedComp = compilationRepository.save(compilation);
        List<EventShortDto> eventsDto = getEventsFromRemote(updatedComp.getEventIds());

        return mapper.toDto(updatedComp, eventsDto);
    }

    private Compilation checkAndReturnCompilation(long compId) {
        return compilationRepository.findById(compId).orElseThrow(() ->
                new NotFoundException("Подборка с id = " + compId + " не найдена!"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompilationDto> getCompilations(Boolean pinned, Integer from, Integer size) {
        Pageable pageable = PageRequest.of(from / size, size);

        List<Compilation> compilations;
        if (pinned == null) {
            compilations = compilationRepository.findAll(pageable).getContent();
        } else {
            compilations = compilationRepository.findAllByPinned(pinned, pageable);
        }

        List<Long> compilationIds = compilations.stream()
                .map(Compilation::getId)
                .toList();

        Map<Long, List<Long>> eventIdsByCompilation = getEventIdsByCompilation(compilationIds);

        List<Long> eventIds = eventIdsByCompilation.values().stream()
                .flatMap(List::stream)
                .distinct()
                .toList();

        Map<Long, EventShortDto> eventsById = getEventsFromRemote(eventIds).stream()
                .collect(Collectors.toMap(EventShortDto::getId, Function.identity(), (first, second) -> first));

        return compilations.stream()
                .map(comp -> mapper.toDto(comp, getCompilationEvents(
                        eventIdsByCompilation.getOrDefault(comp.getId(), Collections.emptyList()), eventsById)))
                .toList();
    }

    private Map<Long, List<Long>> getEventIdsByCompilation(List<Long> compilationIds) {
        if (CollectionUtils.isEmpty(compilationIds)) {
            return Collections.emptyMap();
        }

        return compilationRepository.findEventIdsByCompilationIds(compilationIds).stream()
                .collect(Collectors.groupingBy(
                        CompilationEventId::compilationId,
                        Collectors.mapping(CompilationEventId::eventId, Collectors.toList())));
    }

    private List<EventShortDto> getCompilationEvents(List<Long> eventIds, Map<Long, EventShortDto> eventsById) {
        if (CollectionUtils.isEmpty(eventIds)) {
            return new ArrayList<>();
        }

        return eventIds.stream()
                .map(eventsById::get)
                .filter(Objects::nonNull)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CompilationDto getCompilationById(Long compId) {
        Compilation compilation = compilationRepository.findById(compId)
                .orElseThrow(() -> new NotFoundException("Подборка с id=" + compId + " не найдена"));

        List<EventShortDto> events = getEventsFromRemote(compilation.getEventIds());
        return mapper.toDto(compilation, events);
    }
}