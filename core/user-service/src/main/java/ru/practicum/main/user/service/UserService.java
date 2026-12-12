package ru.practicum.main.user.service;

import ru.practicum.dto.UserShortDto;
import ru.practicum.main.user.dto.NewUserRequest;
import ru.practicum.main.user.dto.UserDto;

import java.util.List;

public interface UserService {
    List<UserDto> getUsers(List<Long> ids, int from, int size);

    UserDto createUser(NewUserRequest user);

    void deleteUser(long userId);

    UserShortDto getUserShortById(Long userId);

    List<UserShortDto> getUsersByIds(List<Long> ids);

    boolean exists(Long userId);
}
