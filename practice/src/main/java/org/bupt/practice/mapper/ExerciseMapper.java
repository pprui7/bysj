package org.bupt.practice.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.bupt.practice.entity.Exercise;
import org.bupt.practice.vo.ExerciseKnowledgeView;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface ExerciseMapper extends BaseMapper<Exercise> {
    @Select("""
            SELECT c.id AS "chapterNo", c.chapter_name AS "chapterName",
                   s.id AS "sectionId", s.section_name AS "sectionName",
                   kp.id AS "knowledgePointId", kp.knowledge_point_name AS "knowledgePointName"
            FROM chapter c
            LEFT JOIN section s ON s.chapter_id = c.id
            LEFT JOIN knowledge_point kp ON kp.section_id = s.id AND kp.chapter_id = c.id
            ORDER BY c.id, s.id, kp.id
            """)
    List<ExerciseKnowledgeView> selectKnowledge();

    @Select("""
            SELECT c.id AS "chapterNo", c.chapter_name AS "chapterName",
                   s.id AS "sectionId", s.section_name AS "sectionName",
                   kp.id AS "knowledgePointId", kp.knowledge_point_name AS "knowledgePointName"
            FROM knowledge_point kp
            JOIN section s ON s.id = kp.section_id AND s.chapter_id = kp.chapter_id
            JOIN chapter c ON c.id = s.chapter_id
            WHERE c.id = #{chapterNo} AND s.id = #{sectionId} AND kp.id = #{knowledgePointId}
            """)
    ExerciseKnowledgeView selectKnowledgePoint(int chapterNo, int sectionId, int knowledgePointId);

    @Select("SELECT COALESCE(MAX(question_no), 0) FROM cskg.exercise WHERE chapter_no = #{chapterNo}")
    int maxQuestionNo(int chapterNo);

    @Insert("""
            INSERT INTO cskg.exercise (chapter_no, section_id, question_no, question_type, knowledge_point_id,
                knowledge_point, stem, option_a, option_b, option_c, option_d, answer,
                source_file, source_paragraph, source_text)
            VALUES (#{chapterNo}, #{sectionId}, #{questionNo}, 'single_choice', #{knowledgePointId},
                #{knowledgePoint}, #{stem}, #{optionA}, #{optionB}, #{optionC}, #{optionD},
                #{answer}, #{sourceFile}, 1, #{sourceText})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertTeacherExercise(Exercise exercise);
}
