package com.easyai.standardagent.vector;

import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.elasticsearch.client.RestHighLevelClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;

/**
 * 向量模块配置。
 */
@Configuration
@EnableConfigurationProperties(VectorProperties.class)
public class VectorModuleConfig {

    /**
     * Elasticsearch 客户端，仅在向量存储设置为 elasticsearch 时启用。
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(prefix = "agent.vector", name = "store", havingValue = "elasticsearch")
    public RestHighLevelClient restHighLevelClient(@Value("${elasticsearch.uris:http://localhost:9200}") String uris) {
        List<HttpHost> httpHosts = parseHttpHosts(uris);
        return new RestHighLevelClient(RestClient.builder(httpHosts.toArray(new HttpHost[0])));
    }

    private List<HttpHost> parseHttpHosts(String uris) {
        List<HttpHost> hosts = new ArrayList<>();
        if (!StringUtils.hasText(uris)) {
            hosts.add(HttpHost.create("http://localhost:9200"));
            return hosts;
        }
        for (String item : uris.split(",")) {
            String uriText = item == null ? "" : item.trim();
            if (!StringUtils.hasText(uriText)) {
                continue;
            }
            try {
                URI uri = new URI(uriText);
                int port = uri.getPort() > 0 ? uri.getPort() : ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80);
                hosts.add(new HttpHost(uri.getHost(), port, uri.getScheme()));
            } catch (URISyntaxException ex) {
                throw new IllegalArgumentException("无效的 Elasticsearch 地址: " + uriText, ex);
            }
        }
        if (hosts.isEmpty()) {
            hosts.add(HttpHost.create("http://localhost:9200"));
        }
        return hosts;
    }
}
