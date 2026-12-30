package com.app.appplatform.mapper.primary;

import com.app.appplatform.entity.PerfLaunchRecord;
import com.app.appplatform.entity.PerfPageLoadRecord;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface PerfTrackMapper {

    @Insert("""
        INSERT IGNORE INTO app_perf_launch (
            launch_id, app_code, launch_time, recv_time,
            process_to_main_ms, main_to_first_frame_ms, first_frame_ms,
            splash_ms, biometric_wait_ms, home_data_ms, home_ready_ms,
            splash_skipped, landing_page, entry_source, time_source, result_status,
            session_id, user_id, user_name, device_id, app_ver, build_number,
            platform, os_ver, device_model, network_type, extra
        ) VALUES (
            #{launchId}, #{appCode}, #{launchTime}, #{recvTime},
            #{processToMainMs}, #{mainToFirstFrameMs}, #{firstFrameMs},
            #{splashMs}, #{biometricWaitMs}, #{homeDataMs}, #{homeReadyMs},
            #{splashSkipped}, #{landingPage}, #{entrySource}, #{timeSource}, #{resultStatus},
            #{sessionId}, #{userId}, #{userName}, #{deviceId}, #{appVer}, #{buildNumber},
            #{platform}, #{osVer}, #{deviceModel}, #{networkType}, #{extra}
        )
        """)
    int insertLaunchIgnore(PerfLaunchRecord record);

    @Insert("""
        <script>
        INSERT IGNORE INTO app_perf_page_load (
            record_id, launch_id, app_code, page_code, page_name, page_type,
            biz_key, page_title, referrer_code, load_scene, load_time, recv_time,
            first_frame_ms, data_ready_ms, web_visible_ms, web_load_stop_ms,
            result_status, error_msg, data_source, session_id, user_id, user_name,
            device_id, app_ver, build_number, platform, network_type, extra
        ) VALUES
        <foreach collection="list" item="item" separator=",">
        (
            #{item.recordId}, #{item.launchId}, #{item.appCode}, #{item.pageCode}, #{item.pageName}, #{item.pageType},
            #{item.bizKey}, #{item.pageTitle}, #{item.referrerCode}, #{item.loadScene}, #{item.loadTime}, #{item.recvTime},
            #{item.firstFrameMs}, #{item.dataReadyMs}, #{item.webVisibleMs}, #{item.webLoadStopMs},
            #{item.resultStatus}, #{item.errorMsg}, #{item.dataSource}, #{item.sessionId}, #{item.userId}, #{item.userName},
            #{item.deviceId}, #{item.appVer}, #{item.buildNumber}, #{item.platform}, #{item.networkType}, #{item.extra}
        )
        </foreach>
        </script>
        """)
    int insertPageBatchIgnore(@Param("list") List<PerfPageLoadRecord> list);

    String LAUNCH_COLUMNS = """
        SELECT id, launch_id AS launchId, app_code AS appCode,
               DATE_FORMAT(launch_time, '%Y-%m-%d %H:%i:%s') AS launchTimeStr,
               DATE_FORMAT(recv_time, '%Y-%m-%d %H:%i:%s') AS recvTimeStr,
               process_to_main_ms AS processToMainMs, main_to_first_frame_ms AS mainToFirstFrameMs,
               first_frame_ms AS firstFrameMs, splash_ms AS splashMs,
               biometric_wait_ms AS biometricWaitMs, home_data_ms AS homeDataMs, home_ready_ms AS homeReadyMs,
               splash_skipped AS splashSkipped, landing_page AS landingPage, entry_source AS entrySource,
               time_source AS timeSource, result_status AS resultStatus,
               session_id AS sessionId, user_id AS userId, user_name AS userName, device_id AS deviceId,
               app_ver AS appVer, build_number AS buildNumber, platform AS platform, os_ver AS osVer,
               device_model AS deviceModel, network_type AS networkType, extra
        FROM app_perf_launch
        """;

    String LAUNCH_FILTER = """
        <where>
            <if test="startDate != null and startDate != ''">AND launch_time &gt;= #{startDate}</if>
            <if test="endDate != null and endDate != ''">AND launch_time &lt;= #{endDate}</if>
            <if test="userName != null and userName != ''">AND user_name LIKE CONCAT('%', #{userName}, '%')</if>
            <if test="appVer != null and appVer != ''">AND app_ver = #{appVer}</if>
            <if test="platform != null and platform != ''">AND platform = #{platform}</if>
            <if test="landingPage != null and landingPage != ''">AND landing_page = #{landingPage}</if>
            <if test="timeSource != null and timeSource != ''">AND time_source = #{timeSource}</if>
            <if test="resultStatus != null">AND result_status = #{resultStatus}</if>
            <if test="launchId != null and launchId != ''">AND launch_id = #{launchId}</if>
        </where>
        """;

    @Select("<script>" + LAUNCH_COLUMNS + LAUNCH_FILTER + " ORDER BY launch_time DESC, id DESC</script>")
    List<Map<String, Object>> selectLaunchList(@Param("startDate") String startDate,
                                              @Param("endDate") String endDate,
                                              @Param("userName") String userName,
                                              @Param("appVer") String appVer,
                                              @Param("platform") String platform,
                                              @Param("landingPage") String landingPage,
                                              @Param("timeSource") String timeSource,
                                              @Param("resultStatus") Integer resultStatus,
                                              @Param("launchId") String launchId);

    String PAGE_COLUMNS = """
        SELECT id, record_id AS recordId, launch_id AS launchId, app_code AS appCode,
               page_code AS pageCode, page_name AS pageName, page_type AS pageType,
               biz_key AS bizKey, page_title AS pageTitle, referrer_code AS referrerCode,
               load_scene AS loadScene,
               DATE_FORMAT(load_time, '%Y-%m-%d %H:%i:%s') AS loadTimeStr,
               DATE_FORMAT(recv_time, '%Y-%m-%d %H:%i:%s') AS recvTimeStr,
               first_frame_ms AS firstFrameMs, data_ready_ms AS dataReadyMs,
               web_visible_ms AS webVisibleMs, web_load_stop_ms AS webLoadStopMs,
               result_status AS resultStatus, error_msg AS errorMsg, data_source AS dataSource,
               session_id AS sessionId, user_id AS userId, user_name AS userName, device_id AS deviceId,
               app_ver AS appVer, build_number AS buildNumber, platform AS platform, network_type AS networkType, extra
        FROM app_perf_page_load
        """;

    String PAGE_FILTER = """
        <where>
            <if test="startDate != null and startDate != ''">AND load_time &gt;= #{startDate}</if>
            <if test="endDate != null and endDate != ''">AND load_time &lt;= #{endDate}</if>
            <if test="pageCode != null and pageCode != ''">AND page_code = #{pageCode}</if>
            <if test="bizKey != null and bizKey != ''">AND biz_key LIKE CONCAT('%', #{bizKey}, '%')</if>
            <if test="userName != null and userName != ''">AND user_name LIKE CONCAT('%', #{userName}, '%')</if>
            <if test="appVer != null and appVer != ''">AND app_ver = #{appVer}</if>
            <if test="platform != null and platform != ''">AND platform = #{platform}</if>
            <if test="networkType != null and networkType != ''">AND network_type = #{networkType}</if>
            <if test="resultStatus != null">AND result_status = #{resultStatus}</if>
            <if test="launchId != null and launchId != ''">AND launch_id = #{launchId}</if>
        </where>
        """;

    @Select("<script>" + PAGE_COLUMNS + PAGE_FILTER + " ORDER BY load_time DESC, id DESC</script>")
    List<Map<String, Object>> selectPageList(@Param("startDate") String startDate,
                                            @Param("endDate") String endDate,
                                            @Param("pageCode") String pageCode,
                                            @Param("bizKey") String bizKey,
                                            @Param("userName") String userName,
                                            @Param("appVer") String appVer,
                                            @Param("platform") String platform,
                                            @Param("networkType") String networkType,
                                            @Param("resultStatus") Integer resultStatus,
                                            @Param("launchId") String launchId);

    @Select("""
        SELECT COUNT(*) AS launchCount,
               COUNT(DISTINCT user_id) AS userCount,
               COUNT(DISTINCT device_id) AS deviceCount,
               ROUND(AVG(home_data_ms)) AS avgHomeDataMs,
               ROUND(AVG(home_ready_ms)) AS avgHomeReadyMs,
               ROUND(AVG(first_frame_ms)) AS avgFirstFrameMs,
               ROUND(MAX(home_data_ms)) AS maxHomeDataMs,
               SUM(CASE WHEN result_status <> 0 THEN 1 ELSE 0 END) AS abnormalCount
        FROM app_perf_launch
        WHERE launch_time >= DATE_SUB(NOW(), INTERVAL #{days} DAY)
        """)
    Map<String, Object> selectLaunchOverview(@Param("days") int days);

    @Select("""
        SELECT COUNT(*) AS pageLoadCount,
               COUNT(DISTINCT user_id) AS userCount,
               COUNT(DISTINCT device_id) AS deviceCount,
               ROUND(AVG(first_frame_ms)) AS avgFirstFrameMs,
               ROUND(AVG(data_ready_ms)) AS avgDataReadyMs,
               ROUND(AVG(web_visible_ms)) AS avgWebVisibleMs,
               SUM(CASE WHEN result_status <> 0 THEN 1 ELSE 0 END) AS abnormalCount
        FROM app_perf_page_load
        WHERE load_time >= DATE_SUB(NOW(), INTERVAL #{days} DAY)
        """)
    Map<String, Object> selectPageOverview(@Param("days") int days);

    @Select("""
        <script>
        SELECT COUNT(*) FROM app_perf_launch
        WHERE launch_time &gt;= DATE_SUB(NOW(), INTERVAL #{days} DAY)
          AND ${column} IS NOT NULL
          <if test="appVer != null and appVer != ''">AND app_ver = #{appVer}</if>
          <if test="platform != null and platform != ''">AND platform = #{platform}</if>
        </script>
        """)
    long countLaunchMetric(@Param("column") String column, @Param("days") int days,
                           @Param("appVer") String appVer, @Param("platform") String platform);

    @Select("""
        <script>
        SELECT ${column} FROM app_perf_launch
        WHERE launch_time &gt;= DATE_SUB(NOW(), INTERVAL #{days} DAY)
          AND ${column} IS NOT NULL
          <if test="appVer != null and appVer != ''">AND app_ver = #{appVer}</if>
          <if test="platform != null and platform != ''">AND platform = #{platform}</if>
        ORDER BY ${column} ASC LIMIT #{offset}, 1
        </script>
        """)
    Integer selectLaunchMetricAt(@Param("column") String column, @Param("days") int days,
                                 @Param("appVer") String appVer, @Param("platform") String platform,
                                 @Param("offset") int offset);

    @Select("""
        <script>
        SELECT COUNT(*) FROM app_perf_page_load
        WHERE load_time &gt;= DATE_SUB(NOW(), INTERVAL #{days} DAY)
          AND ${column} IS NOT NULL
          <if test="pageCode != null and pageCode != ''">AND page_code = #{pageCode}</if>
          <if test="appVer != null and appVer != ''">AND app_ver = #{appVer}</if>
          <if test="platform != null and platform != ''">AND platform = #{platform}</if>
        </script>
        """)
    long countPageMetric(@Param("column") String column, @Param("days") int days,
                         @Param("pageCode") String pageCode, @Param("appVer") String appVer,
                         @Param("platform") String platform);

    @Select("""
        <script>
        SELECT ${column} FROM app_perf_page_load
        WHERE load_time &gt;= DATE_SUB(NOW(), INTERVAL #{days} DAY)
          AND ${column} IS NOT NULL
          <if test="pageCode != null and pageCode != ''">AND page_code = #{pageCode}</if>
          <if test="appVer != null and appVer != ''">AND app_ver = #{appVer}</if>
          <if test="platform != null and platform != ''">AND platform = #{platform}</if>
        ORDER BY ${column} ASC LIMIT #{offset}, 1
        </script>
        """)
    Integer selectPageMetricAt(@Param("column") String column, @Param("days") int days,
                               @Param("pageCode") String pageCode, @Param("appVer") String appVer,
                               @Param("platform") String platform, @Param("offset") int offset);

    @Select("""
        SELECT DATE_FORMAT(launch_time, #{dateFormat}) AS timeBucket,
               COUNT(*) AS launchCount,
               ROUND(AVG(home_data_ms)) AS avgHomeDataMs,
               ROUND(AVG(home_ready_ms)) AS avgHomeReadyMs,
               ROUND(AVG(first_frame_ms)) AS avgFirstFrameMs,
               SUM(CASE WHEN result_status <> 0 THEN 1 ELSE 0 END) AS abnormalCount
        FROM app_perf_launch
        WHERE launch_time >= DATE_SUB(NOW(), INTERVAL #{days} DAY)
        GROUP BY timeBucket
        ORDER BY timeBucket ASC
        """)
    List<Map<String, Object>> selectLaunchTrend(@Param("days") int days, @Param("dateFormat") String dateFormat);

    @Select("""
        <script>
        SELECT page_code AS pageCode, MAX(page_name) AS pageName, MAX(page_type) AS pageType,
               IFNULL(biz_key, '') AS bizKey, COUNT(*) AS loadCount,
               ROUND(AVG(first_frame_ms)) AS avgFirstFrameMs,
               ROUND(AVG(data_ready_ms)) AS avgDataReadyMs,
               ROUND(AVG(web_visible_ms)) AS avgWebVisibleMs,
               ROUND(AVG(web_load_stop_ms)) AS avgWebLoadStopMs,
               SUM(CASE WHEN result_status &lt;&gt; 0 THEN 1 ELSE 0 END) AS failCount,
               SUM(CASE WHEN COALESCE(data_ready_ms, web_visible_ms, first_frame_ms, 0) &gt; #{slowMs} THEN 1 ELSE 0 END) AS slowCount
        FROM app_perf_page_load
        WHERE load_time &gt;= DATE_SUB(NOW(), INTERVAL #{days} DAY)
          <if test="pageCode != null and pageCode != ''">AND page_code = #{pageCode}</if>
          <if test="appVer != null and appVer != ''">AND app_ver = #{appVer}</if>
          <if test="platform != null and platform != ''">AND platform = #{platform}</if>
          <if test="networkType != null and networkType != ''">AND network_type = #{networkType}</if>
          <if test="bizKey != null and bizKey != ''">AND biz_key LIKE CONCAT('%', #{bizKey}, '%')</if>
        GROUP BY page_code, IFNULL(biz_key, '')
        ORDER BY loadCount DESC
        LIMIT #{limit}
        </script>
        """)
    List<Map<String, Object>> selectPageRank(@Param("days") int days, @Param("slowMs") int slowMs,
                                             @Param("pageCode") String pageCode, @Param("appVer") String appVer,
                                             @Param("platform") String platform, @Param("networkType") String networkType,
                                             @Param("bizKey") String bizKey, @Param("limit") int limit);

    @Select("""
        <script>
        SELECT DATE_FORMAT(load_time, #{dateFormat}) AS timeBucket,
               COUNT(*) AS loadCount, ROUND(AVG(first_frame_ms)) AS avgFirstFrameMs,
               ROUND(AVG(data_ready_ms)) AS avgDataReadyMs, ROUND(AVG(web_visible_ms)) AS avgWebVisibleMs,
               SUM(CASE WHEN result_status &lt;&gt; 0 THEN 1 ELSE 0 END) AS failCount
        FROM app_perf_page_load
        WHERE load_time &gt;= DATE_SUB(NOW(), INTERVAL #{days} DAY)
          <if test="pageCode != null and pageCode != ''">AND page_code = #{pageCode}</if>
        GROUP BY timeBucket ORDER BY timeBucket ASC
        </script>
        """)
    List<Map<String, Object>> selectPageTrend(@Param("days") int days, @Param("dateFormat") String dateFormat,
                                              @Param("pageCode") String pageCode);

    @Select("""
        <script>
        SELECT ${dimensionCol} AS dimensionValue, COUNT(*) AS launchCount,
               ROUND(AVG(home_data_ms)) AS avgHomeDataMs, ROUND(AVG(home_ready_ms)) AS avgHomeReadyMs,
               ROUND(AVG(first_frame_ms)) AS avgFirstFrameMs
        FROM app_perf_launch
        WHERE launch_time &gt;= DATE_SUB(NOW(), INTERVAL #{days} DAY)
          AND ${dimensionCol} IS NOT NULL
        GROUP BY ${dimensionCol} ORDER BY launchCount DESC LIMIT 30
        </script>
        """)
    List<Map<String, Object>> selectLaunchDimensions(@Param("dimensionCol") String dimensionCol, @Param("days") int days);

    @Select("""
        <script>
        SELECT ${dimensionCol} AS dimensionValue, COUNT(*) AS loadCount,
               ROUND(AVG(first_frame_ms)) AS avgFirstFrameMs, ROUND(AVG(data_ready_ms)) AS avgDataReadyMs,
               ROUND(AVG(web_visible_ms)) AS avgWebVisibleMs
        FROM app_perf_page_load
        WHERE load_time &gt;= DATE_SUB(NOW(), INTERVAL #{days} DAY)
          <if test="pageCode != null and pageCode != ''">AND page_code = #{pageCode}</if>
          AND ${dimensionCol} IS NOT NULL
        GROUP BY ${dimensionCol} ORDER BY loadCount DESC LIMIT 30
        </script>
        """)
    List<Map<String, Object>> selectPageDimensions(@Param("dimensionCol") String dimensionCol, @Param("days") int days,
                                                   @Param("pageCode") String pageCode);

    @Select("SELECT DISTINCT app_ver FROM app_perf_launch WHERE launch_time >= DATE_SUB(NOW(), INTERVAL 30 DAY) AND app_ver IS NOT NULL ORDER BY app_ver DESC")
    List<String> selectDistinctAppVersions();
}
