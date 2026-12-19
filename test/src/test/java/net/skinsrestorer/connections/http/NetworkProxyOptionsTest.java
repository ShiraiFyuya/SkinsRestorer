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
import net.skinsrestorer.shared.config.NetworkConfig;
import net.skinsrestorer.shared.connections.http.NetworkProxyOptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NetworkProxyOptionsTest {
    @Mock
    private SettingsManager settings;

    @Test
    void disabledProxyIgnoresOtherValues() {
        when(settings.getProperty(NetworkConfig.PROXY_ENABLED)).thenReturn(false);

        assertTrue(NetworkProxyOptions.load(settings).isEmpty());
    }

    @Test
    void loadsHttpProxyWithoutCredentials() {
        configure(true, NetworkConfig.ProxyType.HTTP, "proxy.example.com", 7890, "", "");

        NetworkProxyOptions proxy = NetworkProxyOptions.load(settings).orElseThrow();

        assertEquals(NetworkConfig.ProxyType.HTTP, proxy.type());
        assertEquals("proxy.example.com", proxy.host());
        assertEquals(7890, proxy.port());
        assertEquals("proxy.example.com:7890", proxy.displayAddress());
        assertFalse(proxy.hasCredentials());
    }

    @Test
    void loadsSocksProxyWithCredentials() {
        configure(true, NetworkConfig.ProxyType.SOCKS, "127.0.0.1", 1080, "alice", "secret");

        NetworkProxyOptions proxy = NetworkProxyOptions.load(settings).orElseThrow();

        assertEquals(NetworkConfig.ProxyType.SOCKS, proxy.type());
        assertEquals("alice", proxy.username());
        assertEquals("secret", proxy.password());
        assertTrue(proxy.hasCredentials());
    }

    @Test
    void stripsBracketsFromIpv6Host() {
        configure(true, NetworkConfig.ProxyType.HTTP, " [::1] ", 7890, "", "");

        NetworkProxyOptions proxy = NetworkProxyOptions.load(settings).orElseThrow();

        assertEquals("::1", proxy.host());
        assertEquals("[::1]:7890", proxy.displayAddress());
    }

    @Test
    void rejectsBlankHost() {
        configure(true, NetworkConfig.ProxyType.HTTP, " ", 7890, "", "");

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> NetworkProxyOptions.load(settings));
        assertTrue(exception.getMessage().contains("host"));
    }

    @Test
    void rejectsHostWithScheme() {
        configure(true, NetworkConfig.ProxyType.HTTP, "http://127.0.0.1", 7890, "", "");

        assertThrows(IllegalArgumentException.class, () -> NetworkProxyOptions.load(settings));
    }

    @Test
    void rejectsPortOutOfRange() {
        configure(true, NetworkConfig.ProxyType.HTTP, "127.0.0.1", 70000, "", "");

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> NetworkProxyOptions.load(settings));
        assertTrue(exception.getMessage().contains("port"));
    }

    @Test
    void rejectsPortIncludedInHost() {
        configure(true, NetworkConfig.ProxyType.HTTP, "127.0.0.1:7890", 7890, "", "");

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> NetworkProxyOptions.load(settings));
        assertTrue(exception.getMessage().contains("network.proxy.port"));
    }

    @Test
    void rejectsSocksCredentialsWithoutUsername() {
        configure(true, NetworkConfig.ProxyType.SOCKS, "127.0.0.1", 1080, "", "secret");

        assertThrows(IllegalArgumentException.class, () -> NetworkProxyOptions.load(settings));
    }

    @Test
    void toStringDoesNotLeakCredentials() {
        configure(true, NetworkConfig.ProxyType.HTTP, "127.0.0.1", 7890, "alice", "very-secret");

        String text = NetworkProxyOptions.load(settings).orElseThrow().toString();

        assertFalse(text.contains("alice"));
        assertFalse(text.contains("very-secret"));
    }

    @Test
    void returnsEmptyOptionalOnlyWhenDisabled() {
        configure(true, NetworkConfig.ProxyType.HTTP, "127.0.0.1", 7890, "", "");

        Optional<NetworkProxyOptions> proxy = NetworkProxyOptions.load(settings);

        assertTrue(proxy.isPresent());
    }

    private void configure(boolean enabled, NetworkConfig.ProxyType type, String host, int port,
                           String username, String password) {
        when(settings.getProperty(NetworkConfig.PROXY_ENABLED)).thenReturn(enabled);
        if (enabled) {
            when(settings.getProperty(NetworkConfig.PROXY_TYPE)).thenReturn(type);
            when(settings.getProperty(NetworkConfig.PROXY_HOST)).thenReturn(host);
            when(settings.getProperty(NetworkConfig.PROXY_PORT)).thenReturn(port);
            when(settings.getProperty(NetworkConfig.PROXY_USERNAME)).thenReturn(username);
            when(settings.getProperty(NetworkConfig.PROXY_PASSWORD)).thenReturn(password);
        }
    }
}
