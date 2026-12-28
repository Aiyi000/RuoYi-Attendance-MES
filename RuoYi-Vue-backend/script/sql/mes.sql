-- ----------------------------
-- RuoYi-Vue-Plus MES模块初始化脚本 mes.sql（MySQL 8）
-- ----------------------------
-- 导入顺序：ry_vue.sql -> ry_workflow.sql -> attendance.sql -> mes.sql
-- 可重复导入：建表 CREATE TABLE IF NOT EXISTS，种子 INSERT IGNORE + 固定 ID。
-- U8适配层默认 mock 模拟模式，本脚本种子为演示主数据/工艺路线/接口配置，不连接真实账套。
-- ----------------------------

-- ----------------------------
-- 一、MES业务表（22 张）
-- ----------------------------

CREATE TABLE IF NOT EXISTS mes_delivery (
    id          BIGINT       NOT NULL PRIMARY KEY,
    delivery_no        VARCHAR(64)    DEFAULT NULL COMMENT '送货单号 SH',
    vendor_code        VARCHAR(64)    DEFAULT NULL COMMENT '供应商编码',
    vendor_name        VARCHAR(255)   DEFAULT NULL COMMENT '供应商名称快照',
    status             VARCHAR(32)    DEFAULT NULL COMMENT 'DRAFT/IN_TRANSIT/PART_RECEIVED/RECEIVED/INBOUNDED/REJECTED',
    plan_date          DATE           DEFAULT NULL COMMENT '计划到货日期',
    qr_token           VARCHAR(255)   DEFAULT NULL COMMENT '二维码校验串',
    printed_at         DATETIME       DEFAULT NULL COMMENT '首次打印时间',
    remark             VARCHAR(2000)  DEFAULT NULL COMMENT '备注',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_delivery_1 (delivery_no),
    KEY idx_delivery_2 (vendor_code, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '送货单';

CREATE TABLE IF NOT EXISTS mes_delivery_item (
    id          BIGINT       NOT NULL PRIMARY KEY,
    delivery_id        BIGINT         DEFAULT NULL COMMENT '送货单 id',
    order_item_id      BIGINT         DEFAULT NULL COMMENT '采购订单行 id',
    u8_order_no        VARCHAR(64)    DEFAULT NULL COMMENT '来源 U8 订单号',
    inv_code           VARCHAR(64)    DEFAULT NULL COMMENT '存货编码',
    inv_name           VARCHAR(255)   DEFAULT NULL COMMENT '存货名称快照',
    spec               VARCHAR(255)   DEFAULT NULL COMMENT '规格快照',
    unit               VARCHAR(255)   DEFAULT NULL COMMENT '单位',
    delivery_qty       DECIMAL(18,4)  DEFAULT NULL COMMENT '送货数量',
    received_qty       DECIMAL(18,4)  DEFAULT NULL COMMENT '累计实收',
    qualified_qty      DECIMAL(18,4)  DEFAULT NULL COMMENT '累计合格',
    unqualified_qty    DECIMAL(18,4)  DEFAULT NULL COMMENT '累计不合格',
    inbound_qty        DECIMAL(18,4)  DEFAULT NULL COMMENT '累计入库',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_delivery_item_1 (delivery_id),
    KEY idx_delivery_item_2 (order_item_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '送货单行';

CREATE TABLE IF NOT EXISTS mes_inbound_record (
    id          BIGINT       NOT NULL PRIMARY KEY,
    biz_type           VARCHAR(32)    DEFAULT NULL COMMENT 'PURCHASE 采购入库 / PRODUCT 产成品入库',
    biz_id             BIGINT         DEFAULT NULL COMMENT '业务 id（收货行/工单）',
    biz_no             VARCHAR(64)    DEFAULT NULL COMMENT '业务单号快照',
    inv_code           VARCHAR(64)    DEFAULT NULL COMMENT '存货编码',
    qty                DECIMAL(18,4)  DEFAULT NULL COMMENT '入库数量',
    wh_code            VARCHAR(64)    DEFAULT NULL COMMENT '仓库编码',
    status             VARCHAR(32)    DEFAULT NULL COMMENT 'PENDING/DONE/FAILED',
    u8_voucher_no      VARCHAR(64)    DEFAULT NULL COMMENT 'U8 入库单号（回填）',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_inbound_record_1 (biz_type, biz_id),
    KEY idx_inbound_record_2 (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '入库记录（分批）';

CREATE TABLE IF NOT EXISTS mes_material (
    id          BIGINT       NOT NULL PRIMARY KEY,
    inv_code           VARCHAR(64)    DEFAULT NULL COMMENT '存货编码（U8）',
    name               VARCHAR(255)   DEFAULT NULL COMMENT '存货名称',
    spec               VARCHAR(255)   DEFAULT NULL COMMENT '规格型号',
    unit               VARCHAR(255)   DEFAULT NULL COMMENT '主计量单位',
    enabled            TINYINT        DEFAULT NULL COMMENT '是否启用',
    u8_synced_at       DATETIME       DEFAULT NULL COMMENT '最近同步时间',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_material_1 (inv_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '存货档案（U8 同步）';

CREATE TABLE IF NOT EXISTS mes_process_route (
    id          BIGINT       NOT NULL PRIMARY KEY,
    inv_code           VARCHAR(64)    DEFAULT NULL COMMENT '产品存货编码',
    inv_name           VARCHAR(255)   DEFAULT NULL COMMENT '产品名称快照',
    name               VARCHAR(255)   DEFAULT NULL COMMENT '路线名称',
    version_no         VARCHAR(64)    DEFAULT NULL COMMENT '版本号',
    enabled            TINYINT        DEFAULT NULL COMMENT '是否启用',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_process_route_1 (inv_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '产品工艺路线';

CREATE TABLE IF NOT EXISTS mes_process_route_step (
    id          BIGINT       NOT NULL PRIMARY KEY,
    route_id           BIGINT         DEFAULT NULL COMMENT '路线 id',
    seq                INT            DEFAULT NULL COMMENT '工序顺序',
    process_name       VARCHAR(255)   DEFAULT NULL COMMENT '工序名称',
    need_inspection    TINYINT        DEFAULT NULL COMMENT '是否质检点',
    allow_parallel     TINYINT        DEFAULT NULL COMMENT '是否允许与前序并行报工',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_process_route_step_1 (route_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '工艺路线工序';

CREATE TABLE IF NOT EXISTS mes_purchase_order (
    id          BIGINT       NOT NULL PRIMARY KEY,
    u8_order_no        VARCHAR(64)    DEFAULT NULL COMMENT 'U8 订单号',
    order_type         VARCHAR(32)    DEFAULT NULL COMMENT 'PURCHASE 采购 / OUTSOURCE 委外',
    vendor_code        VARCHAR(64)    DEFAULT NULL COMMENT '供应商编码',
    vendor_name        VARCHAR(255)   DEFAULT NULL COMMENT '供应商名称快照',
    order_date         DATE           DEFAULT NULL COMMENT '订单日期',
    status             VARCHAR(32)    DEFAULT NULL COMMENT 'SYNCED/CLOSED',
    accept_status      VARCHAR(32)    DEFAULT NULL COMMENT 'PENDING/ACCEPTED/REJECTED 接单状态',
    remark             VARCHAR(2000)  DEFAULT NULL COMMENT '备注',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_purchase_order_1 (u8_order_no),
    KEY idx_purchase_order_2 (vendor_code, accept_status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '采购/委外订单（U8 同步）';

CREATE TABLE IF NOT EXISTS mes_purchase_order_item (
    id          BIGINT       NOT NULL PRIMARY KEY,
    order_id           BIGINT         DEFAULT NULL COMMENT '订单 id',
    line_no            VARCHAR(64)    DEFAULT NULL COMMENT '行号',
    inv_code           VARCHAR(64)    DEFAULT NULL COMMENT '存货编码',
    inv_name           VARCHAR(255)   DEFAULT NULL COMMENT '存货名称快照',
    spec               VARCHAR(255)   DEFAULT NULL COMMENT '规格快照',
    unit               VARCHAR(255)   DEFAULT NULL COMMENT '单位',
    qty                DECIMAL(18,4)  DEFAULT NULL COMMENT '订单数量',
    delivered_qty      DECIMAL(18,4)  DEFAULT NULL COMMENT '累计送货',
    received_qty       DECIMAL(18,4)  DEFAULT NULL COMMENT '累计实收',
    inbound_qty        DECIMAL(18,4)  DEFAULT NULL COMMENT '累计入库',
    plan_date          DATE           DEFAULT NULL COMMENT '计划到货日期',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_purchase_order_item_1 (order_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '采购订单行';

CREATE TABLE IF NOT EXISTS mes_quality_inspection (
    id          BIGINT       NOT NULL PRIMARY KEY,
    biz_type           VARCHAR(32)    DEFAULT NULL COMMENT 'INCOMING 来料 / PROCESS 过程',
    biz_id             BIGINT         DEFAULT NULL COMMENT '业务 id（收货单/工单工序）',
    biz_no             VARCHAR(64)    DEFAULT NULL COMMENT '业务单号快照',
    inv_code           VARCHAR(64)    DEFAULT NULL COMMENT '存货编码',
    qualified_qty      DECIMAL(18,4)  DEFAULT NULL COMMENT '合格数量',
    unqualified_qty    DECIMAL(18,4)  DEFAULT NULL COMMENT '不合格数量',
    result             VARCHAR(32)    DEFAULT NULL COMMENT 'PASS/FAIL/PARTIAL',
    inspector_name     VARCHAR(255)   DEFAULT NULL COMMENT '检验人',
    inspected_at       DATETIME       DEFAULT NULL COMMENT '检验时间',
    photo_urls         VARCHAR(2000)  DEFAULT NULL COMMENT '现场照片 URL（逗号分隔）',
    remark             VARCHAR(2000)  DEFAULT NULL COMMENT '备注',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_quality_inspection_1 (biz_type, biz_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '质检记录（来料/过程）';

CREATE TABLE IF NOT EXISTS mes_receipt (
    id          BIGINT       NOT NULL PRIMARY KEY,
    receipt_no         VARCHAR(64)    DEFAULT NULL COMMENT '收货单号',
    delivery_id        BIGINT         DEFAULT NULL COMMENT '送货单 id',
    delivery_no        VARCHAR(64)    DEFAULT NULL COMMENT '送货单号快照',
    vendor_code        VARCHAR(64)    DEFAULT NULL COMMENT '供应商编码',
    status             VARCHAR(32)    DEFAULT NULL COMMENT 'RECEIVED/INSPECTED/INBOUNDED',
    received_at        DATETIME       DEFAULT NULL COMMENT '收货时间',
    operator_name      VARCHAR(255)   DEFAULT NULL COMMENT '收货人',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_receipt_1 (delivery_id),
    KEY idx_receipt_2 (vendor_code, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '收货单（扫码收货批次）';

CREATE TABLE IF NOT EXISTS mes_receipt_item (
    id          BIGINT       NOT NULL PRIMARY KEY,
    receipt_id         BIGINT         DEFAULT NULL COMMENT '收货单 id',
    delivery_item_id   BIGINT         DEFAULT NULL COMMENT '送货单行 id',
    inv_code           VARCHAR(64)    DEFAULT NULL COMMENT '存货编码',
    received_qty       DECIMAL(18,4)  DEFAULT NULL COMMENT '实收数量',
    qualified_qty      DECIMAL(18,4)  DEFAULT NULL COMMENT '合格数量（质检后）',
    unqualified_qty    DECIMAL(18,4)  DEFAULT NULL COMMENT '不合格数量（质检后）',
    inbound_qty        DECIMAL(18,4)  DEFAULT NULL COMMENT '已入库数量',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_receipt_item_1 (receipt_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '收货行';

CREATE TABLE IF NOT EXISTS mes_stock_snapshot (
    id          BIGINT       NOT NULL PRIMARY KEY,
    inv_code           VARCHAR(64)    DEFAULT NULL COMMENT '存货编码',
    wh_code            VARCHAR(64)    DEFAULT NULL COMMENT '仓库编码',
    qty                DECIMAL(18,4)  DEFAULT NULL COMMENT '现存量',
    snapshot_at        DATETIME       DEFAULT NULL COMMENT '快照时间',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_stock_snapshot_1 (inv_code, wh_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '现存量快照（U8 同步）';

CREATE TABLE IF NOT EXISTS mes_supplier (
    id          BIGINT       NOT NULL PRIMARY KEY,
    vendor_code        VARCHAR(64)    DEFAULT NULL COMMENT '供应商编码（U8）',
    name               VARCHAR(255)   DEFAULT NULL COMMENT '供应商名称',
    contact            VARCHAR(255)   DEFAULT NULL COMMENT '联系人',
    phone              VARCHAR(255)   DEFAULT NULL COMMENT '联系电话',
    enabled            TINYINT        DEFAULT NULL COMMENT '是否启用',
    u8_synced_at       DATETIME       DEFAULT NULL COMMENT '最近同步时间',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_supplier_1 (vendor_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '供应商主数据（U8 同步）';

CREATE TABLE IF NOT EXISTS mes_supplier_user (
    id          BIGINT       NOT NULL PRIMARY KEY,
    user_id            BIGINT         DEFAULT NULL COMMENT '系统账号 sys_user.user_id',
    vendor_code        VARCHAR(64)    DEFAULT NULL COMMENT '绑定供应商编码',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_supplier_user_1 (user_id),
    KEY idx_supplier_user_2 (vendor_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '供应商账号绑定（隔离依据）';

CREATE TABLE IF NOT EXISTS mes_trace (
    id          BIGINT       NOT NULL PRIMARY KEY,
    biz_type           VARCHAR(32)    DEFAULT NULL COMMENT 'DELIVERY/RECEIPT/WORK_ORDER/WRITEBACK',
    biz_id             BIGINT         DEFAULT NULL COMMENT '业务 id',
    biz_no             VARCHAR(64)    DEFAULT NULL COMMENT '业务单号',
    action             VARCHAR(32)    DEFAULT NULL COMMENT '动作',
    detail             VARCHAR(2000)  DEFAULT NULL COMMENT '明细',
    operator_name      VARCHAR(255)   DEFAULT NULL COMMENT '操作人',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_trace_1 (biz_type, biz_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '业务操作追溯';

CREATE TABLE IF NOT EXISTS mes_u8_call_log (
    id          BIGINT       NOT NULL PRIMARY KEY,
    interface_code     VARCHAR(64)    DEFAULT NULL COMMENT '接口编码',
    direction          VARCHAR(32)    DEFAULT NULL COMMENT 'READ/WRITE',
    request_summary    VARCHAR(2000)  DEFAULT NULL COMMENT '请求摘要',
    response_summary   VARCHAR(2000)  DEFAULT NULL COMMENT '响应摘要',
    success            TINYINT        DEFAULT NULL COMMENT '是否成功',
    cost_ms            BIGINT         DEFAULT NULL COMMENT '耗时毫秒',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_u8_call_log_1 (interface_code, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'U8 调用日志';

CREATE TABLE IF NOT EXISTS mes_u8_interface_config (
    id          BIGINT       NOT NULL PRIMARY KEY,
    interface_code     VARCHAR(64)    DEFAULT NULL COMMENT '接口编码',
    interface_name     VARCHAR(255)   DEFAULT NULL COMMENT '接口名称',
    category           VARCHAR(32)    DEFAULT NULL COMMENT 'SOURCE/MASTER/WRITEBACK',
    method             VARCHAR(32)    DEFAULT NULL COMMENT 'HTTP 方法',
    path               VARCHAR(255)   DEFAULT NULL COMMENT '接口路径',
    account_set        VARCHAR(255)   DEFAULT NULL COMMENT '账套',
    u8_account         VARCHAR(255)   DEFAULT NULL COMMENT 'U8 操作员账号',
    enabled            TINYINT        DEFAULT NULL COMMENT '是否启用',
    last_test_at       DATETIME       DEFAULT NULL COMMENT '最近测试时间',
    last_test_result   VARCHAR(255)   DEFAULT NULL COMMENT '最近测试结果',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_u8_interface_config_1 (interface_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'U8 接口配置';

CREATE TABLE IF NOT EXISTS mes_warehouse (
    id          BIGINT       NOT NULL PRIMARY KEY,
    wh_code            VARCHAR(64)    DEFAULT NULL COMMENT '仓库编码（U8）',
    name               VARCHAR(255)   DEFAULT NULL COMMENT '仓库名称',
    enabled            TINYINT        DEFAULT NULL COMMENT '是否启用',
    u8_synced_at       DATETIME       DEFAULT NULL COMMENT '最近同步时间',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_warehouse_1 (wh_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '仓库（U8 同步）';

CREATE TABLE IF NOT EXISTS mes_work_order (
    id          BIGINT       NOT NULL PRIMARY KEY,
    work_order_no      VARCHAR(64)    DEFAULT NULL COMMENT '工单号 WO',
    u8_order_no        VARCHAR(64)    DEFAULT NULL COMMENT '来源 U8 生产订单号',
    inv_code           VARCHAR(64)    DEFAULT NULL COMMENT '产品存货编码',
    inv_name           VARCHAR(255)   DEFAULT NULL COMMENT '产品名称快照',
    spec               VARCHAR(255)   DEFAULT NULL COMMENT '规格快照',
    unit               VARCHAR(255)   DEFAULT NULL COMMENT '单位',
    plan_qty           DECIMAL(18,4)  DEFAULT NULL COMMENT '计划数量',
    qualified_qty      DECIMAL(18,4)  DEFAULT NULL COMMENT '合格累计（末序）',
    unqualified_qty    DECIMAL(18,4)  DEFAULT NULL COMMENT '不合格累计',
    inbound_qty        DECIMAL(18,4)  DEFAULT NULL COMMENT '已入库累计',
    wh_code            VARCHAR(64)    DEFAULT NULL COMMENT '入库仓库编码',
    status             VARCHAR(32)    DEFAULT NULL COMMENT 'PENDING/RUNNING/DONE/ABNORMAL',
    urgent             TINYINT        DEFAULT NULL COMMENT '是否加急',
    current_process    VARCHAR(255)   DEFAULT NULL COMMENT '当前工序',
    plan_start_date    DATE           DEFAULT NULL COMMENT '计划开工',
    plan_finish_date   DATE           DEFAULT NULL COMMENT '计划完工',
    remark             VARCHAR(2000)  DEFAULT NULL COMMENT '备注',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_work_order_1 (work_order_no),
    KEY idx_work_order_2 (u8_order_no),
    KEY idx_work_order_3 (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '生产工单';

CREATE TABLE IF NOT EXISTS mes_work_order_process (
    id          BIGINT       NOT NULL PRIMARY KEY,
    work_order_id      BIGINT         DEFAULT NULL COMMENT '工单 id',
    seq                INT            DEFAULT NULL COMMENT '工序顺序',
    process_name       VARCHAR(255)   DEFAULT NULL COMMENT '工序名称',
    need_inspection    TINYINT        DEFAULT NULL COMMENT '是否质检点',
    allow_parallel     TINYINT        DEFAULT NULL COMMENT '是否允许并行',
    input_qty          DECIMAL(18,4)  DEFAULT NULL COMMENT '投入数量',
    qualified_qty      DECIMAL(18,4)  DEFAULT NULL COMMENT '合格累计',
    unqualified_qty    DECIMAL(18,4)  DEFAULT NULL COMMENT '不合格累计',
    status             VARCHAR(32)    DEFAULT NULL COMMENT 'NOT_STARTED/RUNNING/DONE',
    started_at         DATETIME       DEFAULT NULL COMMENT '开始时间',
    finished_at        DATETIME       DEFAULT NULL COMMENT '完成时间',
    last_operator      VARCHAR(255)   DEFAULT NULL COMMENT '最近操作人',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_work_order_process_1 (work_order_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '工单工序任务';

CREATE TABLE IF NOT EXISTS mes_work_report (
    id          BIGINT       NOT NULL PRIMARY KEY,
    work_order_id      BIGINT         DEFAULT NULL COMMENT '工单 id',
    process_id         BIGINT         DEFAULT NULL COMMENT '工序任务 id',
    process_name       VARCHAR(255)   DEFAULT NULL COMMENT '工序名称快照',
    qualified_qty      DECIMAL(18,4)  DEFAULT NULL COMMENT '本次合格',
    unqualified_qty    DECIMAL(18,4)  DEFAULT NULL COMMENT '本次不合格',
    reporter_name      VARCHAR(255)   DEFAULT NULL COMMENT '报工人',
    reported_at        DATETIME       DEFAULT NULL COMMENT '报工时间',
    remark             VARCHAR(2000)  DEFAULT NULL COMMENT '备注',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_work_report_1 (work_order_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '工序报工记录';

CREATE TABLE IF NOT EXISTS mes_writeback_queue (
    id          BIGINT       NOT NULL PRIMARY KEY,
    biz_type           VARCHAR(32)    DEFAULT NULL COMMENT 'ARRIVAL/REJECT/PURCHASE_IN/PRODUCT_IN',
    biz_id             BIGINT         DEFAULT NULL COMMENT '业务 id',
    biz_no             VARCHAR(64)    DEFAULT NULL COMMENT '业务单号',
    idempotent_key     VARCHAR(255)   DEFAULT NULL COMMENT '幂等键 bizType:bizId',
    payload            VARCHAR(2000)  DEFAULT NULL COMMENT '回写请求 JSON',
    status             VARCHAR(32)    DEFAULT NULL COMMENT 'PENDING/PROCESSING/DONE/FAILED',
    retry_count        INT            DEFAULT NULL COMMENT '重试次数',
    next_retry_at      DATETIME       DEFAULT NULL COMMENT '下次重试时间',
    u8_voucher_no      VARCHAR(64)    DEFAULT NULL COMMENT 'U8 单号（回填）',
    error_msg          VARCHAR(2000)  DEFAULT NULL COMMENT '失败原因',
    create_dept BIGINT       DEFAULT NULL COMMENT '创建部门',
    create_by   BIGINT       DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by   BIGINT       DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    del_flag    CHAR(1)      NOT NULL DEFAULT '0' COMMENT '删除标志',
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    KEY idx_writeback_queue_1 (idempotent_key),
    KEY idx_writeback_queue_2 (status, next_retry_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'U8 回写队列';

-- ----------------------------
-- 二、MES角色（采购/仓库/质检/车间/供应商）
-- ----------------------------
INSERT IGNORE INTO sys_role VALUES
 (1761300000000000020, 'MES采购', 'mes_purchase', 20, '1', 1, 1, '0', '0', 1761000000000000103, 1761100000000000001, sysdate(), null, null, '采购订单同步/供应商管理/对账'),
 (1761300000000000021, 'MES仓库', 'mes_warehouse', 21, '1', 1, 1, '0', '0', 1761000000000000103, 1761100000000000001, sysdate(), null, null, '扫码收货/入库/在途/台账'),
 (1761300000000000022, 'MES质检', 'mes_quality', 22, '1', 1, 1, '0', '0', 1761000000000000103, 1761100000000000001, sysdate(), null, null, '来料质检/过程质检'),
 (1761300000000000023, 'MES车间', 'mes_workshop', 23, '1', 1, 1, '0', '0', 1761000000000000103, 1761100000000000001, sysdate(), null, null, '工单报工/产成品入库'),
 (1761300000000000024, 'MES供应商', 'mes_supplier', 24, '5', 1, 1, '0', '0', 1761000000000000103, 1761100000000000001, sysdate(), null, null, '供应商协同：仅本人订单/送货单（服务层隔离）');

-- ----------------------------
-- 三、MES菜单（1 目录 + 13 菜单 + 按钮，ID 1761700000000000001 起）
-- component 口径 mes/<page>/index，阶段2前端按此建页
-- ----------------------------
INSERT IGNORE INTO sys_menu VALUES
    (1761700000000000001, 'MES生产协同', 0, 11, 'mes', '', '', 'N', 'Y', 'M', '0', '0', '', 'factory', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, 'MES生产协同目录'),
    (1761700000000000002, '生产看板', 1761700000000000001, 1, 'dashboard', 'mes/dashboard/index', '', 'N', 'Y', 'C', '0', '0', 'mes:dashboard:read', 'dashboard', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000003, '工单中心', 1761700000000000001, 2, 'work-orders', 'mes/workOrder/index', '', 'N', 'Y', 'C', '0', '0', 'mes:work-order:read', 'form', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000004, 'U8下发工单', 1761700000000000003, 1, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:work-order:sync', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000005, '工单标记', 1761700000000000003, 2, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:work-order:write', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000006, '工单标签打印', 1761700000000000003, 3, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:work-order:print', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000007, '工序报工', 1761700000000000003, 4, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:report:write', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000008, '产品工艺路线', 1761700000000000001, 3, 'process-routes', 'mes/processRoute/index', '', 'N', 'Y', 'C', '0', '0', 'mes:route:read', 'tree', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000009, '工艺路线维护', 1761700000000000008, 1, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:route:write', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000010, '物料查询', 1761700000000000001, 4, 'materials', 'mes/material/index', '', 'N', 'Y', 'C', '0', '0', 'mes:material:read', 'list', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000011, '主数据同步', 1761700000000000010, 1, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:master:sync', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000012, 'U8现存量查询', 1761700000000000001, 5, 'stock', 'mes/stock/index', '', 'N', 'Y', 'C', '0', '0', 'mes:stock:read', 'database', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000013, '供应商管理', 1761700000000000001, 6, 'suppliers', 'mes/supplier/index', '', 'N', 'Y', 'C', '0', '0', 'mes:supplier:read', 'peoples', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000014, '供应商账号绑定', 1761700000000000013, 1, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:supplier:write', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000015, '采购订单', 1761700000000000001, 7, 'purchase-orders', 'mes/purchaseOrder/index', '', 'N', 'Y', 'C', '0', '0', 'mes:purchase:read', 'shopping', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000016, '同步采购订单', 1761700000000000015, 1, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:purchase:sync', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000017, '供应商接单', 1761700000000000015, 2, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:purchase:accept', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000018, '送货单', 1761700000000000001, 8, 'deliveries', 'mes/delivery/index', '', 'N', 'Y', 'C', '0', '0', 'mes:delivery:read', 'documentation', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000019, '创建送货单', 1761700000000000018, 1, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:delivery:write', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000020, '送货单标签打印', 1761700000000000018, 2, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:delivery:print', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000021, '在途物料', 1761700000000000001, 9, 'in-transit', 'mes/inTransit/index', '', 'N', 'Y', 'C', '0', '0', 'mes:delivery:read', 'truck', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000022, '收货队列', 1761700000000000001, 10, 'receipts', 'mes/receipt/index', '', 'N', 'Y', 'C', '0', '0', 'mes:receipt:read', 'inbox', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000023, '扫码收货', 1761700000000000022, 1, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:receipt:write', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000024, '质量检验', 1761700000000000022, 2, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:quality:write', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000025, '入库办理', 1761700000000000022, 3, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:inbound:write', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000026, '回写队列查看', 1761700000000000022, 4, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:queue:read', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000027, '回写重试核对', 1761700000000000022, 5, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:queue:write', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000028, '到货台账', 1761700000000000001, 11, 'ledger', 'mes/ledger/index', '', 'N', 'Y', 'C', '0', '0', 'mes:ledger:read', 'table', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000029, '对账查询', 1761700000000000001, 12, 'reconciliation', 'mes/reconciliation/index', '', 'N', 'Y', 'C', '0', '0', 'mes:ledger:read', 'chart', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000030, 'U8接口配置', 1761700000000000001, 13, 'u8-interfaces', 'mes/u8Interface/index', '', 'N', 'Y', 'C', '0', '0', 'mes:u8-config:read', 'api', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000031, '接口配置维护', 1761700000000000030, 1, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:u8-config:write', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
    (1761700000000000032, '操作追溯', 1761700000000000030, 2, '', '', '', 'N', 'Y', 'F', '0', '0', 'mes:trace:read', '#', '', '', 1761000000000000103, 1761100000000000001, sysdate(), null, null, '');

-- ----------------------------
-- 四、角色菜单授权（超级管理员全权限不写行）
-- ----------------------------
INSERT IGNORE INTO sys_role_menu VALUES (1761300000000000020, 1761700000000000001), (1761300000000000020, 1761700000000000002), (1761300000000000020, 1761700000000000010), (1761300000000000020, 1761700000000000011), (1761300000000000020, 1761700000000000012), (1761300000000000020, 1761700000000000013), (1761300000000000020, 1761700000000000014), (1761300000000000020, 1761700000000000015), (1761300000000000020, 1761700000000000016), (1761300000000000020, 1761700000000000018), (1761300000000000020, 1761700000000000021), (1761300000000000020, 1761700000000000022), (1761300000000000020, 1761700000000000025), (1761300000000000020, 1761700000000000026), (1761300000000000020, 1761700000000000027), (1761300000000000020, 1761700000000000028), (1761300000000000020, 1761700000000000029), (1761300000000000020, 1761700000000000030), (1761300000000000020, 1761700000000000032);
INSERT IGNORE INTO sys_role_menu VALUES (1761300000000000021, 1761700000000000001), (1761300000000000021, 1761700000000000002), (1761300000000000021, 1761700000000000010), (1761300000000000021, 1761700000000000012), (1761300000000000021, 1761700000000000018), (1761300000000000021, 1761700000000000021), (1761300000000000021, 1761700000000000022), (1761300000000000021, 1761700000000000023), (1761300000000000021, 1761700000000000025), (1761300000000000021, 1761700000000000026), (1761300000000000021, 1761700000000000027), (1761300000000000021, 1761700000000000028), (1761300000000000021, 1761700000000000029);
INSERT IGNORE INTO sys_role_menu VALUES (1761300000000000022, 1761700000000000001), (1761300000000000022, 1761700000000000002), (1761300000000000022, 1761700000000000003), (1761300000000000022, 1761700000000000022), (1761300000000000022, 1761700000000000024), (1761300000000000022, 1761700000000000028), (1761300000000000022, 1761700000000000029);
INSERT IGNORE INTO sys_role_menu VALUES (1761300000000000023, 1761700000000000001), (1761300000000000023, 1761700000000000002), (1761300000000000023, 1761700000000000003), (1761300000000000023, 1761700000000000005), (1761300000000000023, 1761700000000000006), (1761300000000000023, 1761700000000000007), (1761300000000000023, 1761700000000000008), (1761300000000000023, 1761700000000000010), (1761300000000000023, 1761700000000000012), (1761300000000000023, 1761700000000000025);
INSERT IGNORE INTO sys_role_menu VALUES (1761300000000000024, 1761700000000000001), (1761300000000000024, 1761700000000000013), (1761300000000000024, 1761700000000000015), (1761300000000000024, 1761700000000000017), (1761300000000000024, 1761700000000000018), (1761300000000000024, 1761700000000000019), (1761300000000000024, 1761700000000000020), (1761300000000000024, 1761700000000000021), (1761300000000000024, 1761700000000000028), (1761300000000000024, 1761700000000000029);

-- ----------------------------
-- 五、MES字典
-- ----------------------------
INSERT IGNORE INTO sys_dict_type VALUES
 (1761500000000000201, 'MES送货单状态', 'mes_delivery_status', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761500000000000202, 'MES工单状态', 'mes_work_order_status', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761500000000000203, 'MES回写状态', 'mes_writeback_status', 1761000000000000103, 1761100000000000001, sysdate(), null, null, '');
INSERT IGNORE INTO sys_dict_data VALUES
 (1761600000000000201, 1, '在途', 'IN_TRANSIT', 'mes_delivery_status', '', 'primary', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000202, 2, '部分收货', 'PART_RECEIVED', 'mes_delivery_status', '', 'warning', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000203, 3, '已收货', 'RECEIVED', 'mes_delivery_status', '', 'success', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000204, 4, '已入库', 'INBOUNDED', 'mes_delivery_status', '', 'success', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000205, 5, '已拒收', 'REJECTED', 'mes_delivery_status', '', 'danger', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000211, 1, '待执行', 'PENDING', 'mes_work_order_status', '', 'info', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000212, 2, '执行中', 'RUNNING', 'mes_work_order_status', '', 'primary', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000213, 3, '已完成', 'DONE', 'mes_work_order_status', '', 'success', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000214, 4, '异常', 'ABNORMAL', 'mes_work_order_status', '', 'danger', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000221, 1, '待处理', 'PENDING', 'mes_writeback_status', '', 'info', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000222, 2, '处理中', 'PROCESSING', 'mes_writeback_status', '', 'primary', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000223, 3, '已完成', 'DONE', 'mes_writeback_status', '', 'success', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, ''),
 (1761600000000000224, 4, '失败待核对', 'FAILED', 'mes_writeback_status', '', 'danger', 'N', 1761000000000000103, 1761100000000000001, sysdate(), null, null, '');

-- ----------------------------
-- 六、U8接口配置种子（13 个，销售类二期预留默认停用）
-- ----------------------------
INSERT IGNORE INTO mes_u8_interface_config
 (id, interface_code, interface_name, category, method, path, account_set, u8_account, enabled, last_test_at, last_test_result, create_dept, create_by, create_time, update_by, update_time, del_flag, version)
VALUES
 (1761800000000000001, 'PURCHASE_ORDER_QUERY', '采购订单查询', 'SOURCE', 'POST', '/api/Sys/SqlQuery', '', '', 1, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000002, 'PRODUCTION_ORDER_QUERY', '生产订单查询及自动下发', 'SOURCE', 'POST', '/api/Sys/SqlQuery', '', '', 1, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000003, 'SALES_ORDER_QUERY', '销售订单查询', 'SOURCE', 'POST', '/api/Sys/SqlQuery', '', '', 0, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000004, 'MASTER_VENDOR', '供应商查询', 'MASTER', 'GET', '/api/Vendor/Get', '', '', 1, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000005, 'MASTER_MATERIAL', '存货档案查询', 'MASTER', 'GET', '/api/Inventory/Get', '', '', 1, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000006, 'MASTER_WAREHOUSE', '仓库查询', 'MASTER', 'GET', '/api/Warehouse/Get', '', '', 1, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000007, 'MASTER_DEPARTMENT', '部门/车间查询', 'MASTER', 'GET', '/api/Department/Get', '', '', 1, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000008, 'INVENTORY_CURRENT', '现存量查询', 'MASTER', 'GET', '/api/Inventory/GetCurrentStock', '', '', 1, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000009, 'PURCHASE_ARRIVAL_ADD', '采购到货单回写', 'WRITEBACK', 'POST', '/api/PurchaseArrivalVoucher/Add', '', '', 1, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000010, 'PURCHASE_REJECT_ADD', '采购拒收单回写', 'WRITEBACK', 'POST', '/api/PurchaseRejectVoucher/Add', '', '', 1, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000011, 'PURCHASE_IN_ADD', '采购入库单回写', 'WRITEBACK', 'POST', '/api/PurchaseInVoucher/Add', '', '', 1, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000012, 'PRODUCT_IN_ADD', '产成品入库单回写', 'WRITEBACK', 'POST', '/api/ProductInVoucher/Add', '', '', 1, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761800000000000013, 'SALE_OUT_ADD', '销售出库单回写', 'WRITEBACK', 'POST', '/api/SaleOutVoucher/Add', '', '', 0, NULL, NULL, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0);

-- ----------------------------
-- 七、演示工艺路线（mock 模式工单下发即有工序；真实产品路线在页面维护）
-- ----------------------------
INSERT IGNORE INTO mes_process_route
 (id, inv_code, inv_name, name, version_no, enabled, create_dept, create_by, create_time, update_by, update_time, del_flag, version)
VALUES
 (1761900000000000001, 'A100301010', '定子铁芯', '定子铁芯工艺路线', 1, 1, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761900000000000002, 'A100301006', '转子铁芯', '转子铁芯工艺路线', 1, 1, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0);
INSERT IGNORE INTO mes_process_route_step
 (id, route_id, seq, process_name, need_inspection, allow_parallel, create_dept, create_by, create_time, update_by, update_time, del_flag, version)
VALUES
 (1761900000000000101, 1761900000000000001, 1, '定子绕线', 0, 0, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761900000000000102, 1761900000000000001, 2, '接线', 0, 0, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761900000000000103, 1761900000000000001, 3, '定子绕组绑扎', 0, 0, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761900000000000104, 1761900000000000001, 4, '焊接', 0, 0, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761900000000000105, 1761900000000000001, 5, '定子绕组测试', 1, 0, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761900000000000106, 1761900000000000001, 6, '定子绕组浸漆', 0, 0, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761900000000000201, 1761900000000000002, 1, '转子绕线', 0, 0, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761900000000000202, 1761900000000000002, 2, '焊接', 0, 0, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761900000000000203, 1761900000000000002, 3, '动平衡', 1, 0, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0),
 (1761900000000000204, 1761900000000000002, 4, '发货', 0, 0, 1761000000000000103, 1761100000000000001, sysdate(), NULL, NULL, '0', 0);
