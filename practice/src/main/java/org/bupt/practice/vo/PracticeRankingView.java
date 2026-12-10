package org.bupt.practice.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class PracticeRankingView {
    private Long rank;
    private String displayName;
    private BigDecimal score;
    private Boolean isMe;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long submissionId;
}
