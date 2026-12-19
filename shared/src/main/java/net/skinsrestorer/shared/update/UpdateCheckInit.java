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
package net.skinsrestorer.shared.update;

import lombok.RequiredArgsConstructor;
import net.skinsrestorer.shared.log.SRLogger;

import javax.inject.Inject;
import java.util.Optional;

@RequiredArgsConstructor(onConstructor_ = @Inject)
public class UpdateCheckInit {
    private final SRLogger logger;

    public Optional<UpdateDownloader> getDownloader() {
        // Upstream releases do not include this fork's outbound proxy support.
        return Optional.empty();
    }

    public void run(InitCause cause) {
        logger.info("Upstream auto-updates are disabled in this proxy-enabled build. "
                + "Update manually with a newer proxy-enabled JAR.");
    }

    public enum InitCause {
        STARTUP,
        ERROR;

        public UpdateCause toUpdateCause() {
            return this == STARTUP ? UpdateCause.STARTUP : UpdateCause.ERROR;
        }
    }
}
