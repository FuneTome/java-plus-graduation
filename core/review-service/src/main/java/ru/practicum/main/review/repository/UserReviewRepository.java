package ru.practicum.main.review.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.practicum.dto.UserRating;
import ru.practicum.main.review.model.UserReview;
import ru.practicum.main.review.model.UserReviewId;

import java.util.List;

public interface UserReviewRepository extends JpaRepository<UserReview, UserReviewId> {
    @Query("""
            SELECT new ru.practicum.dto.UserRating(ur.targetId, AVG(ur.score))
            FROM UserReview ur
            WHERE ur.targetId IN :targetIds
            GROUP BY ur.targetId
            """)
    List<UserRating> findAverageScoresByTargetIds(@Param("targetIds") List<Long> targetIds);

    @Query("""
            SELECT COUNT(ur) > 0
            FROM UserReview ur
            WHERE ur.raterId = :raterId
              AND ur.eventId = :eventId
              AND ur.targetId = :targetId
            """)
    boolean existsByParams(
            @Param("raterId") long raterId,
            @Param("eventId") long eventId,
            @Param("targetId") long targetId
    );
}
