package org.bupt.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName(value = "practice_answer", schema = "cskg")
public class PracticeAnswer {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long submissionId;
    private Long practiceQuestionId;
    private String answer;
    @TableField("is_correct")
    private Boolean correct;
    private BigDecimal score;
    @TableField("correct_answer")
    private String correctAnswer;

}
