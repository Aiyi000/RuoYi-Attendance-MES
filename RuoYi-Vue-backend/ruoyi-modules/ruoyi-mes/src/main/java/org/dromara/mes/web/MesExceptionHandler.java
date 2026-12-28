package org.dromara.mes.web;

import jakarta.servlet.http.HttpServletRequest;
import org.dromara.common.core.domain.R;
import org.dromara.mes.service.MesException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** MES 业务异常处理：400 校验 / 401 未登录 / 403 越权 / 404 不存在，包装为若依 R。 */
@RestControllerAdvice(basePackages = "org.dromara.mes")
public class MesExceptionHandler {

    @ExceptionHandler(MesException.class)
    public R<Void> handle(MesException e, HttpServletRequest request) {
        return R.fail(e.getCode(), e.getMessage());
    }
}
