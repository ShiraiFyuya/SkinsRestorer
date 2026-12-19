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

import net.skinsrestorer.shared.config.NetworkConfig;

import java.net.Authenticator;
import java.net.PasswordAuthentication;

/**
 * Supplies optional SOCKS5 username/password credentials to the JDK SOCKS client.
 * The JDK SOCKS implementation only reads credentials from the JVM-wide default authenticator.
 */
final class SocksProxyAuthenticator extends Authenticator {
    private final NetworkProxyOptions proxy;

    private SocksProxyAuthenticator(NetworkProxyOptions proxy) {
        this.proxy = proxy;
    }

    static void install(NetworkProxyOptions proxy) {
        if (proxy.type() == NetworkConfig.ProxyType.SOCKS && proxy.hasCredentials()) {
            Authenticator.setDefault(new SocksProxyAuthenticator(proxy));
        }
    }

    @Override
    protected PasswordAuthentication getPasswordAuthentication() {
        if (getRequestorType() != RequestorType.SERVER
                || !"SOCKS5".equalsIgnoreCase(getRequestingProtocol())
                || getRequestingPort() != proxy.port()
                || !proxy.host().equalsIgnoreCase(getRequestingHost())) {
            return null;
        }

        return new PasswordAuthentication(proxy.username(), proxy.password().toCharArray());
    }
}
