package org.bupt.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.ArrayTypeHandler;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Getter
@Setter
@TableName(value = "practice", schema = "cskg", autoResultMap = true)
public class Practice {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String title;
    private String description;
    private String selectionMode;
    @TableField("pratice_type")
    private Integer practiceType;
    @TableField(typeHandler = ArrayTypeHandler.class)
    private Short[] chapterNos;
    private Long publisherId;
    private Integer questionCount;
    private BigDecimal totalScore;
    private OffsetDateTime publishedAt;
    private OffsetDateTime deadline;
}
