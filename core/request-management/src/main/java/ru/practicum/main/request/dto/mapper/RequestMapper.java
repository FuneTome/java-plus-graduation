package ru.practicum.main.request.dto.mapper;

import org.mapstruct.Mapper;
import ru.practicum.dto.ParticipationRequestDto;
import ru.practicum.main.request.model.ParticipationRequest;

@Mapper(componentModel = "spring")
public interface RequestMapper {

    ParticipationRequestDto toDtoOut(ParticipationRequest requestEntity);
}
