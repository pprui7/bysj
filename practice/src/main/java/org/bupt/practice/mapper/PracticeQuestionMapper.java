package org.bupt.practice.mapper;

import org.apache.ibatis.annotations.Param;
import org.bupt.practice.entity.PracticeQuestion;

import java.util.List;

public interface PracticeQuestionMapper {
    int insertQuestions(@Param("questions") List<PracticeQuestion> questions);

    List<PracticeQuestion> selectByPracticeId(@Param("practiceId") long practiceId);
}
