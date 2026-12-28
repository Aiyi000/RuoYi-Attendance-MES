package org.dromara.mes.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * MES 定时任务：回写队列每分钟扫描；主数据/订单每 10 分钟同步（mock/http 均走 U8Client）。
 * 同步失败只记日志不抛，避免调度线程死亡；真实联调时按工厂节奏调整 cron。
 */
@Component
public class MesJobs {

    private static final Logger log = LoggerFactory.getLogger(MesJobs.class);
    private final MesService service;

    public MesJobs(MesService service) {
        this.service = service;
    }

    @Scheduled(cron = "0 * * * * *")
    public void processWritebackQueue() {
        try {
            int done = service.processQueue();
            if (done > 0) log.info("MES 回写队列处理完成 {} 条", done);
        } catch (Exception e) {
            log.warn("MES 回写队列处理失败", e);
        }
    }

    @Scheduled(cron = "0 */10 * * * *")
    public void syncFromU8() {
        try {
            service.syncMasterData();
            service.syncPurchaseOrders();
            service.syncProductionOrders();
        } catch (Exception e) {
            log.warn("MES U8 同步失败（mock/http 模式检查接口配置）", e);
        }
    }
}
