package ru.practicum.main.user.service;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.dto.UserRating;
import ru.practicum.dto.UserShortDto;
import ru.practicum.main.client.ReviewClient;
import ru.practicum.main.exception.ConflictException;
import ru.practicum.main.exception.NotFoundException;
import ru.practicum.main.user.dto.NewUserRequest;
import ru.practicum.main.user.dto.UserDto;
import ru.practicum.main.user.dto.UserMapper;
import ru.practicum.main.user.model.User;
import ru.practicum.main.user.repository.UserRepository;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@AllArgsConstructor
@Service
@Transactional
public class UserServiceImpl implements UserService {
    private final UserRepository userRepository;
    private final UserMapper mapper;
    private final ReviewClient reviewClient;

    @Override
    @Transactional(readOnly = true)
    public List<UserDto> getUsers(List<Long> ids, int from, int size) {
        List<User> users;
        if (ids == null) {
            users = userRepository.getUsersWithoutIds(from, size);
        } else {
            users = userRepository.findAllById(ids);
        }

        List<Long> userIds = users.stream()
                .map(User::getId)
                .toList();

        Map<Long, Double> ratingMap = getRatingMap(userIds);

        return users.stream()
                .map(user -> {
                    UserDto dto = mapper.toUserDtoOut(user);
                    Double rating = ratingMap.getOrDefault(user.getId(), 0.0);
                    dto.setRating(rating);
                    return dto;
                })
                .toList();
    }

    private Map<Long, Double> getRatingMap(List<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }

        try {
            List<UserRating> ratings = reviewClient.getUserRatings(userIds);
            return ratings.stream()
                    .collect(Collectors.toMap(
                            UserRating::userId,
                            UserRating::rating
                    ));
        } catch (RuntimeException exception) {
            log.warn("Failed to fetch user ratings, default ratings will be used: {}",
                    exception.getMessage());
            return Map.of();
        }
    }

    @Override
    public UserDto createUser(NewUserRequest newUser) {
        if (userRepository.existsByEmail(newUser.getEmail())) {
            throw new ConflictException("Юзер с данным email = " + newUser.getEmail() + " уже существует");
        }
        User user = mapper.toUser(newUser);
        return mapper.toUserDtoOut(userRepository.save(user));
    }

    @Override
    public void deleteUser(long userId) {
        userRepository.findById(userId).orElseThrow(()
                -> new NotFoundException("Юзер с id = " + userId + " не найден"));

        userRepository.deleteById(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public UserShortDto getUserShortById(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User with id = " + userId + " not found"));
        return mapper.toUserShortDto(user);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserShortDto> getUsersByIds(List<Long> ids) {
        return userRepository.findAllById(ids).stream()
                .map(mapper::toUserShortDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean exists(Long userId) {
        return userRepository.existsById(userId);
    }
}
