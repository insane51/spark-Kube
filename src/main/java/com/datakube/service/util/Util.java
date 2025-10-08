package com.datakube.service.util;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Util {

    public static final String SPARK_UI_JOBS_PAGE = "test";

    private static final String PROXY_PLACEHOLDER = "replacement";

    // Map containing key-value pairs for rewriting static HTML links.
    // KEY: The path exactly as it appears in the un-proxied HTML.
    // VALUE: The template for the path with the dynamic proxy placeholder injected.
//    private static final Map<String, String> rewriterMap = createRewriterMap();

//    private static Map<String, String> createRewriterMap() {
//        Map<String, String> map = new HashMap<>();
//
//        // 1. Static Assets (CSS/JS files linked in the <head>)
//        // These links usually start with /static/
//        //map.put("href=\"/", "href=\"" + PROXY_PLACEHOLDER + "/");
//        map.put("href=\"/static/", "href=\"" + PROXY_PLACEHOLDER + "/static/");
//        map.put("src=\"/static/", "src=\"" + PROXY_PLACEHOLDER + "/static/");
//        map.put("href=\"/static/spark-logo-77x50px-hd.png\"", "href=\"" + PROXY_PLACEHOLDER + "/static/spark-logo-77x50px-hd.png\"");
//
//        // 2. Navigation Bar Links
//        // Home link (usually just '/')
//        map.put("href=\"/\"", "href=\"" + PROXY_PLACEHOLDER + "/\"");
//
//        // Main tabs in the navbar
//        map.put("href=\"/jobs/\"", "href=\"" + PROXY_PLACEHOLDER + "/jobs/\"");
//        map.put("href=\"/stages/\"", "href=\"" + PROXY_PLACEHOLDER + "/stages/\"");
//        map.put("href=\"/storage/\"", "href=\"" + PROXY_PLACEHOLDER + "/storage/\"");
//        map.put("href=\"/environment/\"", "href=\"" + PROXY_PLACEHOLDER + "/environment/\"");
//        map.put("href=\"/executors/\"", "href=\"" + PROXY_PLACEHOLDER + "/executors/\"");
//        map.put("href=\"/SQL/\"", "href=\"" + PROXY_PLACEHOLDER + "/SQL/\"");
//        map.put("src=\"/SQL/", "src=\"" + PROXY_PLACEHOLDER + "/SQL/");
//
//        // 3. JavaScript Base Path Configuration (CRITICAL for dynamic links)
//        // This is necessary for Spark's internal JS to correctly construct URLs.
//        map.put("setUIRoot('')", "setUIRoot('" + PROXY_PLACEHOLDER + "')");
//        map.put("setAppBasePath('')", "setAppBasePath('" + PROXY_PLACEHOLDER + "')");
//
//        // The map is frozen for thread safety and to ensure its contents are immutable
//        return Collections.unmodifiableMap(map);
//    }
//
//    /**
//     * Rewrites URLs in the HTML content using a static map of known replacements.
//     *
//     * @param originalHtml The raw HTML content from the Spark UI.
//     * @param proxyPrefix The dynamic proxy path, e.g., "/spark/application_12345".
//     * @return The rewritten HTML string.
//     */
//    public static String rewriteInternalUrls(String originalHtml, String proxyPrefix) {
//        if (originalHtml == null || proxyPrefix == null || proxyPrefix.isEmpty()) {
//            return originalHtml;
//        }
//
//        String rewrittenHtml = originalHtml;
//
//        // Ensure the proxyPrefix does NOT have a trailing slash,
//        // as the map values handle the trailing slash.
//        String cleanProxyPrefix = proxyPrefix.endsWith("/")
//                ? proxyPrefix.substring(0, proxyPrefix.length() - 1)
//                : proxyPrefix;
//
//        // Iterate over the static map and perform replacements
//        for (Map.Entry<String, String> entry : rewriterMap.entrySet()) {
//            String originalLink = entry.getKey();
//            String linkTemplate = entry.getValue();
//
//            // 1. Customize the replacement value with the actual proxy prefix
//            String customizedReplacement = linkTemplate.replace(PROXY_PLACEHOLDER, cleanProxyPrefix);
//
//            // 2. Perform the string replacement
//            // Note: String.replace() handles all occurrences.
//            rewrittenHtml = rewrittenHtml.replace(originalLink, customizedReplacement);
//        }
//
//        return rewrittenHtml;
//    }




    private static final Pattern INTERNAL_URL_PATTERN = Pattern.compile(
            "(?i)(href|src|action|form|link)\\s*=\\s*\"/(?!spark/)([^\"]*)\""
    );

    /**
     * Rewrites all internal URLs in the HTML to include the Spark proxy prefix.
     *
     * Example:
     * <a href="/jobs/"> -> <a href="/spark/<applicationId>/jobs/">
     *
     * @param html         Original HTML content
     * @param proxyPrefix  Proxy prefix, e.g. "/spark/10.244.0.206"
     * @return Updated HTML with rewritten URLs
     */
    public static String rewriteInternalUrls(String html, String proxyPrefix) {
        if (html == null || html.isEmpty()) {
            return html;
        }

        Matcher matcher = INTERNAL_URL_PATTERN.matcher(html);
        StringBuffer sb = new StringBuffer();

        while (matcher.find()) {
            String attribute = matcher.group(1);
            String path = matcher.group(2);

            String rewritten = attribute + "=\"" + proxyPrefix + "/" + path + "\"";
            matcher.appendReplacement(sb, Matcher.quoteReplacement(rewritten));
        }

        matcher.appendTail(sb);
        return sb.toString();
    }
}
