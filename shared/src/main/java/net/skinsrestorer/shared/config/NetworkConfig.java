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
package net.skinsrestorer.shared.config;

import ch.jalu.configme.Comment;
import ch.jalu.configme.SettingsHolder;
import ch.jalu.configme.configurationdata.CommentsConfiguration;
import ch.jalu.configme.properties.Property;

import static ch.jalu.configme.properties.PropertyInitializer.newProperty;

public class NetworkConfig implements SettingsHolder {
    @Comment({
            "Routes SkinsRestorer's outbound HTTPS requests through an HTTP or SOCKS5 proxy.",
            "This is unrelated to BungeeCord/Velocity proxy mode in the 'proxy' section.",
            "When enabled, skin/UUID lookups, service checks and dumps all use this proxy.",
            "bStats reporting is disabled in this build.",
            "Upstream auto-updates are disabled in this build.",
            "Database connections and Minecraft server traffic are not affected."
    })
    public static final Property<Boolean> PROXY_ENABLED = newProperty("network.proxy.enabled", false);
    @Comment({
            "Outbound proxy protocol.",
            "HTTP uses HTTP CONNECT tunneling for HTTPS requests. SOCKS uses SOCKS5.",
            "Most proxy clients (Clash, Mihomo, v2rayN, etc.) expose an HTTP or mixed port.",
            "HTTP is the usual choice when both are available."
    })
    public static final Property<ProxyType> PROXY_TYPE = newProperty(ProxyType.class, "network.proxy.type",
            ProxyType.HTTP);
    @Comment({
            "Proxy hostname or IP address, without a protocol or port.",
            "Examples: 127.0.0.1, proxy.example.com"
    })
    public static final Property<String> PROXY_HOST = newProperty("network.proxy.host", "127.0.0.1");
    @Comment({
            "Proxy port, from 1 to 65535.",
            "Common local ports are 7890 (Clash/Mihomo HTTP or mixed), 10809 (v2rayN HTTP) and 10808 (v2rayN SOCKS)."
    })
    public static final Property<Integer> PROXY_PORT = newProperty("network.proxy.port", 7890);
    @Comment({
            "Optional proxy username. Leave empty when the proxy does not require authentication."
    })
    public static final Property<String> PROXY_USERNAME = newProperty("network.proxy.username", "");
    @Comment({
            "Optional proxy password. Leave empty when the proxy does not require authentication.",
            "The password is stored as plain text in config.yml, just like the database password.",
            "Keep config.yml private."
    })
    public static final Property<String> PROXY_PASSWORD = newProperty("network.proxy.password", "");

    @Override
    public void registerComments(CommentsConfiguration conf) {
        conf.setComment("network",
                "\n",
                "\n###########################",
                "\n# Outbound Network Access #",
                "\n###########################",
                "\n",
                "Controls how SkinsRestorer connects to external HTTPS services."
        );
        conf.setComment("network.proxy",
                "Optional outbound proxy for SkinsRestorer's HTTPS requests."
        );
    }

    public enum ProxyType {
        HTTP,
        SOCKS
    }
}
