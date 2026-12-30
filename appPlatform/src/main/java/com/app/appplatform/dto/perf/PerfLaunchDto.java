package com.app.appplatform.dto.perf;

import lombok.Data;

@Data
public class PerfLaunchDto {
    private String launchId;
    private String appCode;
    private Long launchTime;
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
