package org.bupt.practice.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** Persistence model only. Controllers return an explicit role-aware view. */
@Getter
@Setter
@TableName(value = "exercise", schema = "cskg")
public class Exercise {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer chapterNo;
    private Integer sectionId;
    @TableField(exist = false)
    private String sectionName;
    private Integer questionNo;
    private String questionType;
    private String knowledgePoint;
    private Integer knowledgePointId;
    private String stem;
    private String optionA;
    private String optionB;
    private String optionC;
    private String optionD;
    private String answer;
    private String sourceFile;
    private Integer sourceParagraph;
    private String sourceText;
    private OffsetDateTime createdAt;
}
