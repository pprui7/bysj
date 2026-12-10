package org.bupt.practice.vo;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Explicit XML projection; does not contain question answers. */
@Getter
@Setter
public class PracticeSummaryView {
    private Long id;
    private String title;
    private String description;
    private String selectionMode;
    private Integer practiceType;
    private Short[] chapterNos;
    private Long publisherId;
    private Integer questionCount;
    private BigDecimal totalScore;
    private OffsetDateTime publishedAt;
    private OffsetDateTime deadline;
    // null for teachers, who do not have a student submission state.
    private Boolean submitted;
    private BigDecimal myScore;
}
