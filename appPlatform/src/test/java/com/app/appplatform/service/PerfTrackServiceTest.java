package com.app.appplatform.service;

import com.app.appplatform.dto.perf.PerfLaunchDto;
import com.app.appplatform.dto.perf.PerfPageBatchRequest;
import com.app.appplatform.dto.perf.PerfPageLoadDto;
import com.app.appplatform.dto.perf.PerfTrackConfigDto;
import com.app.appplatform.entity.PerfPageLoadRecord;
import com.app.appplatform.mapper.primary.PerfTrackMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PerfTrackServiceTest {

    private PerfTrackMapper mapper;
    private ConfigService configService;
    private RabbitTemplate rabbitTemplate;
    private ObjectMapper objectMapper;
    private PerfTrackService service;

    @BeforeEach
    void setUp() {
        mapper = mock(PerfTrackMapper.class);
        configService = mock(ConfigService.class);
        rabbitTemplate = mock(RabbitTemplate.class);
        objectMapper = new ObjectMapper();
        service = new PerfTrackService(mapper, configService, rabbitTemplate, objectMapper);
        ReflectionTestUtils.setField(service, "exchange", "app.perf.exchange");
        ReflectionTestUtils.setField(service, "launchRoutingKey", "app.perf.launch");
        ReflectionTestUtils.setField(service, "pageRoutingKey", "app.perf.page.batch");
    }

    @Test
    void batchOver100RejectedAnd100SplitIntoTwoMessages() throws Exception {
        PerfPageBatchRequest req = new PerfPageBatchRequest();
        req.setBatchId("b1");
        req.setPageLoads(pageItems(101));
        assertThrows(IllegalArgumentException.class, () -> service.submitPageBatch(req));

        req.setPageLoads(pageItems(100));
        int accepted = service.submitPageBatch(req);
        assertEquals(100, accepted);
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate, times(2)).send(eq("app.perf.exchange"), eq("app.perf.page.batch"), captor.capture());
        List<Message> messages = captor.getAllValues();
        PerfPageBatchRequest first = objectMapper.readValue(messages.get(0).getBody(), PerfPageBatchRequest.class);
        PerfPageBatchRequest second = objectMapper.readValue(messages.get(1).getBody(), PerfPageBatchRequest.class);
        assertEquals(50, first.getPageLoads().size());
        assertEquals(50, second.getPageLoads().size());

        service.consumePageBatch(new String(messages.get(0).getBody(), java.nio.charset.StandardCharsets.UTF_8));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PerfPageLoadRecord>> listCaptor = ArgumentCaptor.forClass(List.class);
        verify(mapper).insertPageBatchIgnore(listCaptor.capture());
        assertEquals(50, listCaptor.getValue().size());
    }

    @Test
    void launchExtraInvalidJsonIsSanitized() {
        PerfLaunchDto dto = new PerfLaunchDto();
        dto.setLaunchId("launch-1");
        dto.setExtra("not-json");
        service.submitLaunch(dto);

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(eq("app.perf.exchange"), eq("app.perf.launch"), captor.capture());
        PerfLaunchDto published = assertDoesNotThrow(() ->
                objectMapper.readValue(captor.getValue().getBody(), PerfLaunchDto.class));
        assertTrue(published.getExtra().startsWith("{"));
    }

    @Test
    void compactCodesConfigLengthGuardAndDefaultLength() {
        when(configService.getConfig(eq(PerfTrackService.CONFIG_KEY_CODES), any())).thenReturn("");
        String defaultJoined = String.join(",", PerfTrackConfigDto.defaultPageCodes());
        assertTrue(defaultJoined.length() < 480, "默认勾选编码必须小于 sys_config VARCHAR(500) 限制");

        PerfTrackConfigDto cfg = new PerfTrackConfigDto();
        List<String> tooLong = new ArrayList<>();
        for (int i = 0; i < 20; i++) tooLong.add("PAGE_CODE_" + "X".repeat(20) + "_" + i);
        cfg.setPageCodes(tooLong);
        assertThrows(IllegalArgumentException.class, () -> service.updateConfig(cfg));
    }

    private List<PerfPageLoadDto> pageItems(int count) {
        List<PerfPageLoadDto> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            PerfPageLoadDto d = new PerfPageLoadDto();
            d.setRecordId("r-" + i);
            d.setPageCode("TAB_HOME");
            d.setLoadTime(System.currentTimeMillis());
            d.setDataReadyMs(500 + i);
            list.add(d);
        }
        return list;
    }
}
