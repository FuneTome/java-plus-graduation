package ru.practicum.main.event.stats;

import com.google.protobuf.Timestamp;
import io.grpc.StatusRuntimeException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.springframework.stereotype.Component;
import ru.practicum.ewm.stats.proto.ActionTypeProto;
import ru.practicum.ewm.stats.proto.InteractionsCountRequestProto;
import ru.practicum.ewm.stats.proto.RecommendationsControllerGrpc;
import ru.practicum.ewm.stats.proto.RecommendedEventProto;
import ru.practicum.ewm.stats.proto.SimilarEventsRequestProto;
import ru.practicum.ewm.stats.proto.UserActionControllerGrpc;
import ru.practicum.ewm.stats.proto.UserActionProto;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class RecommendationsClient {

    @GrpcClient("collector")
    private UserActionControllerGrpc.UserActionControllerBlockingStub collectorStub;

    @GrpcClient("analyzer")
    private RecommendationsControllerGrpc.RecommendationsControllerBlockingStub analyzerStub;

    public void collectView(long userId, long eventId) {
        collect(userId, eventId, ActionTypeProto.ACTION_VIEW);
    }

    public void collectLike(long userId, long eventId) {
        collect(userId, eventId, ActionTypeProto.ACTION_LIKE);
    }

    public void collectRegister(long userId, long eventId) {
        collect(userId, eventId, ActionTypeProto.ACTION_REGISTER);
    }

    public Map<Long, Double> getInteractionsScores(List<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            InteractionsCountRequestProto request = InteractionsCountRequestProto.newBuilder()
                    .addAllEventId(eventIds)
                    .build();
            Iterator<RecommendedEventProto> it = analyzerStub.getInteractionsCount(request);
            Map<Long, Double> result = new HashMap<>();
            while (it.hasNext()) {
                RecommendedEventProto proto = it.next();
                result.put(proto.getEventId(), proto.getScore());
            }
            return result;
        } catch (StatusRuntimeException e) {
            log.warn("Failed to fetch interactions count from analyzer: {}", e.getStatus());
            return Collections.emptyMap();
        } catch (RuntimeException e) {
            log.warn("Failed to fetch interactions count from analyzer: {}", e.getMessage());
            return Collections.emptyMap();
        }
    }

    public List<RecommendedEventProto> getSimilarEvents(long eventId, long userId, int maxResults) {
        try {
            SimilarEventsRequestProto request = SimilarEventsRequestProto.newBuilder()
                    .setEventId(eventId)
                    .setUserId(userId)
                    .setMaxResults(maxResults)
                    .build();
            Iterator<RecommendedEventProto> it = analyzerStub.getSimilarEvents(request);
            List<RecommendedEventProto> result = new ArrayList<>();
            while (it.hasNext()) {
                result.add(it.next());
            }
            return result;
        } catch (RuntimeException e) {
            log.warn("Failed to fetch similar events from analyzer: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private void collect(long userId, long eventId, ActionTypeProto actionType) {
        try {
            Instant now = Instant.now();
            UserActionProto request = UserActionProto.newBuilder()
                    .setUserId(userId)
                    .setEventId(eventId)
                    .setActionType(actionType)
                    .setTimestamp(Timestamp.newBuilder()
                            .setSeconds(now.getEpochSecond())
                            .setNanos(now.getNano())
                            .build())
                    .build();
            collectorStub.collectUserAction(request);
        } catch (RuntimeException e) {
            // Collector interaction must not break core business flow.
            log.warn("Failed to send user action to collector: userId={}, eventId={}, action={}, err={}",
                    userId, eventId, actionType, e.getMessage());
        }
    }
}
