/*
 * SkinsRestorer
 * Copyright (C) 2026  SkinsRestorer Team
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package net.skinsrestorer.shared.connections.http;

import ch.jalu.configme.SettingsManager;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.skinsrestorer.shared.config.AdvancedConfig;
import net.skinsrestorer.shared.config.NetworkConfig;
import net.skinsrestorer.shared.log.SRLogger;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.auth.AuthScope;
import org.apache.hc.client5.http.auth.UsernamePasswordCredentials;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.impl.routing.DefaultProxyRoutePlanner;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.io.SocketConfig;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;
import org.apache.hc.core5.util.Timeout;

import javax.inject.Inject;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RequiredArgsConstructor(onConstructor_ = @Inject)
public class HttpClient {
    private static final DnsResolver SOCKS_REMOTE_DNS_RESOLVER = new DnsResolver() {
        @Override
        public InetAddress[] resolve(String host) {
            return null;
        }

        @Override
        public String resolveCanonicalHostname(String host) {
            return host;
        }

        @Override
        public List<InetSocketAddress> resolve(String host, int port) {
            return Collections.singletonList(InetSocketAddress.createUnresolved(host, port));
        }
    };

    private final SRLogger logger;
    private final SettingsManager settings;

    public HttpResponse execute(URI uri, RequestBody requestBody, HttpType accepts,
                                String userAgent, HttpMethod method,
                                Map<String, String> headers, int timeout) throws IOException {
        RawResponse response = executeRaw(uri, requestBody, accepts, userAgent, method, headers, timeout);
        return new HttpResponse(response.statusCode(), new String(response.body(), StandardCharsets.UTF_8),
                response.headers());
    }

    public BinaryResponse download(URI uri, String userAgent, int timeout) throws IOException {
        RawResponse response = executeRaw(uri, null, null, userAgent, HttpMethod.GET, Collections.emptyMap(), timeout);
        return new BinaryResponse(response.statusCode(), response.body());
    }

    private RawResponse executeRaw(URI uri, RequestBody requestBody, HttpType accepts,
                                   String userAgent, HttpMethod method,
                                   Map<String, String> headers, int timeout) throws IOException {
        if (settings.getProperty(AdvancedConfig.NO_CONNECTIONS)) {
            throw new IOException("Connections are disabled.");
        }

        URL url = uri.toURL();

        // Ensure we're never sending a request to a non-HTTPS URL.
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new IOException("Only HTTPS is supported.");
        }

        NetworkProxyOptions proxy;
        try {
            proxy = NetworkProxyOptions.load(settings).orElse(null);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid outbound proxy configuration: " + e.getMessage(), e);
        }

        long start = System.currentTimeMillis();
        String proxyDescription = proxy == null ? ""
                : " via %s proxy %s".formatted(proxy.type(), proxy.displayAddress());
        logger.debug("Sending %s request to %s with body: %s%s".formatted(method, url, requestBody, proxyDescription));

        if (proxy != null) {
            SocksProxyAuthenticator.install(proxy);
        }

        try (CloseableHttpClient client = createHttpClient(proxy, timeout)) {
            ClassicRequestBuilder requestBuilder = ClassicRequestBuilder.create(method.name()).setUri(uri);
            if (accepts != null) {
                requestBuilder.setHeader(HttpHeaders.ACCEPT, accepts.getContentType());
            }
            requestBuilder.setHeader(HttpHeaders.USER_AGENT, userAgent);
            for (Map.Entry<String, String> header : headers.entrySet()) {
                requestBuilder.setHeader(header.getKey(), header.getValue());
            }
            if (requestBody != null) {
                requestBuilder.setEntity(new ByteArrayEntity(
                        requestBody.body().getBytes(StandardCharsets.UTF_8),
                        ContentType.create(requestBody.type().getContentType())
                ));
            }

            ClassicHttpRequest request = requestBuilder.build();
            try (CloseableHttpResponse response = client.execute(request)) {
                int statusCode = response.getCode();
                Map<String, List<String>> responseHeaders = new LinkedHashMap<>();
                for (Header header : response.getHeaders()) {
                    responseHeaders.computeIfAbsent(header.getName(), ignored -> new ArrayList<>())
                            .add(header.getValue());
                }

                HttpEntity entity = response.getEntity();
                byte[] body = entity == null ? new byte[0] : EntityUtils.toByteArray(entity);

                if (accepts != null) {
                    logger.debug("Response body: %s".formatted(new String(body, StandardCharsets.UTF_8)
                            .replace("\n", "")
                            .replace("\r", "")));
                } else {
                    logger.debug("Response body: %d bytes".formatted(body.length));
                }
                logger.debug("Response code: %d".formatted(statusCode));
                logger.debug("Request took %dms.".formatted(System.currentTimeMillis() - start));

                return new RawResponse(statusCode, body, responseHeaders);
            }
        }
    }

    private CloseableHttpClient createHttpClient(NetworkProxyOptions proxy, int timeout) {
        Timeout timeoutValue = Timeout.ofMilliseconds(timeout);
        ConnectionConfig connectionConfig = ConnectionConfig.custom()
                .setConnectTimeout(timeoutValue)
                .setSocketTimeout(timeoutValue)
                .build();
        PoolingHttpClientConnectionManagerBuilder connectionManagerBuilder = PoolingHttpClientConnectionManagerBuilder
                .create()
                .setDefaultConnectionConfig(connectionConfig);

        if (proxy != null && proxy.type() == NetworkConfig.ProxyType.SOCKS) {
            connectionManagerBuilder
                    .setDefaultSocketConfig(SocketConfig.custom()
                            .setSocksProxyAddress(InetSocketAddress.createUnresolved(proxy.host(), proxy.port()))
                            .setSoTimeout(timeoutValue)
                            .build())
                    .setDnsResolver(SOCKS_REMOTE_DNS_RESOLVER);
        }

        PoolingHttpClientConnectionManager connectionManager = connectionManagerBuilder.build();
        HttpClientBuilder builder = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setConnectionRequestTimeout(timeoutValue)
                        .setResponseTimeout(timeoutValue)
                        .build())
                .disableCookieManagement()
                .disableAutomaticRetries()
                .disableContentCompression();

        if (proxy != null && proxy.type() == NetworkConfig.ProxyType.HTTP) {
            HttpHost httpProxy = new HttpHost("http", proxy.host(), proxy.port());
            builder.setRoutePlanner(new DefaultProxyRoutePlanner(httpProxy));
            if (proxy.hasCredentials()) {
                BasicCredentialsProvider credentialsProvider = new BasicCredentialsProvider();
                credentialsProvider.setCredentials(
                        new AuthScope(httpProxy),
                        new UsernamePasswordCredentials(proxy.username(), proxy.password().toCharArray())
                );
                builder.setDefaultCredentialsProvider(credentialsProvider);
            }
        }

        return builder.build();
    }

    public enum HttpMethod {
        GET,
        POST,
        PUT,
        DELETE
    }

    @Getter
    @RequiredArgsConstructor
    public enum HttpType {
        JSON("application/json");

        private final String contentType;
    }

    public record RequestBody(String body, HttpType type) {
    }

    public record BinaryResponse(int statusCode, byte[] body) {
    }

    private record RawResponse(int statusCode, byte[] body, Map<String, List<String>> headers) {
    }
}
