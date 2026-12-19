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
package net.skinsrestorer.connections.http;

import ch.jalu.configme.SettingsManager;
import net.skinsrestorer.SettingsHelper;
import net.skinsrestorer.shared.config.NetworkConfig;
import net.skinsrestorer.shared.connections.http.HttpClient;
import net.skinsrestorer.shared.log.SRLogger;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Authenticator;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HttpClientProxyTest {
    private static final String TARGET_URI = "https://example.test/skin.png?size=64";
    private static final String TARGET_HOST = "example.test";

    private SettingsManager settings;
    private HttpClient client;

    @BeforeEach
    void setUp() {
        settings = mock(SettingsManager.class);
        SettingsHelper.returnDefaultsForAllProperties(settings);
        client = new HttpClient(mock(SRLogger.class), settings);
    }

    @AfterEach
    void tearDown() {
        Authenticator.setDefault(null);
    }

    @Test
    void httpProxyReceivesConnectRequestForHttpsTarget() throws Exception {
        try (TestHttpProxy proxy = new TestHttpProxy(null, null)) {
            configureProxy(NetworkConfig.ProxyType.HTTP, "127.0.0.1", proxy.port(), "", "");

            assertThrows(IOException.class, () -> executeGet(TARGET_URI, 3000));

            RequestRecord request = proxy.singleConnectRequest();
            assertEquals("CONNECT " + TARGET_HOST + ":443 HTTP/1.1", request.requestLine());
            assertNull(request.header("proxy-authorization"));
        }
    }

    @Test
    void httpProxyUsesBasicAuthenticationAfterChallenge() throws Exception {
        try (TestHttpProxy proxy = new TestHttpProxy("proxy-user", "proxy-pass")) {
            configureProxy(NetworkConfig.ProxyType.HTTP, "127.0.0.1", proxy.port(), "proxy-user", "proxy-pass");

            assertThrows(IOException.class, () -> executeGet(TARGET_URI, 3000));

            List<RequestRecord> requests = proxy.connectRequests();
            assertFalse(requests.isEmpty());
            assertTrue(requests.stream().anyMatch(request ->
                    ("Basic " + Base64.getEncoder().encodeToString("proxy-user:proxy-pass".getBytes(StandardCharsets.UTF_8)))
                            .equals(request.header("proxy-authorization"))));
            assertTrue(requests.stream().anyMatch(request -> request.header("proxy-authorization") == null));
        }
    }

    @Test
    void socksProxyUsesNoAuthenticationWhenCredentialsAreEmpty() throws Exception {
        try (TestSocks5Proxy proxy = new TestSocks5Proxy(null, null)) {
            configureProxy(NetworkConfig.ProxyType.SOCKS, "127.0.0.1", proxy.port(), "", "");

            assertThrows(IOException.class, () -> executeGet(TARGET_URI, 3000));

            SocksHandshake handshake = proxy.singleHandshake();
            assertEquals(0, handshake.selectedMethod());
            assertNull(handshake.username());
            assertEquals(TARGET_HOST, handshake.targetHost());
            assertEquals(443, handshake.targetPort());
        }
    }

    @Test
    void socksProxySendsCredentialsAndRemoteDnsName() throws Exception {
        try (TestSocks5Proxy proxy = new TestSocks5Proxy("socks-user", "socks-pass")) {
            configureProxy(NetworkConfig.ProxyType.SOCKS, "127.0.0.1", proxy.port(), "socks-user", "socks-pass");

            assertThrows(IOException.class, () -> executeGet(TARGET_URI, 3000));

            SocksHandshake handshake = proxy.singleHandshake();
            assertEquals(2, handshake.selectedMethod());
            assertEquals("socks-user", handshake.username());
            assertEquals("socks-pass", handshake.password());
            assertEquals(TARGET_HOST, handshake.targetHost());
            assertEquals(443, handshake.targetPort());
        }
    }

    @Test
    void httpProxySupportsRawIpv6LiteralHost() throws Exception {
        assumeTrue(supportsIpv6Loopback());
        try (TestHttpProxy proxy = new TestHttpProxy(InetAddress.getByName("::1"), "proxy-user", "proxy-pass")) {
            configureProxy(NetworkConfig.ProxyType.HTTP, "::1", proxy.port(), "proxy-user", "proxy-pass");

            assertThrows(IOException.class, () -> executeGet(TARGET_URI, 3000));

            assertTrue(proxy.connectRequests().stream().anyMatch(request ->
                    ("Basic " + Base64.getEncoder().encodeToString("proxy-user:proxy-pass".getBytes(StandardCharsets.UTF_8)))
                            .equals(request.header("proxy-authorization"))));
        }
    }

    @Test
    void socksProxySupportsBracketedIpv6LiteralHost() throws Exception {
        assumeTrue(supportsIpv6Loopback());
        try (TestSocks5Proxy proxy = new TestSocks5Proxy(InetAddress.getByName("::1"), "socks-user", "socks-pass")) {
            configureProxy(NetworkConfig.ProxyType.SOCKS, "[::1]", proxy.port(), "socks-user", "socks-pass");

            assertThrows(IOException.class, () -> executeGet(TARGET_URI, 3000));

            SocksHandshake handshake = proxy.singleHandshake();
            assertEquals(2, handshake.selectedMethod());
            assertEquals("socks-user", handshake.username());
            assertEquals(TARGET_HOST, handshake.targetHost());
            assertEquals(443, handshake.targetPort());
        }
    }

    @Test
    void unreachableProxyDoesNotFallBackToDirectConnection() throws Exception {
        int closedProxyPort;
        try (ServerSocket serverSocket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedProxyPort = serverSocket.getLocalPort();
        }

        try (ConnectionTrap trap = new ConnectionTrap()) {
            configureProxy(NetworkConfig.ProxyType.HTTP, "127.0.0.1", closedProxyPort, "", "");

            assertThrows(IOException.class, () -> executeGet("https://127.0.0.1:" + trap.port() + "/skin", 1500));
            Thread.sleep(150);

            assertEquals(0, trap.connectionCount());
        }
    }

    @Test
    void invalidProxyConfigurationFailsBeforeAnyConnection() throws Exception {
        try (ConnectionTrap trap = new ConnectionTrap()) {
            configureProxy(NetworkConfig.ProxyType.HTTP, "", 7890, "", "");

            IOException exception = assertThrows(IOException.class,
                    () -> executeGet("https://127.0.0.1:" + trap.port() + "/skin", 1500));

            assertTrue(exception.getMessage().contains("Invalid outbound proxy configuration"));
            Thread.sleep(150);
            assertEquals(0, trap.connectionCount());
        }
    }

    private void executeGet(String uri, int timeout) throws IOException {
        client.execute(URI.create(uri), null, HttpClient.HttpType.JSON, "SkinsRestorer-Test/1.0",
                HttpClient.HttpMethod.GET, Collections.emptyMap(), timeout);
    }

    private void configureProxy(NetworkConfig.ProxyType type, String host, int port, String username, String password) {
        when(settings.getProperty(NetworkConfig.PROXY_ENABLED)).thenReturn(true);
        when(settings.getProperty(NetworkConfig.PROXY_TYPE)).thenReturn(type);
        when(settings.getProperty(NetworkConfig.PROXY_HOST)).thenReturn(host);
        when(settings.getProperty(NetworkConfig.PROXY_PORT)).thenReturn(port);
        when(settings.getProperty(NetworkConfig.PROXY_USERNAME)).thenReturn(username);
        when(settings.getProperty(NetworkConfig.PROXY_PASSWORD)).thenReturn(password);
    }

    private static boolean supportsIpv6Loopback() {
        try (ServerSocket ignored = new ServerSocket(0, 1, InetAddress.getByName("::1"))) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private record RequestRecord(String requestLine, Map<String, String> headers) {
        @Nullable
        String header(String name) {
            return headers.get(name.toLowerCase(Locale.ROOT));
        }
    }

    private record SocksHandshake(int selectedMethod, @Nullable String username, @Nullable String password,
                                  String targetHost, int targetPort) {
    }

    private static final class TestHttpProxy implements AutoCloseable {
        private final ServerSocket serverSocket;
        private final Thread thread;
        private final @Nullable String expectedAuthorization;
        private final List<RequestRecord> requests = new CopyOnWriteArrayList<>();

        TestHttpProxy(@Nullable String username, @Nullable String password) throws IOException {
            this(InetAddress.getLoopbackAddress(), username, password);
        }

        TestHttpProxy(InetAddress bindAddress, @Nullable String username, @Nullable String password) throws IOException {
            serverSocket = new ServerSocket(0, 50, bindAddress);
            serverSocket.setSoTimeout(500);
            expectedAuthorization = username == null ? null
                    : "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
            thread = new Thread(this::run, "test-http-proxy");
            thread.setDaemon(true);
            thread.start();
        }

        int port() {
            return serverSocket.getLocalPort();
        }

        List<RequestRecord> connectRequests() {
            return requests.stream().filter(request -> request.requestLine().startsWith("CONNECT ")).toList();
        }

        RequestRecord singleConnectRequest() {
            List<RequestRecord> connects = connectRequests();
            assertEquals(1, connects.size());
            return connects.getFirst();
        }

        private void run() {
            while (!serverSocket.isClosed()) {
                try (Socket socket = serverSocket.accept()) {
                    socket.setSoTimeout(3000);
                    RequestRecord request = readRequest(socket.getInputStream());
                    if (request == null) {
                        continue;
                    }
                    requests.add(request);

                    OutputStream output = socket.getOutputStream();
                    if (expectedAuthorization != null && !expectedAuthorization.equals(request.header("proxy-authorization"))) {
                        output.write(("HTTP/1.1 407 Proxy Authentication Required\r\n"
                                + "Proxy-Authenticate: Basic realm=\"skinsrestorer-test\"\r\n"
                                + "Content-Length: 0\r\n"
                                + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    } else {
                        output.write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                    }
                    output.flush();
                } catch (SocketTimeoutException ignored) {
                    // Check whether the server was closed and accept another connection.
                } catch (IOException e) {
                    if (serverSocket.isClosed()) {
                        return;
                    }
                }
            }
        }

        private @Nullable RequestRecord readRequest(InputStream input) throws IOException {
            ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
            int state = 0;
            int value;
            while ((value = input.read()) != -1) {
                headerBytes.write(value);
                if ((state == 0 || state == 2) && value == '\r') {
                    state++;
                } else if ((state == 1 || state == 3) && value == '\n') {
                    state++;
                } else {
                    state = value == '\r' ? 1 : 0;
                }
                if (state == 4) {
                    break;
                }
            }
            if (headerBytes.size() == 0) {
                return null;
            }

            String[] lines = new String(headerBytes.toByteArray(), StandardCharsets.US_ASCII).split("\r\n");
            Map<String, String> headers = new LinkedHashMap<>();
            for (int i = 1; i < lines.length; i++) {
                int separator = lines[i].indexOf(':');
                if (separator > 0) {
                    headers.put(lines[i].substring(0, separator).trim().toLowerCase(Locale.ROOT),
                            lines[i].substring(separator + 1).trim());
                }
            }
            return new RequestRecord(lines[0], headers);
        }

        @Override
        public void close() throws IOException, InterruptedException {
            serverSocket.close();
            thread.join(2000);
        }
    }

    private static final class TestSocks5Proxy implements AutoCloseable {
        private final ServerSocket serverSocket;
        private final Thread thread;
        private final @Nullable String expectedUsername;
        private final @Nullable String expectedPassword;
        private final List<SocksHandshake> handshakes = new CopyOnWriteArrayList<>();

        TestSocks5Proxy(@Nullable String username, @Nullable String password) throws IOException {
            this(InetAddress.getLoopbackAddress(), username, password);
        }

        TestSocks5Proxy(InetAddress bindAddress, @Nullable String username, @Nullable String password) throws IOException {
            expectedUsername = username;
            expectedPassword = password;
            serverSocket = new ServerSocket(0, 50, bindAddress);
            serverSocket.setSoTimeout(500);
            thread = new Thread(this::run, "test-socks5-proxy");
            thread.setDaemon(true);
            thread.start();
        }

        int port() {
            return serverSocket.getLocalPort();
        }

        SocksHandshake singleHandshake() {
            assertEquals(1, handshakes.size());
            return handshakes.getFirst();
        }

        private void run() {
            while (!serverSocket.isClosed()) {
                try (Socket socket = serverSocket.accept()) {
                    socket.setSoTimeout(3000);
                    handle(socket);
                } catch (SocketTimeoutException ignored) {
                    // Check whether the server was closed and accept another connection.
                } catch (EOFException ignored) {
                    // The client closed the connection during the TLS handshake.
                } catch (IOException e) {
                    if (serverSocket.isClosed()) {
                        return;
                    }
                }
            }
        }

        private void handle(Socket socket) throws IOException {
            DataInputStream input = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            OutputStream output = socket.getOutputStream();

            if (input.readUnsignedByte() != 5) {
                return;
            }
            byte[] methods = input.readNBytes(input.readUnsignedByte());
            boolean supportsUserPassword = false;
            for (byte method : methods) {
                if (method == 2) {
                    supportsUserPassword = true;
                }
            }

            boolean useAuthentication = expectedUsername != null;
            if (useAuthentication && !supportsUserPassword) {
                output.write(new byte[]{5, (byte) 0xff});
                output.flush();
                return;
            }
            int selectedMethod = useAuthentication ? 2 : 0;
            output.write(new byte[]{5, (byte) selectedMethod});
            output.flush();

            String username = null;
            String password = null;
            if (useAuthentication) {
                int authVersion = input.readUnsignedByte();
                username = new String(input.readNBytes(input.readUnsignedByte()), StandardCharsets.UTF_8);
                password = new String(input.readNBytes(input.readUnsignedByte()), StandardCharsets.UTF_8);
                boolean success = authVersion == 1 && expectedUsername.equals(username) && expectedPassword.equals(password);
                output.write(new byte[]{1, (byte) (success ? 0 : 1)});
                output.flush();
                if (!success) {
                    handshakes.add(new SocksHandshake(selectedMethod, username, password, "", 0));
                    return;
                }
            }

            int requestVersion = input.readUnsignedByte();
            int command = input.readUnsignedByte();
            input.readUnsignedByte(); // reserved
            int addressType = input.readUnsignedByte();
            String targetHost = switch (addressType) {
                case 1 -> InetAddress.getByAddress(input.readNBytes(4)).getHostAddress();
                case 3 -> new String(input.readNBytes(input.readUnsignedByte()), StandardCharsets.US_ASCII);
                case 4 -> InetAddress.getByAddress(input.readNBytes(16)).getHostAddress();
                default -> "";
            };
            int targetPort = input.readUnsignedShort();
            handshakes.add(new SocksHandshake(selectedMethod, username, password, targetHost, targetPort));

            boolean success = requestVersion == 5 && command == 1;
            output.write(new byte[]{5, (byte) (success ? 0 : 7), 0, 1, 0, 0, 0, 0, 0, 0});
            output.flush();
        }

        @Override
        public void close() throws IOException, InterruptedException {
            serverSocket.close();
            thread.join(2000);
        }
    }

    private static final class ConnectionTrap implements AutoCloseable {
        private final ServerSocket serverSocket;
        private final Thread thread;
        private final AtomicInteger connections = new AtomicInteger();

        ConnectionTrap() throws IOException {
            serverSocket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
            serverSocket.setSoTimeout(500);
            thread = new Thread(this::run, "test-connection-trap");
            thread.setDaemon(true);
            thread.start();
        }

        int port() {
            return serverSocket.getLocalPort();
        }

        int connectionCount() {
            return connections.get();
        }

        private void run() {
            while (!serverSocket.isClosed()) {
                try (Socket ignored = serverSocket.accept()) {
                    connections.incrementAndGet();
                } catch (SocketTimeoutException ignored) {
                    // Keep waiting for an unexpected direct connection.
                } catch (IOException e) {
                    if (serverSocket.isClosed()) {
                        return;
                    }
                }
            }
        }

        @Override
        public void close() throws IOException, InterruptedException {
            serverSocket.close();
            thread.join(2000);
        }
    }
}
