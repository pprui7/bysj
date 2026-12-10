package org.bupt.common.exception;

public class BusinessException extends RuntimeException {
    private final ErrorCode code;

    public BusinessException(ErrorCode code) {
        this(code, code.getMessage());
    }

    /** Message must be a safe business description, never a database exception message. */
    public BusinessException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
