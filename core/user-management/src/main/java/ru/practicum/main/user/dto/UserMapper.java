package ru.practicum.main.user.dto;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import ru.practicum.dto.UserShortDto;
import ru.practicum.main.user.model.User;

@Mapper(componentModel = "spring")
public interface UserMapper {
    @Mapping(target = "id", ignore = true)
    User toUser(NewUserRequest dto);

    @Mapping(target = "rating", ignore = true)
    UserDto toUserDtoOut(User entity);

    @Mapping(target = "rating", ignore = true)
    UserShortDto toUserShortDto(User user);
}
