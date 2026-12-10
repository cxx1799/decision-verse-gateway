package com.fugetech.decisionverse.exception;

import cn.hutool.core.util.URLUtil;
import cn.hutool.extra.servlet.ServletUtil;
import com.fugetech.decisionverse.util.JsonResult;
import com.fugetech.decisionverse.util.ResponseEnum;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.ConversionNotSupportedException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;

import javax.servlet.http.HttpServletRequest;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public JsonResult<?> handleBizException(HttpServletRequest request, BizException ex) {
        requestInfo(request);
        log.warn("[业务异常] {}", ex.getMessage());
        return JsonResult.error(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public JsonResult<?> handleIllegalArgument(HttpServletRequest request, IllegalArgumentException ex) {
        requestInfo(request);
        log.warn("[参数异常] {}", ex.getMessage());
        return JsonResult.error(ex.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public JsonResult<?> handleValidation(HttpServletRequest request, Exception ex) {
        requestInfo(request);
        BindingResult bindingResult;
        if (ex instanceof MethodArgumentNotValidException) {
            bindingResult = ((MethodArgumentNotValidException) ex).getBindingResult();
        } else {
            bindingResult = ((BindException) ex).getBindingResult();
        }
        log.warn("[校验异常] {}", ex.getMessage());
        return wrapperBindingResult(bindingResult);
    }

    @ExceptionHandler({
            NoHandlerFoundException.class,
            HttpRequestMethodNotSupportedException.class,
            HttpMediaTypeNotSupportedException.class,
            MissingPathVariableException.class,
            MissingServletRequestParameterException.class,
            TypeMismatchException.class,
            HttpMessageNotReadableException.class,
            HttpMessageNotWritableException.class,
            HttpMediaTypeNotAcceptableException.class,
            ServletRequestBindingException.class,
            ConversionNotSupportedException.class,
            MissingServletRequestPartException.class,
            AsyncRequestTimeoutException.class
    })
    public JsonResult<?> handleServletException(HttpServletRequest request, Exception ex) {
        requestInfo(request);
        log.warn("[请求异常] {}", ex.getMessage());
        return JsonResult.error(ResponseEnum.BAD_REQUEST.getCode(), ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public JsonResult<?> handleException(HttpServletRequest request, Exception ex) {
        requestInfo(request);
        log.error("[全局异常] {}", ex.getMessage(), ex);
        return JsonResult.error(ResponseEnum.SERVER_ERROR.getCode(), "系统异常");
    }

    private JsonResult<?> wrapperBindingResult(BindingResult bindingResult) {
        StringBuilder msg = new StringBuilder();
        for (ObjectError error : bindingResult.getAllErrors()) {
            if (msg.length() > 0) {
                msg.append(", ");
            }
            msg.append(error.getDefaultMessage() == null ? "参数校验失败" : error.getDefaultMessage());
        }
        return JsonResult.error(ResponseEnum.BAD_REQUEST.getCode(), msg.toString());
    }

    private void requestInfo(HttpServletRequest request) {
        if (request == null) {
            return;
        }
        log.info("[ip]={}, [path]={}, [method]={}",
                ServletUtil.getClientIP(request),
                URLUtil.getPath(request.getRequestURI()),
                request.getMethod());
    }
}
