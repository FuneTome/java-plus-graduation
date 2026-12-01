package ru.practicum.main.clients;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "event-management")
public interface EventClient {
    @GetMapping("/admin/events/check/{categoryId}")
    boolean existsByCategoryId(@PathVariable Long categoryId);
}
