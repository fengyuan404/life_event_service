package com.lifeevent.service.config;

import com.lifeevent.service.dto.ApiResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> business(BusinessException ex) {
        return ApiResponse.fail(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> validation(Exception ex) {
        return ApiResponse.fail(400, "请求参数不完整或格式不正确");
    }

    /**
     * 请求体无法解析（日期格式非法、JSON 结构错误、类型不匹配）。
     * 必须归入 400：属于调用方数据问题，不是系统故障。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> unreadableBody(HttpMessageNotReadableException ex) {
        return ApiResponse.fail(400, "请求参数不完整或格式不正确");
    }

    /**
     * 路由不存在。必须返回 404，不能落到兜底分支变成 500。
     */
    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiResponse<Void> notFound(Exception ex) {
        return ApiResponse.fail(404, "请求的接口不存在");
    }

    /**
     * 路由存在但不支持该 HTTP 方法（例如对 /api/families/{id} 发 GET）。必须返回 405。
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    public ApiResponse<Void> methodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return ApiResponse.fail(405, "该接口不支持此请求方法");
    }

    /**
     * 数据库约束冲突（唯一键、枚举取值、数值越界、外键）。
     * 这些都是业务数据不合法，必须返回 400 并给出可读原因，不能暴露成 500「系统处理失败」。
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> dataIntegrity(DataIntegrityViolationException ex) {
        return ApiResponse.fail(400, friendlyMessage(ex));
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> unknown(Exception ex) {
        // 500 不把内部信息返回给前端，但必须留在日志里，否则线上故障无从定位
        log.error("未预期的服务端异常", ex);
        return ApiResponse.fail(500, "系统处理失败，请检查数据库连接或请求数据");
    }

    private String friendlyMessage(Throwable ex) {
        String text = rootMessage(ex);
        if (text.contains("invoice_no")) {
            return "票据编号已存在";
        }
        if (text.contains("uk_rent_active_grave")) {
            return "该墓穴已有生效租赁，不能重复办理";
        }
        if (text.contains("deceased_id")) {
            return "该逝者已有租赁记录，不能重复办理";
        }
        if (text.contains("id_card")) {
            return "证件号码已存在";
        }
        if (text.contains("grave_code")) {
            return "墓穴编码已存在";
        }
        if (text.contains("area_code")) {
            return "墓区编码已存在";
        }
        if (text.contains("username")) {
            return "登录账号已存在";
        }
        if (text.toLowerCase().contains("out of range")) {
            return "数值超出允许范围";
        }
        if (text.toLowerCase().contains("data truncated") || text.toLowerCase().contains("incorrect")) {
            return "字段取值不在允许范围内";
        }
        return "数据不合法或违反唯一约束";
    }

    private String rootMessage(Throwable ex) {
        StringBuilder text = new StringBuilder();
        Throwable current = ex;
        while (current != null) {
            if (current.getMessage() != null) {
                text.append(current.getMessage()).append(' ');
            }
            current = current.getCause();
        }
        return text.toString();
    }
}
