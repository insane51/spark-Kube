package com.datakube.service.service;

import com.datakube.service.config.ApplicationIdMap;
import com.datakube.service.controller.SparkProxyController;
import com.datakube.service.util.Util;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

@Service
public class SparkProxyService {
    private static final Logger logger = LoggerFactory.getLogger(SparkProxyController.class);
    private static final String SPARK_UI_PORT = "4040";
    private final RestTemplate restTemplate = new RestTemplate();

    public ResponseEntity<byte[]> proxyGet(String applicationId, HttpServletRequest request){
        logger.info("=== STARTING PROXY REQUEST ===");
        logger.info("Application ID: {}", applicationId);
        logger.info("Request URI: {}", request.getRequestURI());
        logger.info("Query String: {}", request.getQueryString());
        logger.info("Method: {}", request.getMethod());
        logger.info("Headers: {}", getHeadersAsString(request));

        String proxyPrefix = "/yarn/" + applicationId;
        logger.info("Proxy prefix: {}", proxyPrefix);

        // 1️⃣ Resolve target Spark driver pod IP
        String podIp = ApplicationIdMap.getIp(applicationId);
        if (podIp == null) {
            logger.error("Pod IP not found for application ID: {}", applicationId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(("Application not found: " + applicationId)
                            .getBytes(StandardCharsets.UTF_8));
        }
        logger.info("Resolved pod IP: {} for application ID: {}", podIp, applicationId);

        // 2️⃣ Build target Spark UI URL
        String requestUri = request.getRequestURI();
        String path = requestUri.startsWith(proxyPrefix)
                ? requestUri.substring(proxyPrefix.length())
                : "";
        logger.info("Extracted path after removing proxy prefix: '{}'", path);

        UriComponentsBuilder builder = UriComponentsBuilder
                .fromUriString("http://" + podIp + ":" + SPARK_UI_PORT + path);
        if (request.getQueryString() != null) {
            builder.query(request.getQueryString());
        }

        String targetUrl = builder.toUriString();
        logger.info("Target URL built: {}", targetUrl);

        // 3️⃣ Forward headers
        HttpHeaders headers = new HttpHeaders();
        Collections.list(request.getHeaderNames())
                .forEach(h -> headers.add(h, request.getHeader(h)));
        headers.remove(HttpHeaders.HOST); // avoid mismatch
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        ResponseEntity<byte[]> upstreamResponse;
        try {
            logger.info("Making REST call to Spark UI...");
            long start = System.currentTimeMillis();
            upstreamResponse = restTemplate.exchange(targetUrl, HttpMethod.GET, entity, byte[].class);
            long duration = System.currentTimeMillis() - start;
            logger.info("REST call completed in {} ms with status: {}", duration, upstreamResponse.getStatusCode());
        } catch (Exception e) {
            logger.error("Error accessing internal Spark UI for URL: {}", targetUrl, e);
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(("Failed to reach Spark UI: " + e.getMessage())
                            .getBytes(StandardCharsets.UTF_8));
        }

        HttpHeaders upstreamHeaders = new HttpHeaders(upstreamResponse.getHeaders());
        byte[] responseBody = upstreamResponse.getBody() != null ? upstreamResponse.getBody() : new byte[0];

        // 4️⃣ Handle gzip-compressed responses
        String encoding = upstreamHeaders.getFirst(HttpHeaders.CONTENT_ENCODING);
        logger.info("UpstreamHeader: {}", upstreamHeaders);
        logger.info("Upstream Content-Encoding: {}", encoding);

        if (encoding != null && encoding.toLowerCase().contains("gzip")) {
            logger.info("Detected gzip compression. Decompressing...");
            try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(responseBody));
                 ByteArrayOutputStream baos = new ByteArrayOutputStream()) {

                byte[] buffer = new byte[8192];
                int n;
                while ((n = gis.read(buffer)) != -1) {
                    baos.write(buffer, 0, n);
                }
                responseBody = baos.toByteArray();
                logger.info("Decompressed response size: {} bytes", responseBody.length);

                // remove gzip header since content is now plain
                upstreamHeaders.remove(HttpHeaders.CONTENT_ENCODING);
            } catch (IOException e) {
                logger.error("Failed to decompress gzip body", e);
            }
        }

        // 5️⃣ Process response type
        MediaType contentType = upstreamHeaders.getContentType();
        logger.info("Processing response with content type: {}", contentType);

        if (contentType != null && contentType.includes(MediaType.TEXT_HTML)) {
            logger.info("HTML content detected — rewriting URLs...");

            String html = new String(responseBody, StandardCharsets.UTF_8);
            logger.info("Decoded HTML length: {}", html.length());

            String rewritten1 = Util.rewriteInternalUrls(html, proxyPrefix);
            String rewritten = Util.rewriteSparkUIRootPaths(rewritten1, proxyPrefix);
            byte[] rewrittenBytes = rewritten.getBytes(StandardCharsets.UTF_8);

            byte[] compressedBytes;
            try {
                compressedBytes = gzipCompress(rewrittenBytes);
            } catch (IOException e) {
                logger.error("Failed to GZIP HTML response", e);
                compressedBytes = rewrittenBytes; // fallback if compression fails
            }

            // Fix headers
            upstreamHeaders.remove(HttpHeaders.CONTENT_LENGTH);
            upstreamHeaders.remove(HttpHeaders.CONTENT_ENCODING);
            upstreamHeaders.remove(HttpHeaders.TRANSFER_ENCODING);

            upstreamHeaders.set(HttpHeaders.CONTENT_ENCODING, "gzip");
            upstreamHeaders.setContentLength(compressedBytes.length);

            logger.info("Rewritten HTML size: {} bytes", rewrittenBytes.length);
            logger.info("=== HTML PROXY REQUEST COMPLETED ===");

            return ResponseEntity.status(upstreamResponse.getStatusCode())
                    .headers(upstreamHeaders)
                    .body(compressedBytes);
        }
        else {
            logger.info("Non-HTML content detected — returning raw bytes");

            byte[] compressedBytes;
            try {
                compressedBytes = gzipCompress(responseBody);
            } catch (IOException e) {
                logger.error("Failed to GZIP non-HTML response", e);
                compressedBytes = responseBody; // fallback if compression fails
            }

            // Remove problematic headers
            upstreamHeaders.remove(HttpHeaders.CONTENT_LENGTH);
            upstreamHeaders.remove(HttpHeaders.CONTENT_ENCODING);
            upstreamHeaders.remove(HttpHeaders.TRANSFER_ENCODING);

            // Set new headers for GZIP
            upstreamHeaders.set(HttpHeaders.CONTENT_ENCODING, "gzip");
            upstreamHeaders.setContentLength(compressedBytes.length);


            logger.info("Compressed non-HTML response: original={} bytes, compressed={} bytes",
                    responseBody.length, compressedBytes.length);
            logger.info("=== NON-HTML PROXY REQUEST COMPLETED ===");

            logger.info("=== NON-HTML PROXY REQUEST COMPLETED ===");

            return ResponseEntity.status(upstreamResponse.getStatusCode())
                    .headers(upstreamHeaders)
                    .body(compressedBytes);

        }

    }

    private byte[] gzipCompress(byte[] data) throws IOException {
        if (data == null || data.length == 0) {
            return data;
        }
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream();
             GZIPOutputStream gzipOS = new GZIPOutputStream(bos)) {
            gzipOS.write(data);
            gzipOS.finish();
            return bos.toByteArray();
        }
    }

    private String getHeadersAsString(HttpServletRequest request) {
        StringBuilder headers = new StringBuilder();
        Collections.list(request.getHeaderNames()).forEach(headerName -> {
            headers.append(headerName).append(": ").append(request.getHeader(headerName)).append("; ");
        });
        return headers.toString();
    }

}
