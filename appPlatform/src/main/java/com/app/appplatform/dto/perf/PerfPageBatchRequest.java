package com.app.appplatform.dto.perf;

import lombok.Data;

import java.util.List;

@Data
public class PerfPageBatchRequest {
    private String batchId;
    private List<PerfPageLoadDto> pageLoads;
}
