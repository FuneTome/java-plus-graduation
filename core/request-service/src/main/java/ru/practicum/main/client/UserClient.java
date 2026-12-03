package ru.practicum.main.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "user-management")
public interface UserClient {
    @GetMapping("/internal/users/{userId}/exists")
    boolean exists(@PathVariable("userId") Long userId);
}
