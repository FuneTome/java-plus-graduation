package ru.practicum.main.event.dto.mapper;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import ru.practicum.dto.CategoryDto;
import ru.practicum.dto.EventFullDto;
import ru.practicum.dto.EventShortDto;
import ru.practicum.dto.UserShortDto;
import ru.practicum.main.event.dto.NewEventDto;
import ru.practicum.main.event.dto.UpdateEventUserRequest;
import ru.practicum.main.event.dto.admin.UpdateEventAdminRequest;
import ru.practicum.main.event.model.Event;
import ru.practicum.main.event.model.Location;

import java.time.LocalDateTime;

@Mapper(componentModel = "spring", imports = LocalDateTime.class)
public interface EventMapper {
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "publishedOn", ignore = true)
    @Mapping(target = "createdOn", expression = "java(LocalDateTime.now())")
    @Mapping(target = "state", constant = "PENDING")
    @Mapping(target = "location", source = "newEventDto.location")
    @Mapping(target = "initiator", source = "initiatorId")
    @Mapping(target = "category", source = "categoryId")
    Event toEntity(NewEventDto newEventDto, Long initiatorId, Long categoryId);

    Location toLocation(ru.practicum.dto.LocationDto locationDto);

    @Mapping(target = "id", source = "event.id")
    @Mapping(target = "category", source = "categoryDto")
    @Mapping(target = "initiator", source = "initiatorDto")
    @Mapping(target = "rating", source = "rating")
    EventFullDto toFullDto(Event event, CategoryDto categoryDto, UserShortDto initiatorDto,
                           Long views, Long confirmedRequests, Double rating);

    @Mapping(target = "id", source = "event.id")
    @Mapping(target = "category", source = "categoryDto")
    @Mapping(target = "initiator", source = "initiatorDto")
    @Mapping(target = "rating", source = "rating")
    EventShortDto toShortDto(Event event, CategoryDto categoryDto, UserShortDto initiatorDto,
                             Long views, Long confirmedRequests, Double rating);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdOn", ignore = true)
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "initiator", ignore = true)
    @Mapping(target = "publishedOn", ignore = true)
    @Mapping(target = "state", ignore = true)
    void updateEventFromUserDto(UpdateEventUserRequest request, @MappingTarget Event event);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdOn", ignore = true)
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "initiator", ignore = true)
    @Mapping(target = "publishedOn", ignore = true)
    @Mapping(target = "state", ignore = true)
    @Mapping(target = "location", source = "request.location")
    void updateEventFromAdminDto(UpdateEventAdminRequest request, @MappingTarget Event event);
}
