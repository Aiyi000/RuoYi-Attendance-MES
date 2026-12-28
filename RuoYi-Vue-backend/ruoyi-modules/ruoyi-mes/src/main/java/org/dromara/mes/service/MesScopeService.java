package org.dromara.mes.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.mes.domain.SupplierUser;
import org.dromara.mes.mapper.SupplierUserMapper;
import org.dromara.system.api.model.LoginUser;
import org.springframework.stereotype.Service;

/**
 * MES 角色与数据范围：内部角色按权限码分工；供应商角色强制绑定 vendor_code 隔离，
 * 查询自动附加供应商条件、详情与操作校验归属，不依赖前端传参过滤。
 */
@Service
public class MesScopeService {

    public static final String ROLE_PURCHASE = "mes_purchase";
    public static final String ROLE_WAREHOUSE = "mes_warehouse";
    public static final String ROLE_QUALITY = "mes_quality";
    public static final String ROLE_WORKSHOP = "mes_workshop";
    public static final String ROLE_SUPPLIER = "mes_supplier";

    private final SupplierUserMapper supplierUserMapper;

    public MesScopeService(SupplierUserMapper supplierUserMapper) {
        this.supplierUserMapper = supplierUserMapper;
    }

    public LoginUser me() {
        LoginUser user = LoginHelper.getLoginUser();
        if (user == null) {
            throw new MesException(401, "未登录或登录已过期");
        }
        return user;
    }

    public String myName() {
        LoginUser user = me();
        return user.getNickname() != null ? user.getNickname() : user.getUsername();
    }

    public boolean hasRole(String roleKey) {
        LoginUser user = LoginHelper.getLoginUser();
        if (user != null && user.getRolePermission() != null && user.getRolePermission().contains(roleKey)) {
            return true;
        }
        try {
            return StpUtil.getRoleList().contains(roleKey);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean isSuperAdmin() {
        return LoginHelper.isSuperAdmin() || hasRole("superadmin");
    }

    /** 是否供应商账号（且非超级管理员）。 */
    public boolean isSupplier() {
        return !isSuperAdmin() && hasRole(ROLE_SUPPLIER);
    }

    /**
     * 当前供应商编码：非供应商返回 null（不限制）；供应商账号未绑定直接 403（宁紧勿宽）。
     */
    public String myVendorCode() {
        if (!isSupplier()) {
            return null;
        }
        SupplierUser binding = supplierUserMapper.selectOne(new LambdaQueryWrapper<SupplierUser>()
            .eq(SupplierUser::getUserId, me().getUserId())
            .last("LIMIT 1"));
        if (binding == null) {
            throw new MesException(403, "供应商账号未绑定供应商，请联系管理员");
        }
        return binding.getVendorCode();
    }

    /** 校验业务数据归属：供应商只能操作自己的数据。 */
    public void assertVendorOwns(String vendorCode) {
        String mine = myVendorCode();
        if (mine != null && !mine.equals(vendorCode)) {
            throw new MesException(403, "无权访问其他供应商的数据");
        }
    }
}
