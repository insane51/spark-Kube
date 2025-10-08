package com.datakube.service.controller;

import com.datakube.service.config.ApplicationIdMap;
import com.datakube.service.util.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.zip.GZIPInputStream;

@RestController
@RequestMapping("/spark")
public class SparkProxyController {

    private final RestTemplate restTemplate = new RestTemplate();


    private static final String SPARK_UI_PORT = "4040";

    private static final Logger logger = LoggerFactory.getLogger(SparkProxyController.class);
    private static final String LOG_PREFIX = "[SPARK-PROXY] ";

    @GetMapping("/{applicationId}/**")
    public ResponseEntity<byte[]> proxyGet(
            @PathVariable("applicationId") String applicationId,
            HttpServletRequest request) {

        logger.info("=== STARTING PROXY REQUEST ===");
        logger.info("Application ID: {}", applicationId);
        logger.info("Request URI: {}", request.getRequestURI());
        logger.info("Query String: {}", request.getQueryString());
        logger.info("Method: {}", request.getMethod());
        logger.info("Headers: {}", getHeadersAsString(request));

        String proxyPrefix = "/spark/" + applicationId;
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

            String rewritten = Util.rewriteInternalUrls(html, proxyPrefix);
            byte[] rewrittenBytes = rewritten.getBytes(StandardCharsets.UTF_8);

            // Fix headers
            upstreamHeaders.remove(HttpHeaders.CONTENT_LENGTH);
            upstreamHeaders.remove(HttpHeaders.CONTENT_ENCODING);
            upstreamHeaders.remove(HttpHeaders.TRANSFER_ENCODING);
            upstreamHeaders.setContentLength(rewrittenBytes.length);

            logger.info("Rewritten HTML size: {} bytes", rewrittenBytes.length);
            logger.info("=== HTML PROXY REQUEST COMPLETED ===");

            return ResponseEntity.status(upstreamResponse.getStatusCode())
                    .headers(upstreamHeaders)
                    .body(rewrittenBytes);
        }else if (contentType != null &&
                (contentType.includes(MediaType.valueOf("application/javascript")) ||
                        contentType.includes(MediaType.valueOf("text/javascript")))) {

            // JS-specific rewriting
            logger.info("JavaScript content detected — applying API URL rewriting...");
            String js = new String(responseBody, StandardCharsets.UTF_8);
            int fetchedLength = responseBody.length;

            // Rewrite only /api/v1/applications/ URLs to include proxyPrefix
            String rewritten = js.replaceAll("(/api/v1/applications/)", proxyPrefix + "$1");
            byte[] rewrittenBytes = rewritten.getBytes(StandardCharsets.UTF_8);
            int rewrittenLength = rewrittenBytes.length;
            int diff = fetchedLength - rewrittenLength;

            // Fix headers
            upstreamHeaders.remove(HttpHeaders.CONTENT_LENGTH);
            upstreamHeaders.remove(HttpHeaders.CONTENT_ENCODING);
            upstreamHeaders.remove(HttpHeaders.TRANSFER_ENCODING);
            upstreamHeaders.setContentLength(rewrittenLength);

            logger.info("Rewritten JS size (delivered): {} bytes", rewrittenLength);
            logger.info("Diff (source - delivered): {} bytes", diff);
            logger.info("=== JS PROXY REQUEST COMPLETED ===");

            return ResponseEntity.status(upstreamResponse.getStatusCode())
                    .headers(upstreamHeaders)
                    .body(rewrittenBytes);
        } else {
            logger.info("Non-HTML content detected — returning raw bytes");

            String fileName = path.isEmpty() ? "unknown" : path.substring(path.lastIndexOf('/') + 1);
            int fetchedLength = responseBody.length;
            int rewrittenLength = fetchedLength; // no rewriting
            int diff = fetchedLength - rewrittenLength;

            // Remove problematic headers
            upstreamHeaders.remove(HttpHeaders.CONTENT_LENGTH);
            upstreamHeaders.remove(HttpHeaders.CONTENT_ENCODING);
            upstreamHeaders.remove(HttpHeaders.TRANSFER_ENCODING);
            upstreamHeaders.setContentLength(rewrittenLength);

            // Log details
            logger.info("Fetched non-HTML file: {}", fileName);
            logger.info("Fetched length from source: {} bytes", fetchedLength);
            logger.info("Delivered length to client: {} bytes", rewrittenLength);
            logger.info("Diff (source - delivered): {} bytes", diff);
            logger.info("=== NON-HTML PROXY REQUEST COMPLETED ===");

            return ResponseEntity.status(upstreamResponse.getStatusCode())
                    .headers(upstreamHeaders)
                    .body(responseBody);

//            return ResponseEntity.status(upstreamResponse.getStatusCode())
//                    .headers(upstreamHeaders)
//                    .body(responseBody);
        }
    }


    // Helper method to log headers
    private String getHeadersAsString(HttpServletRequest request) {
        StringBuilder headers = new StringBuilder();
        Collections.list(request.getHeaderNames()).forEach(headerName -> {
            headers.append(headerName).append(": ").append(request.getHeader(headerName)).append("; ");
        });
        return headers.toString();
    }


    @GetMapping("/proxy/**")
    public ResponseEntity<byte[]> proxySparkStatic(HttpServletRequest request) {
        System.out.println("=== [Proxy Static Request  1] ===");

        // 1️⃣ Get Referer header
        String referer = request.getHeader("Referer");
        System.out.println("Referer: " + referer);

        if (referer == null || !referer.contains("/spark/")) {
            return ResponseEntity.badRequest().body("Missing or invalid Referer header".getBytes());
        }

        // 2️⃣ Extract Pod IP from Referer
        String podIp;
        try {
            String[] parts = referer.split("/spark/");
            podIp = parts[1].split("/")[0];
            System.out.println("Extracted Pod IP: " + podIp);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Unable to extract Pod IP".getBytes());
        }

        // 3️⃣ Build target URL using Pod IP + request path
        String requestUri = request.getRequestURI();
        // Example: /proxy/spark-459e984dc9f842539e24cdbe790ca953/static/bootstrap.min.css
        String path = requestUri.replaceFirst("^/proxy", "");
        String targetUrl = "http://" + podIp + ":4040" + path;

        if (request.getQueryString() != null) {
            targetUrl += "?" + request.getQueryString();
        }
        System.out.println("Forwarding to target: " + targetUrl);

        // 4️⃣ Forward headers
        HttpHeaders headers = new HttpHeaders();
        Collections.list(request.getHeaderNames()).forEach(h -> {
            headers.add(h, request.getHeader(h));
            System.out.println("Header: " + h + " = " + request.getHeader(h));
        });

        HttpEntity<Void> entity = new HttpEntity<>(headers);

        // 5️⃣ Proxy the request
        try {
            ResponseEntity<byte[]> response =
                    restTemplate.exchange(targetUrl, HttpMethod.GET, entity, byte[].class);
            System.out.println("Response status: " + response.getStatusCode());
            return ResponseEntity.status(response.getStatusCode())
                    .headers(response.getHeaders())
                    .body(response.getBody());
        } catch (Exception e) {
            System.out.println("Proxy error: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(("Proxy error: " + e.getMessage()).getBytes());
        }
    }


    @GetMapping("/")
    public String test(){
        return "Service is running fine!!!";
    }
}
