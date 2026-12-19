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
package net.skinsrestorer;

import ch.jalu.configme.SettingsManager;
import ch.jalu.injector.Injector;
import net.skinsrestorer.shared.config.APIConfig;
import net.skinsrestorer.shared.config.AdvancedConfig;
import net.skinsrestorer.shared.config.NetworkConfig;
import net.skinsrestorer.shared.connections.ServiceCheckerService;
import net.skinsrestorer.shared.plugin.SRPlatformAdapter;
import net.skinsrestorer.shared.plugin.SRPlugin;
import net.skinsrestorer.shared.subjects.messages.SkinsRestorerLocale;
import net.skinsrestorer.shared.utils.MetricsCounter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, SRExtension.class})
class ServicesTest {
    @Mock
    private SRPlatformAdapter srPlatformAdapter;
    @Mock
    private SettingsManager settings;
    @Mock
    private SkinsRestorerLocale skinsRestorerLocale;

    @Test
    void services(Injector injector) {
        doAnswer((Answer<Void>) invocation -> {
            Runnable runnable = invocation.getArgument(0);
            long delay = invocation.getArgument(1);
            TimeUnit unit = invocation.getArgument(2);

            unit.sleep(delay);
            runnable.run();

            return null; // must return null because method returns void
        }).when(srPlatformAdapter).runAsyncDelayed(any(), anyLong(), any());

        injector.register(SkinsRestorerLocale.class, skinsRestorerLocale);
        injector.register(SRPlatformAdapter.class, srPlatformAdapter);

        when(settings.getProperty(APIConfig.MOJANG_BATCH_WINDOW_SECONDS)).thenReturn(1);
        when(settings.getProperty(AdvancedConfig.NO_CONNECTIONS)).thenReturn(false);
        when(settings.getProperty(APIConfig.ELYBY_ENABLED)).thenReturn(false);
        when(settings.getProperty(NetworkConfig.PROXY_ENABLED)).thenReturn(false);

        injector.register(SettingsManager.class, settings);

        new SRPlugin(injector, null);

        injector.getSingleton(MetricsCounter.class);
        ServiceCheckerService.ServiceCheckResponse serviceChecker = injector.getSingleton(ServiceCheckerService.class).checkServices();

        serviceChecker.getResults().forEach(System.out::println);

        assertFalse(serviceChecker.getResults().isEmpty());

        // TODO: Mock api endpoints
        /*
        assertEquals(3, serviceChecker.getWorkingUUID());
        assertEquals(3, serviceChecker.getWorkingProfile());

        assertEquals(2, metricsCounter.collect(MetricsCounter.Service.ECLIPSE_UUID));
        assertEquals(2, metricsCounter.collect(MetricsCounter.Service.ECLIPSE_PROFILE));
        assertEquals(2, metricsCounter.collect(MetricsCounter.Service.MOJANG));
         */
    }
}
