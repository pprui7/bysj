package org.bupt.auth.common.exception;

public class BusinessException extends RuntimeException {
    private final ErrorCode code;

    public BusinessException(ErrorCode code) {
        super(code.getMessage());
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
