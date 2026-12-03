package ru.practicum.main.review.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import ru.practicum.dto.RequestStatus;

@FeignClient(name = "request-management")
public interface RequestClient {
    @GetMapping("/internal/requests/exists")
    boolean exists(@RequestParam("requesterId") Long requesterId,
                   @RequestParam("eventId") Long eventId,
                   @RequestParam("status") RequestStatus status);
}
