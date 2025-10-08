package com.datakube.service.util;

import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class Util {

    private static final Pattern INTERNAL_URL_PATTERN = Pattern.compile(
            "(?i)(href|src|action|form|link)\\s*=\\s*\"/(?!spark/)([^\"]*)\""
    );

    /**
     * Rewrites all internal URLs in the HTML to include the Spark proxy prefix.
     * <p>
     * Example:
     * <a href="/jobs/"> -> <a href="/spark/<applicationId>/jobs/">
     *
     * @param html        Original HTML content
     * @param proxyPrefix Proxy prefix, e.g. "/spark/10.244.0.206"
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

    public static String rewriteSparkUIRootPaths(String html, String proxyPrefix) {
        if (html == null || html.isEmpty()) {
            return html;
        }

        String updated = html;

        // Rewrite Spark UI base path initializations
        updated = updated
                .replaceAll("setUIRoot\\(['\"]['\"]\\)", "setUIRoot('" + proxyPrefix + "')")
                .replaceAll("setAppBasePath\\(['\"]['\"]\\)", "setAppBasePath('" + proxyPrefix + "')");

        // Optional logging for debugging
        int originalLength = html.length();
        int newLength = updated.length();
        int diff = originalLength - newLength;

        LoggerFactory.getLogger(Util.class).info(
                "Rewrote Spark UI base paths: before={} bytes, after={} bytes, diff={}",
                originalLength, newLength, diff
        );

        return updated;
    }
}
