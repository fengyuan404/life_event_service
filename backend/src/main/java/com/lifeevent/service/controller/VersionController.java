package com.lifeevent.service.controller;

import com.lifeevent.service.dto.ApiResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 版本信息接口（公开，无需登录）。
 *
 * <p>用途：在运行环境中直接确认当前跑的是哪个发布版本。版本号由 Maven 资源过滤从 pom.xml 注入
 * {@code info.app.version}，因此与 git tag 保持一致。只返回应用名称与版本号，不含任何业务数据。
 */
@RestController
@RequestMapping("/api")
public class VersionController {

    private final String name;
    private final String version;

    public VersionController(@Value("${spring.application.name:life-event-service}") String name,
                            @Value("${info.app.version:dev}") String version) {
        this.name = name;
        this.version = version;
    }

    @GetMapping("/version")
    public ApiResponse<Map<String, String>> version() {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("version", version);
        return ApiResponse.ok(body);
    }
}
