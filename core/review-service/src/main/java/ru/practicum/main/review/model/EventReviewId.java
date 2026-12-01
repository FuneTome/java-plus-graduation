package ru.practicum.main.review.model;

import lombok.*;

@Builder
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@EqualsAndHashCode
public class EventReviewId {
    private Long rater;
    private Long event;
}
