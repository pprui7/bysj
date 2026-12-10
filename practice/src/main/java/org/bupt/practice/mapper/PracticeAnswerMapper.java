package org.bupt.practice.mapper;

import org.apache.ibatis.annotations.Param;
import org.bupt.practice.entity.PracticeAnswer;

import java.util.List;

public interface PracticeAnswerMapper {
    int insertAnswers(@Param("answers") List<PracticeAnswer> answers);

    List<PracticeAnswer> selectBySubmissionId(@Param("submissionId") long submissionId);
}
