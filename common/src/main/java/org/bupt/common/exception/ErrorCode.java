package org.bupt.common.exception;

public enum ErrorCode {
    BAD_REQUEST("400", "请求参数不合法"),
    EXERCISE_NOT_FOUND("404", "习题不存在"),
    CHAPTER_NOT_FOUND("404", "章节不存在"),
    COURSE_PPT_NOT_FOUND("404", "章节课件不存在"),
    KNOWLEDGE_POINT_NOT_FOUND("404", "知识点不存在"),
    PRACTICE_NOT_FOUND("404", "练习不存在"),
    SUBMISSION_NOT_FOUND("404", "提交记录不存在"),
    PRACTICE_CLOSED("409", "练习已截止"),
    ALREADY_SUBMITTED("409", "已提交该练习，请勿重复提交"),
    PRACTICE_NOT_GRADABLE("409", "练习题目数据已变更，暂时无法评分，请联系教师"),
    INVALID_CREDENTIALS("401", "账号或密码错误"),
    UNAUTHORIZED("401", "登录已失效，请重新登录"),
    FORBIDDEN("403", "没有访问权限"),
    CSRF_INVALID("403", "请求校验失败，请重新获取CSRF令牌"),
    OLD_PASSWORD_INVALID("400", "原密码错误"),
    SERVICE_UNAVAILABLE("503", "认证服务暂时不可用，请稍后重试"),
    INTERNAL_ERROR("500", "服务暂时不可用");

    private final String code;
    private final String message;

    ErrorCode(String code, String message) {
        this.code = code;
        this.message = message;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
