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
import net.skinsrestorer.shared.config.NetworkConfig;

import java.net.URI;
import java.util.Objects;
import java.util.Optional;

/**
 * Validated outbound proxy settings loaded from {@link NetworkConfig}.
 */
public record NetworkProxyOptions(NetworkConfig.ProxyType type, String host, int port, String username,
                                  String password) {
    public static Optional<NetworkProxyOptions> load(SettingsManager settings) {
        if (!settings.getProperty(NetworkConfig.PROXY_ENABLED)) {
            return Optional.empty();
        }

        NetworkConfig.ProxyType type = settings.getProperty(NetworkConfig.PROXY_TYPE);
        if (type == null) {
            throw new IllegalArgumentException("network.proxy.type must be HTTP or SOCKS");
        }

        String host = Objects.requireNonNullElse(settings.getProperty(NetworkConfig.PROXY_HOST), "").trim();
        boolean bracketed = host.startsWith("[") && host.endsWith("]");
        if (bracketed) {
            host = host.substring(1, host.length() - 1);
        }
        if (host.isEmpty()) {
            throw new IllegalArgumentException("network.proxy.host must not be empty");
        }
        if (host.chars().anyMatch(Character::isWhitespace)
                || host.indexOf('/') >= 0
                || host.indexOf('?') >= 0
                || host.indexOf('#') >= 0
                || host.indexOf('@') >= 0
                || host.contains("://")) {
            throw new IllegalArgumentException(
                    "network.proxy.host must be a hostname or IP address without a protocol, path or port");
        }
        if (bracketed && !isIpv6Literal(host)) {
            throw new IllegalArgumentException("network.proxy.host contains an invalid bracketed IPv6 address");
        }
        if (!bracketed && host.indexOf(':') >= 0 && !isIpv6Literal(host)) {
            throw new IllegalArgumentException(
                    "network.proxy.host must not include a port; put the port in network.proxy.port");
        }

        Integer configuredPort = settings.getProperty(NetworkConfig.PROXY_PORT);
        int port = Objects.requireNonNullElse(configuredPort, 0);
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("network.proxy.port must be between 1 and 65535");
        }

        String username = Objects.requireNonNullElse(settings.getProperty(NetworkConfig.PROXY_USERNAME), "");
        String password = Objects.requireNonNullElse(settings.getProperty(NetworkConfig.PROXY_PASSWORD), "");
        if (type == NetworkConfig.ProxyType.SOCKS && (!username.isEmpty() || !password.isEmpty())) {
            if (username.isEmpty()) {
                throw new IllegalArgumentException("network.proxy.username must not be empty for SOCKS authentication");
            }
            if (username.length() > 255 || password.length() > 255) {
                throw new IllegalArgumentException("SOCKS proxy username and password must be at most 255 characters");
            }
        }
        return Optional.of(new NetworkProxyOptions(type, host, port, username, password));
    }

    public boolean hasCredentials() {
        return !username.isEmpty() || !password.isEmpty();
    }

    public String displayAddress() {
        return host.indexOf(':') >= 0 ? "[" + host + "]:" + port : host + ":" + port;
    }

    @Override
    public String toString() {
        return "NetworkProxyOptions[type=%s, host=%s, port=%d, username=%s, password=%s]".formatted(
                type, host, port, username.isEmpty() ? "<empty>" : "<redacted>",
                password.isEmpty() ? "<empty>" : "<redacted>");
    }

    private static boolean isIpv6Literal(String host) {
        try {
            return URI.create("http://[" + host + "]/").getHost() != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
