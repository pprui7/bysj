package org.bupt.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName(value = "practice_question", schema = "cskg")
public class PracticeQuestion {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long practiceId;
    private Long exerciseId;
    private BigDecimal score;
    // Loaded by the detail query; not stored in practice_question.
    @TableField(exist = false)
    private Exercise exercise;
}
