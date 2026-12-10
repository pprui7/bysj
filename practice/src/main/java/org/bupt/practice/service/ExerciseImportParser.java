package org.bupt.practice.service;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.bupt.common.exception.BusinessException;
import org.bupt.common.exception.ErrorCode;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class ExerciseImportParser {
    static final List<String> HEADERS = List.of("章", "节", "知识点", "题目", "A", "B", "C", "D", "正确答案");
    private static final int MAX_ROWS = 500;

    private ExerciseImportParser() {
    }

    static List<ImportRow> parse(MultipartFile file) {
        if (file.isEmpty()) throw invalid("文件不能为空");
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        try {
            List<ImportRow> rows;
            if (name.endsWith(".csv")) rows = parseCsv(file);
            else if (name.endsWith(".xlsx") || name.endsWith(".xls")) rows = parseExcel(file);
            else throw invalid("仅支持 CSV、XLSX 或 XLS 文件");
            if (rows.isEmpty()) throw invalid("文件中没有题目");
            return rows;
        } catch (BusinessException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw invalid("文件无法解析，请检查格式和模板列名");
        }
    }

    private static List<ImportRow> parseCsv(MultipartFile file) throws IOException {
        List<ImportRow> rows = new ArrayList<>();
        byte[] content = file.getBytes();
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(content)).toString();
        } catch (CharacterCodingException exception) {
            text = new String(content, Charset.forName("GB18030"));
        }
        try (CSVParser parser = CSVFormat.DEFAULT.parse(new StringReader(text))) {
            boolean header = true;
            for (CSVRecord record : parser) {
                List<String> cells = new ArrayList<>();
                record.forEach(cells::add);
                if (header) {
                    checkHeaders(cells);
                    header = false;
                } else {
                    append(rows, (int) record.getRecordNumber(), cells);
                }
            }
            if (header) throw invalid("文件缺少表头");
        }
        return rows;
    }

    private static List<ImportRow> parseExcel(MultipartFile file) throws IOException {
        List<ImportRow> rows = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            if (workbook.getNumberOfSheets() < 1) throw invalid("文件缺少工作表");
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.CHINA);
            boolean header = true;
            for (Row row : sheet) {
                List<String> cells = new ArrayList<>();
                for (int column = 0; column < HEADERS.size(); column++) {
                    cells.add(formatter.formatCellValue(row.getCell(column, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL)));
                }
                for (int column = HEADERS.size(); column < row.getLastCellNum(); column++) {
                    if (!formatter.formatCellValue(row.getCell(column)).isBlank()) {
                        throw invalid("第 " + (row.getRowNum() + 1) + " 行：列数应为 9");
                    }
                }
                if (header) {
                    checkHeaders(cells);
                    header = false;
                } else {
                    append(rows, row.getRowNum() + 1, cells);
                }
            }
            if (header) throw invalid("文件缺少表头");
        }
        return rows;
    }

    private static void checkHeaders(List<String> cells) {
        if (cells.size() != HEADERS.size()) throw invalid("表头必须是：" + String.join("、", HEADERS));
        for (int index = 0; index < HEADERS.size(); index++) {
            String actual = cells.get(index).replace("\uFEFF", "").trim();
            if (!HEADERS.get(index).equals(actual)) throw invalid("表头必须是：" + String.join("、", HEADERS));
        }
    }

    private static void append(List<ImportRow> rows, int line, List<String> raw) {
        if (raw.stream().allMatch(String::isBlank)) return;
        if (raw.size() != HEADERS.size()) throw invalid("第 " + line + " 行：列数应为 9");
        if (rows.size() >= MAX_ROWS) throw invalid("每次最多导入 500 题");
        List<String> cells = raw.stream().map(String::trim).toList();
        rows.add(new ImportRow(line, cells.get(0), cells.get(1), cells.get(2), cells.get(3),
                cells.get(4), cells.get(5), cells.get(6), cells.get(7), cells.get(8)));
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.BAD_REQUEST, message);
    }

    record ImportRow(int line, String chapter, String section, String point, String stem,
                     String optionA, String optionB, String optionC, String optionD, String answer) {
    }
}
