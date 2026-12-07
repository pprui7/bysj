package org.bupt.bysj.common.response;

public record R<T>(String code, String message, T data) {
    public static <T> R<T> ok(T data) { return new R<>("SUCCESS", "操作成功", data); }
    public static R<Void> fail(String code, String message) { return new R<>(code, message, null); }
}
