package com.datakube.service.config;

import io.kubernetes.client.openapi.ApiClient;
import io.kubernetes.client.openapi.apis.CoreV1Api;
import io.kubernetes.client.openapi.apis.CustomObjectsApi;
import io.kubernetes.client.util.Config;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class KubernetesConfig {

    private static final Logger log = LoggerFactory.getLogger(KubernetesConfig.class);

    @Bean
    @ConditionalOnProperty(name = "kubernetes.enabled", havingValue = "true", matchIfMissing = true)
    public CoreV1Api coreV1Api() throws Exception {

        ApiClient client;
        if (System.getenv("KUBERNETES_SERVICE_HOST") != null) {
            client = io.kubernetes.client.util.Config.fromCluster();;
        } else {
            client = Config.defaultClient(); // local dev
        }
        io.kubernetes.client.openapi.Configuration.setDefaultApiClient(client);

        log.info("env:: {}",System.getenv("KUBERNETES_SERVICE_HOST"));
        // 🔍 Print client details
        log.info("Kubernetes API BasePath: {}", client.getBasePath());
        log.info("Kubernetes Debug Enabled: {}", client.isDebugging());
        log.info("Kubernetes SSL Verification: {}", client.isVerifyingSsl());
        log.info("Kubernetes Read Timeout (ms): {}", client.getReadTimeout());
        if (client.getHttpClient() != null) {
            log.info("Kubernetes HTTP Client: {}", client.getHttpClient().toString());
        }

        // Set as default
        io.kubernetes.client.openapi.Configuration.setDefaultApiClient(client);

        return new CoreV1Api(client);
    }

    @Bean
    @ConditionalOnProperty(name = "kubernetes.enabled", havingValue = "true", matchIfMissing = true)
    public CustomObjectsApi customObjectsApi() throws Exception {
        ApiClient client;
        if (System.getenv("KUBERNETES_SERVICE_HOST") != null) {
            client = io.kubernetes.client.util.Config.fromCluster();
        } else {
            client = io.kubernetes.client.util.Config.defaultClient(); // local dev
        }
        io.kubernetes.client.openapi.Configuration.setDefaultApiClient(client);

        client.setDebugging(true);

        log.info("env:: {}",System.getenv("KUBERNETES_SERVICE_HOST"));
        // 🔍 Print client details
        log.info("Kubernetes custom API BasePath: {}", client.getBasePath());
        log.info("Kubernetes custom Debug Enabled: {}", client.isDebugging());
        log.info("Kubernetes custom SSL Verification: {}", client.isVerifyingSsl());
        log.info("Kubernetes custom Read Timeout (ms): {}", client.getReadTimeout());
        if (client.getHttpClient() != null) {
            log.info("Kubernetes custom HTTP Client: {}", client.getHttpClient().toString());
        }
        return new CustomObjectsApi(client);
    }
}
