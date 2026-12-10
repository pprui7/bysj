package org.bupt.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Getter
@Setter
@TableName(value = "practice_submission", schema = "cskg")
public class PracticeSubmission {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long practiceId;
    private Long studentId;
    private BigDecimal totalScore;
    private Integer correctCount;
    private OffsetDateTime submittedAt;
}
