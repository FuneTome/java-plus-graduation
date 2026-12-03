package ru.yandex.practicum.time;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Central entry point for the test clock.
 *
 * <p>The end-to-end tests change the application time through a single
 * {@code PUT /test/time} call. Since the monolith was split into several
 * services, the value has to be propagated to every service that exposes its
 * own test time endpoint, otherwise services relying on
 * {@code TimeProvider} (for example the review service) would still use the
 * real system clock.</p>
 */
@RestController
@RequestMapping("/test/time")
@Profile("test")
public class TestTimeController {

    private static final Logger log = LoggerFactory.getLogger(TestTimeController.class);

    private static final List<String> TEST_TIME_SERVICES = List.of(
            "event-management",
            "review-service",
            "request-management",
            "user-management",
            "category-service",
            "compilation-service"
    );

    private final DiscoveryClient discoveryClient;
    private final WebClient webClient;
    private final AtomicReference<LocalDateTime> currentTime = new AtomicReference<>(LocalDateTime.now());

    public TestTimeController(DiscoveryClient discoveryClient, WebClient.Builder webClientBuilder) {
        this.discoveryClient = discoveryClient;
        this.webClient = webClientBuilder.build();
    }

    @PutMapping
    public Mono<ResponseEntity<Void>> setTime(@RequestBody LocalDateTime dateTime) {
        currentTime.set(dateTime);

        List<Mono<Void>> calls = TEST_TIME_SERVICES.stream()
                .flatMap(serviceId -> discoveryClient.getInstances(serviceId).stream())
                .map(instance -> putToInstance(instance, dateTime))
                .toList();

        return Flux.merge(calls)
                .then(Mono.just(ResponseEntity.ok().<Void>build()));
    }

    @GetMapping
    public LocalDateTime getTime() {
        return currentTime.get();
    }

    private Mono<Void> putToInstance(ServiceInstance instance, LocalDateTime dateTime) {
        String url = instance.getUri() + "/test/time";

        return webClient.put()
                .uri(url)
                .bodyValue(dateTime)
                .retrieve()
                .toBodilessEntity()
                .then()
                .onErrorResume(error -> {
                    log.warn("Failed to set test time on {}: {}", url, error.getMessage());
                    return Mono.empty();
                });
    }
}
