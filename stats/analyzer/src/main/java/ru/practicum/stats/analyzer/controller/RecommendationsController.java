package ru.practicum.stats.analyzer.controller;

import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;
import ru.practicum.ewm.stats.proto.InteractionsCountRequestProto;
import ru.practicum.ewm.stats.proto.RecommendedEventProto;
import ru.practicum.ewm.stats.proto.RecommendationsControllerGrpc;
import ru.practicum.ewm.stats.proto.SimilarEventsRequestProto;
import ru.practicum.ewm.stats.proto.UserRecommendationsRequestProto;
import ru.practicum.stats.analyzer.service.RecommendationService;

import java.util.List;

@Slf4j
@GrpcService
@RequiredArgsConstructor
public class RecommendationsController extends RecommendationsControllerGrpc.RecommendationsControllerImplBase {

    private final RecommendationService recommendationService;

    @Override
    public void getRecommendationsForUser(UserRecommendationsRequestProto request,
                                          StreamObserver<RecommendedEventProto> responseObserver) {
        try {
            List<RecommendedEventProto> result = recommendationService.getRecommendationsForUser(
                    request.getUserId(), (int) request.getMaxResults());
            result.forEach(responseObserver::onNext);
            responseObserver.onCompleted();
        } catch (Exception e) {
            log.error("getRecommendationsForUser failed for userId={}", request.getUserId(), e);
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Failed to get recommendations")
                    .withCause(e)
                    .asRuntimeException());
        }
    }

    @Override
    public void getSimilarEvents(SimilarEventsRequestProto request,
                                 StreamObserver<RecommendedEventProto> responseObserver) {
        try {
            List<RecommendedEventProto> result = recommendationService.getSimilarEvents(
                    request.getEventId(), request.getUserId(), (int) request.getMaxResults());
            result.forEach(responseObserver::onNext);
            responseObserver.onCompleted();
        } catch (Exception e) {
            log.error("getSimilarEvents failed for eventId={}, userId={}",
                    request.getEventId(), request.getUserId(), e);
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Failed to get similar events")
                    .withCause(e)
                    .asRuntimeException());
        }
    }

    @Override
    public void getInteractionsCount(InteractionsCountRequestProto request,
                                     StreamObserver<RecommendedEventProto> responseObserver) {
        try {
            List<RecommendedEventProto> result = recommendationService.getInteractionsCount(request.getEventIdList());
            result.forEach(responseObserver::onNext);
            responseObserver.onCompleted();
        } catch (Exception e) {
            log.error("getInteractionsCount failed for eventIds={}", request.getEventIdList(), e);
            responseObserver.onError(Status.INTERNAL
                    .withDescription("Failed to get interactions count")
                    .withCause(e)
                    .asRuntimeException());
        }
    }
}
