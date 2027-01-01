package com.lifeevent.service;

import com.lifeevent.service.support.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 版本信息接口（黑盒，契约 + 发布一致性）。
 *
 * <p>核心断言是「版本号真的被 Maven 资源过滤注入」而不是残留占位符 {@code @project.version@}
 * 或兜底值 {@code dev}——这正是发布时最容易出错的地方。
 */
@DisplayName("V 版本信息")
class VersionTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("V-01 无需登录即可读取版本，返回 name 与合法 SemVer 版本号")
    void versionIsPublicAndSemVer() throws Exception {
        var result = apiGet("/api/version", null).andExpect(status().isOk());
        assertCode(result, 0);

        var data = json(result).path("data");
        assertThat(data.path("name").asText()).isEqualTo("life-event-service");
        assertThat(data.path("version").asText())
                .as("版本号应来自 pom.xml 资源过滤，不能是占位符或兜底值")
                .matches("^\\d+\\.\\d+\\.\\d+$");
    }

    @Test
    @DisplayName("V-02 版本号与 pom.xml 中声明的版本一致")
    void versionMatchesPom() throws Exception {
        String declared = readPomVersion();
        String actual = json(apiGet("/api/version", null)).path("data").path("version").asText();

        assertThat(actual).isEqualTo(declared);
    }

    /** 直接读取工程 pom.xml 的 project.version（位于 parent 之后、缩进为 2 个空格的那一行）。 */
    private String readPomVersion() throws Exception {
        var pom = java.nio.file.Path.of("pom.xml");
        if (!java.nio.file.Files.exists(pom)) {
            pom = java.nio.file.Path.of("backend/pom.xml");
        }
        return java.nio.file.Files.readAllLines(pom).stream()
                .filter(line -> line.matches("^ {2}<version>.*</version>$"))
                .map(line -> line.replaceAll("^ {2}<version>(.*)</version>$", "$1"))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("pom.xml 中未找到 project.version"));
    }
}
