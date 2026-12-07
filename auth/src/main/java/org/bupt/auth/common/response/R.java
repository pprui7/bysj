package org.bupt.auth.common.response;

import org.bupt.auth.common.exception.ErrorCode;

public record R<T>(String code, String message, T data) {
    public static <T> R<T> ok() {
        return R.ok(null);
    }

    public static <T> R<T> ok(T data) {
        return new R<>("200", "操作成功", data);
    }

    public static R<Void> fail(ErrorCode errorCode) {
        return R.fail(errorCode.getCode(), errorCode.getMessage());
    }

    public static R<Void> fail(String code, String message) {
        return new R<>(code, message, null);
    }
}
