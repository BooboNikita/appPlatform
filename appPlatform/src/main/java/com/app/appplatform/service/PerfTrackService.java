package com.app.appplatform.service;

import com.app.appplatform.common.PageResult;
import com.app.appplatform.dto.perf.PerfLaunchDto;
import com.app.appplatform.dto.perf.PerfPageBatchRequest;
import com.app.appplatform.dto.perf.PerfPageLoadDto;
import com.app.appplatform.dto.perf.PerfTrackConfigDto;
import com.app.appplatform.entity.PerfLaunchRecord;
import com.app.appplatform.entity.PerfPageLoadRecord;
import com.app.appplatform.mapper.primary.PerfTrackMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Slf4j
@Service
public class PerfTrackService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Za-z0-9_\\-]{1,64}$");
    private static final Set<String> LAUNCH_METRICS = Set.of("home_data_ms", "home_ready_ms", "first_frame_ms");
    private static final Set<String> PAGE_METRICS = Set.of("data_ready_ms", "first_frame_ms", "web_visible_ms", "web_load_stop_ms");
    private static final Map<String, String> DIMENSION_COLUMNS = Map.of(
            "appVer", "app_ver", "platform", "platform", "networkType", "network_type", "deviceModel", "device_model"
    );

    public static final String CONFIG_KEY_ENABLED = "page_perf_enabled";
    public static final String CONFIG_KEY_LAUNCH_ENABLED = "page_perf_launch_enabled";
    public static final String CONFIG_KEY_CODES = "page_perf_codes";
    public static final String CONFIG_KEY_SAMPLE_RATE = "page_perf_sample_rate";
    public static final String CONFIG_KEY_SLOW_MS = "page_perf_slow_ms";
    public static final String CONFIG_KEY_TIMEOUT_MS = "page_perf_timeout_ms";

    private final PerfTrackMapper mapper;
    private final ConfigService configService;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    @Value("${rabbitmq.exchange.perf:app.perf.exchange}")
    private String exchange;

    @Value("${rabbitmq.routing-key.perf-launch:app.perf.launch}")
    private String launchRoutingKey;

    @Value("${rabbitmq.routing-key.perf-page:app.perf.page.batch}")
    private String pageRoutingKey;

    private volatile long configCacheTime = 0L;
    private volatile PerfTrackConfigDto configCache;

    public PerfTrackService(PerfTrackMapper mapper, ConfigService configService,
                            RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.configService = configService;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    public PerfTrackConfigDto getConfig() {
        long now = System.currentTimeMillis();
        if (configCache != null && now - configCacheTime < 5000L) {
            return configCache;
        }
        PerfTrackConfigDto cfg = new PerfTrackConfigDto();
        cfg.setEnabled(configService.getBooleanConfig(CONFIG_KEY_ENABLED, true));
        cfg.setLaunchEnabled(configService.getBooleanConfig(CONFIG_KEY_LAUNCH_ENABLED, true));
        String codesStr = configService.getConfig(CONFIG_KEY_CODES, String.join(",", PerfTrackConfigDto.defaultPageCodes()));
        List<String> codes = parseCodes(codesStr);
        cfg.setPageCodes(codes);
        cfg.setSampleRate(clampDouble(parseDouble(configService.getConfig(CONFIG_KEY_SAMPLE_RATE, "1.0"), 1.0), 0.0, 1.0));
        cfg.setSlowThresholdMs(clampInt(parseInt(configService.getConfig(CONFIG_KEY_SLOW_MS, "2000"), 2000), 100, 60000));
        cfg.setTimeoutMs(clampInt(parseInt(configService.getConfig(CONFIG_KEY_TIMEOUT_MS, "10000"), 10000), 1000, 60000));
        configCache = cfg;
        configCacheTime = now;
        return cfg;
    }

    @Transactional
    public PerfTrackConfigDto updateConfig(PerfTrackConfigDto input) {
        PerfTrackConfigDto clean = new PerfTrackConfigDto();
        clean.setEnabled(input.isEnabled());
        clean.setLaunchEnabled(input.isLaunchEnabled());
        List<String> codes = new ArrayList<>();
        if (input.getPageCodes() != null) {
            for (String code : input.getPageCodes()) {
                if (code != null && CODE_PATTERN.matcher(code.trim()).matches()) {
                    String trimmed = code.trim();
                    if (!codes.contains(trimmed)) codes.add(trimmed);
                }
            }
        }
        String joined = String.join(",", codes);
        if (joined.length() > 480) {
            throw new IllegalArgumentException("页面编码列表过长，sys_config 单值上限 500 字符");
        }
        clean.setPageCodes(codes);
        clean.setSampleRate(clampDouble(input.getSampleRate(), 0.0, 1.0));
        clean.setSlowThresholdMs(clampInt(input.getSlowThresholdMs(), 100, 60000));
        clean.setTimeoutMs(clampInt(input.getTimeoutMs(), 1000, 60000));

        configService.updateConfig(CONFIG_KEY_ENABLED, String.valueOf(clean.isEnabled()));
        configService.updateConfig(CONFIG_KEY_LAUNCH_ENABLED, String.valueOf(clean.isLaunchEnabled()));
        configService.updateConfig(CONFIG_KEY_CODES, String.join(",", clean.getPageCodes()));
        configService.updateConfig(CONFIG_KEY_SAMPLE_RATE, String.valueOf(clean.getSampleRate()));
        configService.updateConfig(CONFIG_KEY_SLOW_MS, String.valueOf(clean.getSlowThresholdMs()));
        configService.updateConfig(CONFIG_KEY_TIMEOUT_MS, String.valueOf(clean.getTimeoutMs()));
        configCacheTime = 0L;
        return clean;
    }

    public void submitLaunch(PerfLaunchDto input) {
        PerfLaunchDto clean = normalizeLaunch(input);
        try {
            byte[] body = objectMapper.writeValueAsBytes(clean);
            MessageProperties props = new MessageProperties();
            props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            props.setContentEncoding("UTF-8");
            rabbitTemplate.send(exchange, launchRoutingKey, new Message(body, props));
        } catch (Exception e) {
            throw new IllegalStateException("冷启动性能队列投递失败", e);
        }
    }

    public int submitPageBatch(PerfPageBatchRequest request) {
        if (request == null || request.getPageLoads() == null || request.getPageLoads().isEmpty()) {
            throw new IllegalArgumentException("pageLoads 不能为空");
        }
        if (request.getPageLoads().size() > 100) {
            throw new IllegalArgumentException("单批页面加载记录不能超过 100 条");
        }
        List<PerfPageLoadDto> cleanList = new ArrayList<>();
        for (PerfPageLoadDto item : request.getPageLoads()) {
            if (item != null) cleanList.add(normalizePage(item));
        }
        if (cleanList.isEmpty()) return 0;

        try {
            // 按最大 50 条切分为一条 MQ 消息，避免单包过大；重试由 record_id 幂等兜底
            for (int i = 0; i < cleanList.size(); i += 50) {
                List<PerfPageLoadDto> chunk = cleanList.subList(i, Math.min(i + 50, cleanList.size()));
                PerfPageBatchRequest payload = new PerfPageBatchRequest();
                payload.setBatchId(clean(request.getBatchId(), 64));
                payload.setPageLoads(chunk);
                byte[] body = objectMapper.writeValueAsBytes(payload);
                MessageProperties props = new MessageProperties();
                props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
                props.setContentEncoding("UTF-8");
                rabbitTemplate.send(exchange, pageRoutingKey, new Message(body, props));
            }
            return cleanList.size();
        } catch (Exception e) {
            throw new IllegalStateException("页面性能队列投递失败", e);
        }
    }

    public void consumeLaunch(String json) throws Exception {
        PerfLaunchDto dto = objectMapper.readValue(json, PerfLaunchDto.class);
        mapper.insertLaunchIgnore(toRecord(normalizeLaunch(dto)));
    }

    public void consumePageBatch(String json) throws Exception {
        PerfPageBatchRequest batch = objectMapper.readValue(json, PerfPageBatchRequest.class);
        if (batch.getPageLoads() == null || batch.getPageLoads().isEmpty()) return;
        List<PerfPageLoadRecord> records = new ArrayList<>();
        for (PerfPageLoadDto dto : batch.getPageLoads()) {
            if (dto != null) records.add(toRecord(normalizePage(dto)));
        }
        if (!records.isEmpty()) {
            // MySQL 单条 INSERT 包安全，50 条一批写入
            mapper.insertPageBatchIgnore(records);
        }
    }

    @Transactional(readOnly = true)
    public PageResult<Map<String, Object>> pageLaunches(int pageNum, int pageSize, String startDate, String endDate,
                                                       String userName, String appVer, String platform,
                                                       String landingPage, String timeSource, Integer resultStatus,
                                                       String launchId) {
        PageHelper.startPage(Math.max(1, pageNum), clampInt(pageSize, 1, 200));
        List<Map<String, Object>> list = mapper.selectLaunchList(startDate, endDate, userName, appVer, platform,
                landingPage, timeSource, resultStatus, launchId);
        return toPageResult(list);
    }

    @Transactional(readOnly = true)
    public PageResult<Map<String, Object>> pageLoads(int pageNum, int pageSize, String startDate, String endDate,
                                                    String pageCode, String bizKey, String userName, String appVer,
                                                    String platform, String networkType, Integer resultStatus,
                                                    String launchId) {
        PageHelper.startPage(Math.max(1, pageNum), clampInt(pageSize, 1, 200));
        List<Map<String, Object>> list = mapper.selectPageList(startDate, endDate, pageCode, bizKey, userName,
                appVer, platform, networkType, resultStatus, launchId);
        return toPageResult(list);
    }

    public Map<String, Object> overview(int days) {
        int safeDays = clampInt(days, 1, 90);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("launch", mapper.selectLaunchOverview(safeDays));
        result.put("page", mapper.selectPageOverview(safeDays));
        result.put("launchPercentiles", launchPercentiles(safeDays, null, null, "home_data_ms"));
        result.put("homeReadyPercentiles", launchPercentiles(safeDays, null, null, "home_ready_ms"));
        result.put("firstFramePercentiles", launchPercentiles(safeDays, null, null, "first_frame_ms"));
        result.put("appVersions", mapper.selectDistinctAppVersions());
        return result;
    }

    public Map<String, Object> launchPercentiles(int days, String appVer, String platform, String metric) {
        if (!LAUNCH_METRICS.contains(metric)) throw new IllegalArgumentException("非法启动指标字段");
        long total = mapper.countLaunchMetric(metric, clampInt(days, 1, 90), appVer, platform);
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("count", total);
        map.put("p50", percentileValue(total, 0.50, off -> mapper.selectLaunchMetricAt(metric, days, appVer, platform, off)));
        map.put("p90", percentileValue(total, 0.90, off -> mapper.selectLaunchMetricAt(metric, days, appVer, platform, off)));
        map.put("p95", percentileValue(total, 0.95, off -> mapper.selectLaunchMetricAt(metric, days, appVer, platform, off)));
        return map;
    }

    public Map<String, Object> pagePercentiles(int days, String pageCode, String appVer, String platform, String metric) {
        if (!PAGE_METRICS.contains(metric)) throw new IllegalArgumentException("非法页面指标字段");
        int safeDays = clampInt(days, 1, 90);
        long total = mapper.countPageMetric(metric, safeDays, pageCode, appVer, platform);
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("count", total);
        map.put("p50", percentileValue(total, 0.50, off -> mapper.selectPageMetricAt(metric, safeDays, pageCode, appVer, platform, off)));
        map.put("p90", percentileValue(total, 0.90, off -> mapper.selectPageMetricAt(metric, safeDays, pageCode, appVer, platform, off)));
        map.put("p95", percentileValue(total, 0.95, off -> mapper.selectPageMetricAt(metric, safeDays, pageCode, appVer, platform, off)));
        return map;
    }

    public List<Map<String, Object>> launchTrend(int days) {
        int safeDays = clampInt(days, 1, 90);
        String fmt = safeDays <= 1 ? "%m-%d %H:00" : "%Y-%m-%d";
        return mapper.selectLaunchTrend(safeDays, fmt);
    }

    public Map<String, Object> pageStats(int days, String pageCode, String appVer, String platform, String networkType, String bizKey) {
        int safeDays = clampInt(days, 1, 90);
        int slowMs = getConfig().getSlowThresholdMs();
        List<Map<String, Object>> rank = mapper.selectPageRank(safeDays, slowMs, pageCode, appVer, platform, networkType, bizKey, 100);
        String fmt = safeDays <= 1 ? "%m-%d %H:00" : "%Y-%m-%d";
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("rank", rank);
        result.put("dataReadyPercentiles", pagePercentiles(safeDays, pageCode, appVer, platform, "data_ready_ms"));
        result.put("trend", mapper.selectPageTrend(safeDays, fmt, pageCode));
        return result;
    }

    public Map<String, Object> dimensions(int days, String dimension, String type, String pageCode) {
        String col = DIMENSION_COLUMNS.get(dimension);
        if (col == null) throw new IllegalArgumentException("不支持的统计维度");
        int safeDays = clampInt(days, 1, 90);
        Map<String, Object> result = new LinkedHashMap<>();
        if ("page".equalsIgnoreCase(type)) {
            result.put("list", mapper.selectPageDimensions(col, safeDays, pageCode));
        } else {
            result.put("list", mapper.selectLaunchDimensions(col, safeDays));
        }
        return result;
    }

    private Integer percentileValue(long total, double p, java.util.function.Function<Integer, Integer> loader) {
        if (total <= 0) return null;
        int offset = (int) Math.max(0, Math.ceil(total * p) - 1);
        Integer value = loader.apply(offset);
        return value;
    }

    private <T> PageResult<T> toPageResult(List<T> list) {
        PageInfo<T> info = new PageInfo<>(list);
        return new PageResult<>(info.getList(), info.getTotal(), info.getPageNum(), info.getPageSize(), info.getPages());
    }

    private PerfLaunchDto normalizeLaunch(PerfLaunchDto in) {
        if (in == null || in.getLaunchId() == null || in.getLaunchId().trim().isEmpty() || in.getLaunchId().length() > 64) {
            throw new IllegalArgumentException("launchId 不能为空且长度不能超过 64");
        }
        PerfLaunchDto out = new PerfLaunchDto();
        out.setLaunchId(in.getLaunchId().trim());
        out.setAppCode(defaultStr(clean(in.getAppCode(), 64), "szyd"));
        out.setLaunchTime(validEpoch(in.getLaunchTime()));
        out.setProcessToMainMs(validDuration(in.getProcessToMainMs(), 120000));
        out.setMainToFirstFrameMs(validDuration(in.getMainToFirstFrameMs(), 60000));
        out.setFirstFrameMs(validDuration(in.getFirstFrameMs(), 120000));
        out.setSplashMs(validDuration(in.getSplashMs(), 120000));
        out.setBiometricWaitMs(validDuration(in.getBiometricWaitMs(), 180000));
        out.setHomeDataMs(validDuration(in.getHomeDataMs(), 60000));
        out.setHomeReadyMs(validDuration(in.getHomeReadyMs(), 240000));
        out.setSplashSkipped(in.getSplashSkipped() != null && in.getSplashSkipped() == 1 ? 1 : 0);
        out.setLandingPage(clean(in.getLandingPage(), 32));
        out.setEntrySource(clean(in.getEntrySource(), 32));
        out.setTimeSource(clean(in.getTimeSource(), 24));
        out.setResultStatus(validStatus(in.getResultStatus(), 2));
        out.setSessionId(clean(in.getSessionId(), 64));
        out.setUserId(clean(in.getUserId(), 64));
        out.setUserName(clean(in.getUserName(), 128));
        out.setDeviceId(clean(in.getDeviceId(), 128));
        out.setAppVer(clean(in.getAppVer(), 32));
        out.setBuildNumber(clean(in.getBuildNumber(), 32));
        out.setPlatform(clean(in.getPlatform(), 16));
        out.setOsVer(clean(in.getOsVer(), 50));
        out.setDeviceModel(clean(in.getDeviceModel(), 100));
        out.setNetworkType(clean(in.getNetworkType(), 20));
        out.setExtra(sanitizeJson(in.getExtra()));
        return out;
    }

    private PerfPageLoadDto normalizePage(PerfPageLoadDto in) {
        if (in == null || in.getRecordId() == null || in.getRecordId().trim().isEmpty() || in.getRecordId().length() > 64) {
            throw new IllegalArgumentException("recordId 不能为空且长度不能超过 64");
        }
        if (in.getPageCode() == null || !CODE_PATTERN.matcher(in.getPageCode()).matches()) {
            throw new IllegalArgumentException("pageCode 非法");
        }
        PerfPageLoadDto out = new PerfPageLoadDto();
        out.setRecordId(in.getRecordId().trim());
        out.setLaunchId(clean(in.getLaunchId(), 64));
        out.setAppCode(defaultStr(clean(in.getAppCode(), 64), "szyd"));
        out.setPageCode(in.getPageCode().trim());
        out.setPageName(clean(in.getPageName(), 128));
        out.setPageType(defaultStr(clean(in.getPageType(), 16), "native"));
        out.setBizKey(clean(in.getBizKey(), 512));
        out.setPageTitle(clean(in.getPageTitle(), 128));
        out.setReferrerCode(clean(in.getReferrerCode(), 64));
        out.setLoadScene(defaultStr(clean(in.getLoadScene(), 16), "initial"));
        out.setLoadTime(validEpoch(in.getLoadTime()));
        out.setFirstFrameMs(validDuration(in.getFirstFrameMs(), 60000));
        out.setDataReadyMs(validDuration(in.getDataReadyMs(), 60000));
        out.setWebVisibleMs(validDuration(in.getWebVisibleMs(), 60000));
        out.setWebLoadStopMs(validDuration(in.getWebLoadStopMs(), 60000));
        out.setResultStatus(validStatus(in.getResultStatus(), 3));
        out.setErrorMsg(sanitizeError(in.getErrorMsg()));
        out.setDataSource(clean(in.getDataSource(), 16));
        out.setSessionId(clean(in.getSessionId(), 64));
        out.setUserId(clean(in.getUserId(), 64));
        out.setUserName(clean(in.getUserName(), 128));
        out.setDeviceId(clean(in.getDeviceId(), 128));
        out.setAppVer(clean(in.getAppVer(), 32));
        out.setBuildNumber(clean(in.getBuildNumber(), 32));
        out.setPlatform(clean(in.getPlatform(), 16));
        out.setNetworkType(clean(in.getNetworkType(), 20));
        out.setExtra(sanitizeJson(in.getExtra()));
        return out;
    }

    private PerfLaunchRecord toRecord(PerfLaunchDto d) {
        PerfLaunchRecord r = new PerfLaunchRecord();
        r.setLaunchId(d.getLaunchId()); r.setAppCode(d.getAppCode());
        r.setLaunchTime(toDateTime(d.getLaunchTime())); r.setRecvTime(now());
        r.setProcessToMainMs(d.getProcessToMainMs()); r.setMainToFirstFrameMs(d.getMainToFirstFrameMs());
        r.setFirstFrameMs(d.getFirstFrameMs()); r.setSplashMs(d.getSplashMs());
        r.setBiometricWaitMs(d.getBiometricWaitMs()); r.setHomeDataMs(d.getHomeDataMs()); r.setHomeReadyMs(d.getHomeReadyMs());
        r.setSplashSkipped(d.getSplashSkipped()); r.setLandingPage(d.getLandingPage()); r.setEntrySource(d.getEntrySource());
        r.setTimeSource(d.getTimeSource()); r.setResultStatus(d.getResultStatus()); r.setSessionId(d.getSessionId());
        r.setUserId(d.getUserId()); r.setUserName(d.getUserName()); r.setDeviceId(d.getDeviceId());
        r.setAppVer(d.getAppVer()); r.setBuildNumber(d.getBuildNumber()); r.setPlatform(d.getPlatform());
        r.setOsVer(d.getOsVer()); r.setDeviceModel(d.getDeviceModel()); r.setNetworkType(d.getNetworkType()); r.setExtra(d.getExtra());
        return r;
    }

    private PerfPageLoadRecord toRecord(PerfPageLoadDto d) {
        PerfPageLoadRecord r = new PerfPageLoadRecord();
        r.setRecordId(d.getRecordId()); r.setLaunchId(d.getLaunchId()); r.setAppCode(d.getAppCode());
        r.setPageCode(d.getPageCode()); r.setPageName(d.getPageName()); r.setPageType(d.getPageType());
        r.setBizKey(d.getBizKey()); r.setPageTitle(d.getPageTitle()); r.setReferrerCode(d.getReferrerCode());
        r.setLoadScene(d.getLoadScene()); r.setLoadTime(toDateTime(d.getLoadTime())); r.setRecvTime(now());
        r.setFirstFrameMs(d.getFirstFrameMs()); r.setDataReadyMs(d.getDataReadyMs());
        r.setWebVisibleMs(d.getWebVisibleMs()); r.setWebLoadStopMs(d.getWebLoadStopMs());
        r.setResultStatus(d.getResultStatus()); r.setErrorMsg(d.getErrorMsg()); r.setDataSource(d.getDataSource());
        r.setSessionId(d.getSessionId()); r.setUserId(d.getUserId()); r.setUserName(d.getUserName()); r.setDeviceId(d.getDeviceId());
        r.setAppVer(d.getAppVer()); r.setBuildNumber(d.getBuildNumber()); r.setPlatform(d.getPlatform());
        r.setNetworkType(d.getNetworkType()); r.setExtra(d.getExtra());
        return r;
    }

    private LocalDateTime now() { return LocalDateTime.now(ZONE); }

    private LocalDateTime toDateTime(long epochMs) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs), ZONE);
    }

    private long validEpoch(Long value) {
        long now = System.currentTimeMillis();
        if (value == null || value < 946684800000L || value > now + 86400000L) return now;
        return value;
    }

    private Integer validDuration(Integer v, int max) {
        if (v == null || v < 0 || v > max) return null;
        return v;
    }

    private Integer validStatus(Integer v, int max) {
        return v == null || v < 0 || v > max ? 0 : v;
    }

    private String sanitizeJson(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String s = raw.length() > 8000 ? raw.substring(0, 8000) : raw;
        try {
            JsonNode node = objectMapper.readTree(s);
            if (node.isContainerNode()) return s;
            return objectMapper.writeValueAsString(Map.of("value", s));
        } catch (Exception e) {
            try {
                return objectMapper.writeValueAsString(Map.of("text", s));
            } catch (Exception ex) {
                return null;
            }
        }
    }

    private String sanitizeError(String raw) {
        if (raw == null) return null;
        String cleaned = raw.replaceAll("(?i)(token|mToken|access_token)=[^\\s&,;]+", "$1=***");
        return clean(cleaned, 255);
    }

    private static List<String> parseCodes(String raw) {
        List<String> result = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return PerfTrackConfigDto.defaultPageCodes();
        for (String part : raw.split(",")) {
            String s = part.trim();
            if (CODE_PATTERN.matcher(s).matches() && !result.contains(s)) result.add(s);
        }
        return result.isEmpty() ? PerfTrackConfigDto.defaultPageCodes() : result;
    }

    private static String clean(String value, int max) {
        if (value == null) return null;
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return null;
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }

    private static String defaultStr(String value, String fallback) { return value == null ? fallback : value; }
    private static int parseInt(String v, int d) { try { return Integer.parseInt(v); } catch (Exception e) { return d; } }
    private static double parseDouble(String v, double d) { try { return Double.parseDouble(v); } catch (Exception e) { return d; } }
    private static int clampInt(int v, int min, int max) { return Math.max(min, Math.min(max, v)); }
    private static double clampDouble(double v, double min, double max) { return Math.max(min, Math.min(max, v)); }
}
