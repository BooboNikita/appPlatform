package com.app.appplatform.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PerfPageLoadRecord {
    private Long id;
    private String recordId;
    private String launchId;
    private String appCode;
    private String pageCode;
    private String pageName;
    private String pageType;
    private String bizKey;
    private String pageTitle;
    private String referrerCode;
    private String loadScene;
    private LocalDateTime loadTime;
    private LocalDateTime recvTime;
    private Integer firstFrameMs;
    private Integer dataReadyMs;
    private Integer webVisibleMs;
    private Integer webLoadStopMs;
    private Integer resultStatus;
    private String errorMsg;
    private String dataSource;
    private String sessionId;
    private String userId;
    private String userName;
    private String deviceId;
    private String appVer;
    private String buildNumber;
    private String platform;
    private String networkType;
    private String extra;
}
