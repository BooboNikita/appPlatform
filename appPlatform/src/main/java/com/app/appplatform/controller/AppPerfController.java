package com.app.appplatform.controller;

import com.app.appplatform.common.PageResult;
import com.app.appplatform.common.Result;
import com.app.appplatform.dto.perf.PerfLaunchDto;
import com.app.appplatform.dto.perf.PerfPageBatchRequest;
import com.app.appplatform.dto.perf.PerfTrackConfigDto;
import com.app.appplatform.service.PerfTrackService;
import jakarta.annotation.security.PermitAll;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api-app-perf")
public class AppPerfController {

    private final PerfTrackService perfTrackService;

    public AppPerfController(PerfTrackService perfTrackService) {
        this.perfTrackService = perfTrackService;
    }

    @PermitAll
    @GetMapping("/config")
    public Result<PerfTrackConfigDto> getConfig() {
        return Result.success(perfTrackService.getConfig());
    }

    @PermitAll
    @PostMapping("/launch")
    public Result<String> reportLaunch(@RequestBody PerfLaunchDto launch) {
        try {
            perfTrackService.submitLaunch(launch);
            return Result.success("提交成功");
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        } catch (Exception e) {
            return Result.error(503, "冷启动性能队列暂不可用，请稍后重试");
        }
    }

    @PermitAll
    @PostMapping("/batch")
    public Result<Map<String, Integer>> reportPageBatch(@RequestBody PerfPageBatchRequest request) {
        try {
            int accepted = perfTrackService.submitPageBatch(request);
            return Result.success(Map.of("accepted", accepted));
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        } catch (Exception e) {
            return Result.error(503, "页面性能队列暂不可用，请稍后重试");
        }
    }

    // 以下为管理端查询与配置接口，不加 @PermitAll，需后台 JWT 登录鉴权
    @GetMapping("/launches")
    public Result<PageResult<Map<String, Object>>> launches(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String userName,
            @RequestParam(required = false) String appVer,
            @RequestParam(required = false) String platform,
            @RequestParam(required = false) String landingPage,
            @RequestParam(required = false) String timeSource,
            @RequestParam(required = false) Integer resultStatus,
            @RequestParam(required = false) String launchId) {
        return Result.success(perfTrackService.pageLaunches(pageNum, pageSize, startDate, endDate, userName,
                appVer, platform, landingPage, timeSource, resultStatus, launchId));
    }

    @GetMapping("/page-loads")
    public Result<PageResult<Map<String, Object>>> pageLoads(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String pageCode,
            @RequestParam(required = false) String bizKey,
            @RequestParam(required = false) String userName,
            @RequestParam(required = false) String appVer,
            @RequestParam(required = false) String platform,
            @RequestParam(required = false) String networkType,
            @RequestParam(required = false) Integer resultStatus,
            @RequestParam(required = false) String launchId) {
        return Result.success(perfTrackService.pageLoads(pageNum, pageSize, startDate, endDate, pageCode,
                bizKey, userName, appVer, platform, networkType, resultStatus, launchId));
    }

    @GetMapping("/stats/overview")
    public Result<Map<String, Object>> overview(@RequestParam(defaultValue = "7") int days) {
        return Result.success(perfTrackService.overview(days));
    }

    @GetMapping("/stats/launch-trend")
    public Result<List<Map<String, Object>>> launchTrend(@RequestParam(defaultValue = "7") int days) {
        return Result.success(perfTrackService.launchTrend(days));
    }

    @GetMapping("/stats/page-rank")
    public Result<Map<String, Object>> pageRank(@RequestParam(defaultValue = "7") int days,
                                                @RequestParam(required = false) String pageCode,
                                                @RequestParam(required = false) String appVer,
                                                @RequestParam(required = false) String platform,
                                                @RequestParam(required = false) String networkType,
                                                @RequestParam(required = false) String bizKey) {
        return Result.success(perfTrackService.pageStats(days, pageCode, appVer, platform, networkType, bizKey));
    }

    @GetMapping("/stats/page-percentiles")
    public Result<Map<String, Object>> pagePercentiles(@RequestParam(defaultValue = "7") int days,
                                                       @RequestParam(required = false) String pageCode,
                                                       @RequestParam(required = false) String appVer,
                                                       @RequestParam(required = false) String platform,
                                                       @RequestParam(defaultValue = "data_ready_ms") String metric) {
        try {
            return Result.success(perfTrackService.pagePercentiles(days, pageCode, appVer, platform, metric));
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    @GetMapping("/stats/dimensions")
    public Result<Map<String, Object>> dimensions(@RequestParam(defaultValue = "7") int days,
                                                  @RequestParam(defaultValue = "appVer") String dimension,
                                                  @RequestParam(defaultValue = "launch") String type,
                                                  @RequestParam(required = false) String pageCode) {
        try {
            return Result.success(perfTrackService.dimensions(days, dimension, type, pageCode));
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    @GetMapping("/config/admin")
    public Result<PerfTrackConfigDto> adminConfig() {
        return Result.success(perfTrackService.getConfig());
    }

    @PostMapping("/config/admin")
    public Result<PerfTrackConfigDto> saveConfig(@RequestBody PerfTrackConfigDto config) {
        try {
            return Result.success(perfTrackService.updateConfig(config));
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }
}
