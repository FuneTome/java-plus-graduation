package ru.practicum.stats.collector.controller;

import com.google.protobuf.Empty;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import ru.practicum.ewm.stats.avro.UserActionAvro;
import ru.practicum.ewm.stats.proto.UserActionControllerGrpc;
import ru.practicum.ewm.stats.proto.UserActionProto;
import ru.practicum.stats.collector.mapper.UserActionMapper;

import java.util.concurrent.TimeUnit;

@Slf4j
@GrpcService
@RequiredArgsConstructor
public class UserActionController extends UserActionControllerGrpc.UserActionControllerImplBase {

    private final KafkaTemplate<Long, UserActionAvro> kafkaTemplate;

    @Value("${collector.kafka.topic:stats.user-actions.v1}")
    private String topic;

    @Value("${collector.kafka.send-timeout-seconds:5}")
    private long sendTimeoutSeconds;

    @Override
    public void collectUserAction(UserActionProto request, StreamObserver<Empty> responseObserver) {
        try {
            UserActionAvro avro = UserActionMapper.toAvro(request);
            kafkaTemplate.send(topic, avro.getUserId(), avro).get(sendTimeoutSeconds, TimeUnit.SECONDS);
            log.debug("User action sent: userId={}, eventId={}, action={}",
                    avro.getUserId(), avro.getEventId(), avro.getActionType());

            responseObserver.onNext(Empty.getDefaultInstance());
            responseObserver.onCompleted();
        } catch (IllegalArgumentException e) {
            log.warn("Invalid user action: {}", e.getMessage());
            responseObserver.onError(Status.INVALID_ARGUMENT
                    .withDescription(e.getMessage())
                    .withCause(e)
                    .asRuntimeException());
        } catch (Exception e) {
            log.error("Failed to process user action: userId={}, eventId={}",
                    request.getUserId(), request.getEventId(), e);
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Failed to process user action")
                    .withCause(e)
                    .asRuntimeException());
        }
    }
}
