package ru.practicum.main.review.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.proxy.HibernateProxy;

import java.util.Objects;

import static ru.practicum.main.util.EwmConstants.MAX_REVIEW_COMMENT_LENGTH;

@Table(name = "users_reviews")
@Entity
@IdClass(UserReviewId.class)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserReview {
    @Id
    @Column(name = "rater_id", nullable = false)
    private Long raterId;

    @Id
    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Id
    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Column(name = "score", nullable = false)
    private Integer score;

    @Column(name = "comment", length = MAX_REVIEW_COMMENT_LENGTH)
    private String comment;

    @Override
    public final boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null) {
            return false;
        }
        Class<?> objectEffectiveClass = o instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                : o.getClass();
        Class<?> thisEffectiveClass = this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                : this.getClass();
        if (thisEffectiveClass != objectEffectiveClass) {
            return false;
        }
        UserReview that = (UserReview) o;
        return getRaterId() != null && Objects.equals(getRaterId(), that.getRaterId())
                && getTargetId() != null && Objects.equals(getTargetId(), that.getTargetId())
                && getEventId() != null && Objects.equals(getEventId(), that.getEventId());
    }

    @Override
    public final int hashCode() {
        return Objects.hash(raterId, targetId, eventId);
    }
}
