package org.bupt.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.bupt.common.exception.BusinessException;
import org.bupt.common.exception.ErrorCode;
import org.bupt.practice.entity.Exercise;
import org.bupt.practice.dto.CreateExerciseRequest;
import org.bupt.practice.mapper.ExerciseMapper;
import org.bupt.practice.vo.ExerciseKnowledgeView;
import org.bupt.practice.vo.ExerciseView;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ExerciseService {
    private final ExerciseMapper exerciseMapper;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate exerciseWriteTransactions;

    public ExerciseService(ExerciseMapper exerciseMapper, JdbcTemplate jdbcTemplate,
                           @Qualifier("exerciseWriteTransactions") TransactionTemplate exerciseWriteTransactions) {
        this.exerciseMapper = exerciseMapper;
        this.jdbcTemplate = jdbcTemplate;
        this.exerciseWriteTransactions = exerciseWriteTransactions;
    }

    public List<ExerciseKnowledgeView> knowledge() {
        return exerciseMapper.selectKnowledge();
    }

    public ExerciseView create(CreateExerciseRequest request) {
        return exerciseWriteTransactions.execute(status -> {
            ExerciseKnowledgeView point = exerciseMapper.selectKnowledgePoint(
                    request.chapterNo(), request.sectionId(), request.knowledgePointId());
            if (point == null) throw new BusinessException(ErrorCode.BAD_REQUEST);
            jdbcTemplate.queryForObject("SELECT pg_advisory_xact_lock(182738, ?)",
                    (rs, rowNum) -> true, request.chapterNo());
            Exercise exercise = new Exercise();
            exercise.setChapterNo(request.chapterNo());
            exercise.setSectionId(point.sectionId());
            exercise.setSectionName(point.sectionName());
            exercise.setQuestionNo(exerciseMapper.maxQuestionNo(request.chapterNo()) + 1);
            exercise.setQuestionType("single_choice");
            exercise.setKnowledgePointId(point.knowledgePointId());
            exercise.setKnowledgePoint(point.knowledgePointName());
            exercise.setStem(request.stem().trim());
            exercise.setOptionA(request.optionA().trim());
            exercise.setOptionB(request.optionB().trim());
            exercise.setOptionC(request.optionC().trim());
            exercise.setOptionD(request.optionD().trim());
            exercise.setAnswer(request.answer());
            exercise.setSourceFile("teacher-entry:" + UUID.randomUUID());
            exercise.setSourceParagraph(1);
            exercise.setSourceText(exercise.getStem());
            exerciseMapper.insertTeacherExercise(exercise);
            return ExerciseView.from(exercise, true);
        });
    }

    public int importFile(MultipartFile file) {
        List<ExerciseImportParser.ImportRow> rows = ExerciseImportParser.parse(file);
        return exerciseWriteTransactions.execute(status -> importRows(rows));
    }

    private int importRows(List<ExerciseImportParser.ImportRow> rows) {
        Map<KnowledgeKey, ExerciseKnowledgeView> points = exerciseMapper.selectKnowledge().stream()
                .filter(item -> item.knowledgePointId() != null)
                .collect(Collectors.toMap(item -> new KnowledgeKey(item.chapterName(), item.sectionName(),
                        item.knowledgePointName()), Function.identity(), (first, ignored) -> first));
        Map<KnowledgeKey, ExerciseKnowledgeView> pointsById = points.values().stream()
                .collect(Collectors.toMap(item -> new KnowledgeKey(String.valueOf(item.chapterNo()),
                        String.valueOf(item.sectionId()), String.valueOf(item.knowledgePointId())),
                        Function.identity(), (first, ignored) -> first));
        List<ResolvedImportRow> resolved = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (var row : rows) {
            List<String> missing = new ArrayList<>();
            boolean hasChapter = !row.chapter().isBlank();
            boolean hasSection = !row.section().isBlank();
            boolean hasPoint = !row.point().isBlank();
            boolean hasAnswer = !row.answer().isBlank();
            if (!hasChapter) missing.add("章");
            if (!hasSection) missing.add("节");
            if (!hasPoint) missing.add("知识点");
            if (row.stem().isBlank()) missing.add("题目");
            if (row.optionA().isBlank()) missing.add("选项 A");
            if (row.optionB().isBlank()) missing.add("选项 B");
            if (row.optionC().isBlank()) missing.add("选项 C");
            if (row.optionD().isBlank()) missing.add("选项 D");
            if (!hasAnswer) missing.add("正确答案");
            List<String> rowErrors = new ArrayList<>();
            if (!missing.isEmpty()) rowErrors.add(String.join("、", missing) + "不能为空");
            if (hasAnswer && !row.answer().matches("[ABCD]")) {
                rowErrors.add("正确答案只能是 A、B、C 或 D");
            }
            ExerciseKnowledgeView point = null;
            if (hasChapter && hasSection && hasPoint) {
                KnowledgeKey key = new KnowledgeKey(row.chapter(), row.section(), row.point());
                point = points.get(key);
                if (point == null) point = pointsById.get(key);
                if (point == null || point.chapterNo() < 1 || point.chapterNo() > 32767) {
                    rowErrors.add("章、节和知识点的名称或 ID 不匹配");
                }
            }
            if (!rowErrors.isEmpty()) {
                errors.add("第 " + row.line() + " 行：" + String.join("；", rowErrors));
                continue;
            }
            resolved.add(new ResolvedImportRow(row, point));
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "导入失败，共 " + errors.size() + " 行有误：\n" + String.join("\n", errors));
        }

        Map<Integer, Integer> questionNumbers = new HashMap<>();
        resolved.stream().map(item -> item.point().chapterNo()).distinct().sorted().forEach(chapterNo -> {
            jdbcTemplate.queryForObject("SELECT pg_advisory_xact_lock(182738, ?)",
                    (rs, rowNum) -> true, chapterNo);
            questionNumbers.put(chapterNo, exerciseMapper.maxQuestionNo(chapterNo));
        });
        List<NumberedImportRow> numbered = new ArrayList<>();
        for (var item : resolved) {
            int chapterNo = item.point().chapterNo();
            int questionNo = questionNumbers.merge(chapterNo, 1, Integer::sum);
            numbered.add(new NumberedImportRow(item.row(), item.point(), questionNo));
        }
        String sourceFile = "teacher-import:" + UUID.randomUUID();
        jdbcTemplate.batchUpdate("""
                INSERT INTO cskg.exercise (chapter_no, section_id, question_no, question_type, knowledge_point_id,
                    knowledge_point, stem, option_a, option_b, option_c, option_d, answer,
                    source_file, source_paragraph, source_text)
                VALUES (?, ?, ?, 'single_choice', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, numbered, 100, (statement, item) -> {
            var row = item.row();
            statement.setInt(1, item.point().chapterNo());
            statement.setInt(2, item.point().sectionId());
            statement.setInt(3, item.questionNo());
            statement.setInt(4, item.point().knowledgePointId());
            statement.setString(5, item.point().knowledgePointName());
            statement.setString(6, row.stem());
            statement.setString(7, row.optionA());
            statement.setString(8, row.optionB());
            statement.setString(9, row.optionC());
            statement.setString(10, row.optionD());
            statement.setString(11, row.answer());
            statement.setString(12, sourceFile);
            statement.setInt(13, row.line());
            statement.setString(14, row.stem());
        });
        return numbered.size();
    }

    private record KnowledgeKey(String chapter, String section, String point) { }
    private record ResolvedImportRow(ExerciseImportParser.ImportRow row, ExerciseKnowledgeView point) { }
    private record NumberedImportRow(ExerciseImportParser.ImportRow row, ExerciseKnowledgeView point,
                                     int questionNo) { }

    public List<Integer> chapters() {
        return exerciseMapper.selectList(Wrappers.<Exercise>lambdaQuery()
                .select(Exercise::getChapterNo)
                .between(Exercise::getChapterNo, 1, 32767)
                .groupBy(Exercise::getChapterNo)
                .orderByAsc(Exercise::getChapterNo)).stream()
                .map(Exercise::getChapterNo).toList();
    }

    public List<ExerciseView> candidates(int chapterNo) {
        if (chapterNo < 1 || chapterNo > 32767) throw new BusinessException(ErrorCode.BAD_REQUEST);
        List<Exercise> exercises = exerciseMapper.selectList(readableColumns(true)
                .eq(Exercise::getChapterNo, chapterNo)
                .orderByAsc(Exercise::getQuestionNo, Exercise::getId));
        attachSectionNames(exercises);
        return exercises.stream().map(exercise -> ExerciseView.from(exercise, true)).toList();
    }

    public Map<Long, ExerciseView> viewsByIds(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        List<Exercise> exercises = exerciseMapper.selectList(readableColumns(true).in(Exercise::getId, ids));
        attachSectionNames(exercises);
        return exercises.stream().collect(Collectors.toMap(Exercise::getId,
                exercise -> ExerciseView.from(exercise, true)));
    }

    public Page<ExerciseView> list(Integer chapterNo, int page, int size, boolean includeAnswer) {
        if (page < 1 || size < 1 || size > 100 || (chapterNo != null && chapterNo < 1)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        LambdaQueryWrapper<Exercise> queryWrapper = readableColumns(includeAnswer)
                .eq(chapterNo != null, Exercise::getChapterNo, chapterNo)
                .orderByAsc(Exercise::getChapterNo, Exercise::getQuestionNo, Exercise::getId);
        Page<Exercise> exercisePage = exerciseMapper.selectPage(new Page<Exercise>(page, size), queryWrapper);
        attachSectionNames(exercisePage.getRecords());
        Page<ExerciseView> result = new Page<>(exercisePage.getCurrent(), exercisePage.getSize(), exercisePage.getTotal());
        result.setRecords(exercisePage.getRecords().stream()
                .map(exercise -> ExerciseView.from(exercise, includeAnswer)).toList());
        return result;
    }

    public ExerciseView getById(long id, boolean includeAnswer) {
        if (id < 1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        Exercise exercise = exerciseMapper.selectOne(readableColumns(includeAnswer).eq(Exercise::getId, id));
        if (exercise == null) {
            throw new BusinessException(ErrorCode.EXERCISE_NOT_FOUND);
        }
        attachSectionNames(List.of(exercise));
        return ExerciseView.from(exercise, includeAnswer);
    }

    private void attachSectionNames(List<Exercise> exercises) {
        if (exercises.isEmpty()) return;
        Map<Integer, String> names = jdbcTemplate.query("SELECT id, section_name FROM section",
                result -> {
                    Map<Integer, String> resultMap = new HashMap<>();
                    while (result.next()) resultMap.put(result.getInt("id"), result.getString("section_name"));
                    return resultMap;
                });
        for (Exercise exercise : exercises) exercise.setSectionName(names.get(exercise.getSectionId()));
    }

    private LambdaQueryWrapper<Exercise> readableColumns(boolean includeAnswer) {
        // Never load source text for public query endpoints; it may contain answers.
        // Answer selection follows the caller's confirmed includeAnswer policy.
        return Wrappers.<Exercise>lambdaQuery().select(Exercise.class, field -> switch (field.getProperty()) {
            case "sourceFile", "sourceParagraph", "sourceText", "createdAt" -> false;
            case "answer" -> includeAnswer;
            default -> true;
        });
    }
}
