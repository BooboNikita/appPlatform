package com.app.appplatform.consumer;

import com.app.appplatform.service.PerfTrackService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class PerfTrackConsumer {

    private final PerfTrackService perfTrackService;

    public PerfTrackConsumer(PerfTrackService perfTrackService) {
        this.perfTrackService = perfTrackService;
    }

    @RabbitListener(queues = "${rabbitmq.queue.perf-launch:app.perf.launch.queue}")
    public void onLaunch(Message message) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        try {
            perfTrackService.consumeLaunch(body);
        } catch (Exception e) {
            log.error("Failed to consume perf launch message: {}", e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }

    @RabbitListener(queues = "${rabbitmq.queue.perf-page:app.perf.page.queue}")
    public void onPageBatch(Message message) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        try {
            perfTrackService.consumePageBatch(body);
        } catch (Exception e) {
            log.error("Failed to consume perf page batch message: {}", e.getMessage(), e);
            throw new RuntimeException(e);
        }
    }
}
