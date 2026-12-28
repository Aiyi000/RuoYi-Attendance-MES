package org.dromara.mes.service;

/** MES 业务异常（code 语义同 HTTP：400 校验、403 越权、404 不存在、409 状态冲突）。 */
public class MesException extends RuntimeException {
    private final int code;
    public MesException(int code, String message) { super(message); this.code = code; }
    public MesException(String message) { this(400, message); }
    public int getCode() { return code; }
}
