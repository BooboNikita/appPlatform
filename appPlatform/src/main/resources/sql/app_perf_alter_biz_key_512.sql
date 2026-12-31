-- WebView biz_key 改为仅去除 token / mToken、保留其余 query，扩宽长度上限至 512
-- 非破坏性变更（扩宽列宽），可随时重复执行
ALTER TABLE `app_perf_page_load`
    MODIFY COLUMN `biz_key` VARCHAR(512) NULL COMMENT '子Tab/栏目编码或WebView去除token/mToken后的URL';
