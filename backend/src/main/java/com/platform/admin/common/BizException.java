package com.platform.admin.common;

import lombok.Getter;

/**
 * 业务异常：携带 HTTP 状态码，由 GlobalExceptionHandler 转成 {code,msg,data}。
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;

    public BizException(int code, String msg) {
        super(msg);
        this.code = code;
    }

    public static BizException badRequest(String msg) {
        return new BizException(400, msg);
    }

    public static BizException unauthorized(String msg) {
        return new BizException(401, msg);
    }

    public static BizException forbidden(String msg) {
        return new BizException(403, msg);
    }

    public static BizException notFound(String msg) {
        return new BizException(404, msg);
    }

    public static BizException locked(String msg) {
        return new BizException(423, msg);
    }
}
