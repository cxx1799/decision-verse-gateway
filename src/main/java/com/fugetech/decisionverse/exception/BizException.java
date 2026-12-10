package com.fugetech.decisionverse.exception;

import com.fugetech.decisionverse.util.ResponseEnum;
import lombok.Getter;

/**
 * 业务异常，由 GlobalExceptionHandler 统一转换为 JsonResult。
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;

    public BizException(String message) {
        this(ResponseEnum.SERVER_ERROR.getCode(), message);
    }

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BizException(ResponseEnum responseEnum) {
        this(responseEnum.getCode(), responseEnum.getMessage());
    }

    public BizException(String message, Throwable cause) {
        super(message, cause);
        this.code = ResponseEnum.SERVER_ERROR.getCode();
    }

    public BizException(int code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }
}
