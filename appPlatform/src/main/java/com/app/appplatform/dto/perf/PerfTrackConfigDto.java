package com.app.appplatform.dto.perf;

import lombok.Data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Data
public class PerfTrackConfigDto {
    private boolean enabled = true;
    private boolean launchEnabled = true;
    private List<String> pageCodes = new ArrayList<>();
    private double sampleRate = 1.0d;
    private int slowThresholdMs = 2000;
    private int timeoutMs = 10000;

    public static List<String> defaultPageCodes() {
        return new ArrayList<>(Arrays.asList(
                "TAB_HOME", "TAB_TODO", "TAB_CONTACTS",
                "HOME_APPLY_MENU", "HOME_NEWS_LIST", "HOME_NOTICE_LIST", "HOME_DETAIL", "WARN_DETAIL",
                "CONTACT_DETAIL", "LOGIN", "PDF_VIEWER", "WEBVIEW_COMMON"
        ));
    }
}
