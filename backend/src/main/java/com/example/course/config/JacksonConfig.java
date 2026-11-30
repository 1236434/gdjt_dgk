package com.example.course.config;

import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.format.DateTimeFormatter;

/**
 * 统一 java.time 类型的 JSON 格式。
 *
 * <p>注意：{@code spring.jackson.date-format} 只作用于 {@link java.util.Date}，
 * 对 {@link java.time.LocalDateTime} 无效（默认会输出 ISO-8601 的
 * {@code 2026-11-30T13:50:36}）。离线格式由这里显式注册的 JSR-310 序列化器决定，
 * 保证接口返回与前端展示、数据库存储三者的格式一致。
 */
@Configuration
public class JacksonConfig {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer javaTimeFormatterCustomizer() {
        return builder -> builder
                .serializers(new LocalDateTimeSerializer(DATE_TIME),
                        new LocalDateSerializer(DATE),
                        new LocalTimeSerializer(TIME))
                .deserializers(new LocalDateTimeDeserializer(DATE_TIME),
                        new LocalDateDeserializer(DATE),
                        new LocalTimeDeserializer(TIME));
    }
}
