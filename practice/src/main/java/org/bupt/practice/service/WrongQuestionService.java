package org.bupt.practice.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.bupt.common.exception.BusinessException;
import org.bupt.common.exception.ErrorCode;
import org.bupt.practice.vo.WrongQuestionView;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class WrongQuestionService {
    private static final String WRONG_FROM = """
            FROM cskg.practice_answer a
            JOIN cskg.practice_submission sub ON sub.id = a.submission_id
            JOIN cskg.practice_question pq ON pq.id = a.practice_question_id
            JOIN cskg.exercise e ON e.id = pq.exercise_id
            WHERE sub.student_id = :studentId AND a.is_correct = false
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final ExerciseService exerciseService;
    private final TransactionTemplate transactions;

    public WrongQuestionService(NamedParameterJdbcTemplate jdbc, ExerciseService exerciseService,
                                @Qualifier("practiceTransactions") TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.exerciseService = exerciseService;
        this.transactions = transactions;
    }

    public Page<WrongQuestionView> list(long studentId, Integer chapterNo, Integer sectionId,
                                        Integer knowledgePointId, String sort, int page, int size) {
        if (studentId < 1 || page < 1 || size < 1 || size > 100 ||
                chapterNo != null && (chapterNo < 1 || chapterNo > 32767) ||
                sectionId != null && sectionId < 1 || knowledgePointId != null && knowledgePointId < 1 ||
                !("count".equals(sort) || "knowledge".equals(sort))) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        return transactions.execute(status -> query(studentId, chapterNo, sectionId, knowledgePointId, sort, page, size));
    }

    private Page<WrongQuestionView> query(long studentId, Integer chapterNo, Integer sectionId,
                                          Integer knowledgePointId, String sort, int page, int size) {
        MapSqlParameterSource params = new MapSqlParameterSource("studentId", studentId)
                .addValue("size", size).addValue("offset", (long) (page - 1) * size);
        StringBuilder from = new StringBuilder(WRONG_FROM);
        if (chapterNo != null) { from.append(" AND e.chapter_no = :chapterNo"); params.addValue("chapterNo", chapterNo); }
        if (sectionId != null) { from.append(" AND e.section_id = :sectionId"); params.addValue("sectionId", sectionId); }
        if (knowledgePointId != null) {
            from.append(" AND e.knowledge_point_id = :knowledgePointId");
            params.addValue("knowledgePointId", knowledgePointId);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(DISTINCT e.id) " + from, params, Long.class);
        Page<WrongQuestionView> result = new Page<>(page, size, total == null ? 0 : total);
        if (result.getTotal() == 0) return result;
        String order = "count".equals(sort) ? "COUNT(*) DESC, e.id" :
                "e.chapter_no, e.section_id NULLS LAST, e.knowledge_point_id NULLS LAST, e.id";
        List<WrongRow> rows = jdbc.query("SELECT e.id AS exercise_id, COUNT(*) AS wrong_count " + from +
                        " GROUP BY e.id, e.chapter_no, e.section_id, e.knowledge_point_id ORDER BY " + order +
                        " LIMIT :size OFFSET :offset", params,
                (rs, rowNum) -> new WrongRow(rs.getLong("exercise_id"), rs.getLong("wrong_count")));
        if (rows.isEmpty()) return result;
        List<Long> ids = rows.stream().map(WrongRow::exerciseId).toList();
        Map<Long, List<WrongQuestionView.Occurrence>> occurrences = new HashMap<>();
        jdbc.query("""
                SELECT pq.exercise_id, p.id AS practice_id, p.title,
                       (sub.submitted_at AT TIME ZONE 'Asia/Shanghai')::date AS submitted_date
                FROM cskg.practice_answer a
                JOIN cskg.practice_submission sub ON sub.id = a.submission_id
                JOIN cskg.practice_question pq ON pq.id = a.practice_question_id
                JOIN cskg.practice p ON p.id = sub.practice_id
                WHERE sub.student_id = :studentId AND a.is_correct = false
                  AND pq.exercise_id IN (:ids)
                ORDER BY sub.submitted_at DESC, sub.id DESC
                """, new MapSqlParameterSource("studentId", studentId).addValue("ids", ids), rs -> {
            occurrences.computeIfAbsent(rs.getLong("exercise_id"), ignored -> new ArrayList<>())
                    .add(new WrongQuestionView.Occurrence(rs.getLong("practice_id"), rs.getString("title"),
                            rs.getDate("submitted_date").toLocalDate()));
        });
        var questions = exerciseService.viewsByIds(ids);
        result.setRecords(rows.stream().map(row -> new WrongQuestionView(questions.get(row.exerciseId()),
                row.wrongCount(), occurrences.getOrDefault(row.exerciseId(), List.of()))).toList());
        return result;
    }

    private record WrongRow(long exerciseId, long wrongCount) { }
}
