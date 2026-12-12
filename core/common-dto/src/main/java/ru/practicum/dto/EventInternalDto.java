package ru.practicum.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

import static ru.practicum.dto.util.EwmConstants.DATE_TIME_FORMAT;

public record EventInternalDto(
        Long id,
        String title,
        String annotation,
        String description,
        Long categoryId,
        Long initiatorId,

        @JsonFormat(pattern = DATE_TIME_FORMAT)
        LocalDateTime createdOn,

        @JsonFormat(pattern = DATE_TIME_FORMAT)
        LocalDateTime eventDate,

        @JsonFormat(pattern = DATE_TIME_FORMAT)
        LocalDateTime publishedOn,

        Double lat,
        Double lon,
        Boolean paid,
        Integer participantLimit,
        Boolean requestModeration,
        EventState state
) {
}
