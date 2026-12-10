package org.bupt.practice.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import org.bupt.practice.entity.Practice;
import org.bupt.practice.vo.PracticeSummaryView;

public interface PracticeMapper extends BaseMapper<Practice> {
    int insertPractice(Practice practice);

    Page<PracticeSummaryView> selectSummaryPage(Page<PracticeSummaryView> page, @Param("studentId") Long studentId,
                                                 @Param("practiceType") int practiceType);

    PracticeSummaryView selectSummary(@Param("id") long id, @Param("studentId") Long studentId);
}
