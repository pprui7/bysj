package org.bupt.practice.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import org.bupt.practice.entity.PracticeSubmission;
import org.bupt.practice.vo.PracticeRankingView;
import org.bupt.practice.vo.PracticeStatisticsView;

import java.util.List;

public interface PracticeSubmissionMapper extends BaseMapper<PracticeSubmission> {
    Page<PracticeRankingView> selectRankingPage(Page<PracticeRankingView> page,
                                               @Param("practiceId") long practiceId,
                                               @Param("userId") long userId);

    List<PracticeStatisticsView.ChapterAccuracy> selectChapterAccuracy(@Param("practiceId") long practiceId);

    List<PracticeStatisticsView.ScoreBucket> selectScoreBuckets(@Param("practiceId") long practiceId);

    List<PracticeStatisticsView.WrongQuestion> selectWrongTop5(@Param("practiceId") long practiceId);
}
