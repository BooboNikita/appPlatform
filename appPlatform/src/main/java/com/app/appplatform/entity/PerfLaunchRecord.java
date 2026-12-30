package com.app.appplatform.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PerfLaunchRecord {
    private Long id;
    private String launchId;
    private String appCode;
    private LocalDateTime launchTime;
    private LocalDateTime recvTime;
    private Integer processToMainMs;
    private Integer mainToFirstFrameMs;
    private Integer firstFrameMs;
    private Integer splashMs;
    private Integer biometricWaitMs;
    private Integer homeDataMs;
    private Integer homeReadyMs;
    private Integer splashSkipped;
    private String landingPage;
    private String entrySource;
    private String timeSource;
    private Integer resultStatus;
    private String sessionId;
    private String userId;
    private String userName;
    private String deviceId;
    private String appVer;
    private String buildNumber;
    private String platform;
    private String osVer;
    private String deviceModel;
    private String networkType;
    private String extra;
}
