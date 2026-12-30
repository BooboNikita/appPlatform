package com.app.appplatform.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PerfRabbitMQConfig {

    @Value("${rabbitmq.exchange.perf:app.perf.exchange}")
    private String perfExchangeName;

    @Value("${rabbitmq.queue.perf-launch:app.perf.launch.queue}")
    private String launchQueueName;

    @Value("${rabbitmq.queue.perf-page:app.perf.page.queue}")
    private String pageQueueName;

    @Value("${rabbitmq.routing-key.perf-launch:app.perf.launch}")
    private String launchRoutingKey;

    @Value("${rabbitmq.routing-key.perf-page:app.perf.page.batch}")
    private String pageRoutingKey;

    @Bean
    public DirectExchange perfExchange() {
        return new DirectExchange(perfExchangeName, true, false);
    }

    @Bean
    public Queue perfLaunchQueue() {
        return new Queue(launchQueueName, true);
    }

    @Bean
    public Queue perfPageQueue() {
        return new Queue(pageQueueName, true);
    }

    @Bean
    public Binding perfLaunchBinding() {
        return BindingBuilder.bind(perfLaunchQueue()).to(perfExchange()).with(launchRoutingKey);
    }

    @Bean
    public Binding perfPageBinding() {
        return BindingBuilder.bind(perfPageQueue()).to(perfExchange()).with(pageRoutingKey);
    }
}
