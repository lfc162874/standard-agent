package com.easyai.standardagent.config;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.UUID;

/**
 * API 请求日志切面。
 * 统一记录 traceId、请求路径、参数、当前用户和耗时，便于排查问题。
 */
@Aspect
@Component
public class ApiLogAspect {

    private static final Logger log = LoggerFactory.getLogger(ApiLogAspect.class);
    private static final String TRACE_ID = "traceId";

    @Around("within(com.easyai.standardagent.controller..*)")
    public Object aroundController(ProceedingJoinPoint joinPoint) throws Throwable {
        long start = System.currentTimeMillis();
        String traceId = UUID.randomUUID().toString().replace("-", "");
        MDC.put(TRACE_ID, traceId);

        String requestPath = getRequestPath();
        String username = getCurrentUsername();
        String arguments = sanitizeArguments(Arrays.toString(joinPoint.getArgs()));

        log.info(
            "traceId={} user={} request={} method={} args={}",
            traceId,
            username,
            requestPath,
            joinPoint.getSignature().toShortString(),
            arguments
        );

        try {
            Object result = joinPoint.proceed();
            long cost = System.currentTimeMillis() - start;
            log.info(
                "traceId={} user={} request={} method={} cost={}ms",
                traceId,
                username,
                requestPath,
                joinPoint.getSignature().toShortString(),
                cost
            );
            return result;
        } finally {
            MDC.remove(TRACE_ID);
        }
    }

    private String getRequestPath() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return "N/A";
        }
        return attributes.getRequest().getMethod() + " " + attributes.getRequest().getRequestURI();
    }

    private String getCurrentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
            return "anonymous";
        }
        return authentication.getName();
    }

    /**
     * 简单脱敏请求参数中的密码字段，避免敏感信息落盘。
     */
    private String sanitizeArguments(String args) {
        return args.replaceAll("(?i)(password=)([^,}\\]]+)", "$1***");
    }
}
