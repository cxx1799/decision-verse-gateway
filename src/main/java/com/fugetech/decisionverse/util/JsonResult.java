package com.fugetech.decisionverse.util;

import lombok.Data;

@Data
public class JsonResult<T> {

    private boolean success = true;
    private Integer code = ResponseEnum.SERVER_SUCCESS.getCode();
    private String msg = ResponseEnum.SERVER_SUCCESS.getMessage();
    private T data;

    public JsonResult() {
    }

    public JsonResult(boolean success, Integer code, String msg, T data) {
        this.success = success;
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    public static <T> JsonResult<T> success() {
        return new JsonResult<>();
    }

    public static <T> JsonResult<T> success(T data) {
        JsonResult<T> result = new JsonResult<>();
        result.setData(data);
        return result;
    }

    public static <T> JsonResult<T> success(String msg, T data) {
        JsonResult<T> result = success(data);
        result.setMsg(msg);
        return result;
    }

    public static <T> JsonResult<T> error(String errorMsg) {
        return error(ResponseEnum.SERVER_ERROR.getCode(), errorMsg);
    }

    public static <T> JsonResult<T> error(Integer errorCode, String errorMsg) {
        JsonResult<T> result = new JsonResult<>();
        result.setSuccess(false);
        result.setCode(errorCode);
        result.setMsg(errorMsg);
        return result;
    }

    public static <T> JsonResult<T> error(ResponseEnum responseEnum) {
        return error(responseEnum.getCode(), responseEnum.getMessage());
    }

    public boolean isFail() {
        return !this.success;
    }
}
