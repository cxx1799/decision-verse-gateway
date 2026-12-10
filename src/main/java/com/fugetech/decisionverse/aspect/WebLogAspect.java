package com.fugetech.decisionverse.aspect;

import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.servlet.ServletUtil;
import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Controller 访问日志切面：记录 URI、耗时、入参摘要。
 */
@Slf4j
@Aspect
@Order(1)
@Component
public class WebLogAspect {

    private static final int MAX_RESP_LEN = 500;

    @Pointcut("execution(public * com.fugetech.decisionverse.controller..*.*(..))"
            + " && !execution(public * com.fugetech.decisionverse.controller.ApiProxyController.*(..))")
    public void controllerPointcut() {
    }

    @Around("controllerPointcut()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        long start = System.currentTimeMillis();
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = attrs == null ? null : attrs.getRequest();

        String method = request == null ? "-" : request.getMethod();
        String uri = request == null ? "-" : request.getRequestURI();
        String ip = request == null ? "-" : ServletUtil.getClientIP(request);
        String signature = ((MethodSignature) joinPoint.getSignature()).toShortString();

        if (log.isInfoEnabled()) {
            log.info("[REQ] {} {} ip={} {} args={}", method, uri, ip, signature, safeArgs(joinPoint.getArgs()));
        }

        try {
            Object result = joinPoint.proceed();
            long cost = System.currentTimeMillis() - start;
            if (log.isInfoEnabled()) {
                log.info("[RESP] {} {} cost={}ms result={}", method, uri, cost, truncate(toJson(result)));
            }
            return result;
        } catch (Throwable ex) {
            long cost = System.currentTimeMillis() - start;
            log.warn("[RESP] {} {} cost={}ms error={}", method, uri, cost, ex.getMessage());
            throw ex;
        }
    }

    private Map<String, Object> safeArgs(Object[] args) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (args == null) {
            return map;
        }
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg == null) {
                map.put("arg" + i, null);
            } else if (arg instanceof ServletRequest
                    || arg instanceof ServletResponse
                    || arg instanceof MultipartFile) {
                map.put("arg" + i, arg.getClass().getSimpleName());
            } else {
                map.put("arg" + i, arg);
            }
        }
        return map;
    }

    private String toJson(Object obj) {
        try {
            return JSON.toJSONString(obj);
        } catch (Exception e) {
            return String.valueOf(obj);
        }
    }

    private String truncate(String text) {
        if (StrUtil.isBlank(text)) {
            return text;
        }
        return text.length() <= MAX_RESP_LEN ? text : text.substring(0, MAX_RESP_LEN) + "...";
    }
}
