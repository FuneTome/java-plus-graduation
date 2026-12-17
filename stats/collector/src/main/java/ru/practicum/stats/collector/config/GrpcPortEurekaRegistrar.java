package ru.practicum.stats.collector.config;

import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.event.GrpcServerStartedEvent;
import org.springframework.cloud.netflix.eureka.serviceregistry.EurekaRegistration;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
public class GrpcPortEurekaRegistrar {

    private final EurekaRegistration eurekaRegistration;

    public GrpcPortEurekaRegistrar(EurekaRegistration eurekaRegistration) {
        this.eurekaRegistration = eurekaRegistration;
    }

    @EventListener
    public void onGrpcServerStarted(GrpcServerStartedEvent event) {
        int port = event.getServer().getPort();
        Map<String, String> metadata = new HashMap<>(eurekaRegistration.getApplicationInfoManager()
                .getInfo().getMetadata());
        metadata.put("gRPC_port", String.valueOf(port));
        eurekaRegistration.getInstanceConfig().getMetadataMap().put("gRPC_port", String.valueOf(port));
        eurekaRegistration.getApplicationInfoManager().registerAppMetadata(metadata);
        log.info("Registered actual gRPC port {} in Eureka metadata", port);
    }
}
