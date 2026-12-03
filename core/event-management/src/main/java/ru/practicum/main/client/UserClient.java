package ru.practicum.main.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import ru.practicum.dto.UserShortDto;

import java.util.List;

@FeignClient(name = "user-management")
public interface UserClient {
    @GetMapping("/internal/users/{userId}")
    UserShortDto getUser(@PathVariable("userId") Long userId);

    @GetMapping("/internal/users/by-ids")
    List<UserShortDto> getUsersByIds(@RequestParam("ids") List<Long> ids);

    @GetMapping("/internal/users/{userId}/exists")
    boolean exists(@PathVariable("userId") Long userId);
}
