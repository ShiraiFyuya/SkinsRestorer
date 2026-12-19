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
package net.skinsrestorer.bukkit.update;

import lombok.RequiredArgsConstructor;
import net.skinsrestorer.bukkit.utils.PluginJarProvider;
import net.skinsrestorer.shared.connections.http.HttpClient;
import net.skinsrestorer.shared.exception.UpdateException;
import net.skinsrestorer.shared.log.SRLogger;
import net.skinsrestorer.shared.plugin.SRPlugin;
import net.skinsrestorer.shared.update.UpdateDownloader;
import net.skinsrestorer.shared.update.model.GitHubAssetInfo;
import net.skinsrestorer.shared.utils.SRHelpers;
import org.bukkit.Server;
import org.jetbrains.annotations.Nullable;

import javax.inject.Inject;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Parts taken from <a href="https://github.com/InventivetalentDev/SpigetUpdater">SpigetUpdater</a>
 */
@RequiredArgsConstructor(onConstructor_ = @Inject)
public class UpdateDownloaderGithub implements UpdateDownloader {
    private final SRPlugin plugin;
    private final SRLogger logger;
    private final Server server;
    private final PluginJarProvider jarProvider;
    private final HttpClient httpClient;

    private void download(String downloadUrl, Path targetFile, @Nullable String sha256Hash) throws UpdateException {
        try {
            HttpClient.BinaryResponse response = httpClient.download(
                    URI.create(downloadUrl), plugin.getUserAgent(), 90_000);
            if (response.statusCode() != 200) {
                throw new UpdateException("Download returned status code %d".formatted(response.statusCode()));
            }

            byte[] fileData = response.body();
            if (sha256Hash != null && !sha256Hash.equals(SRHelpers.hashSha256ToHex(fileData))) {
                throw new UpdateException("Downloaded file is corrupted. SHA256 hash does not match.");
            } else if (sha256Hash == null) {
                logger.warning("[GitHubUpdate] SHA256 hash not found, cannot verify integrity");
            } else {
                logger.debug("[GitHubUpdate] SHA256 hash successfully verified");
            }

            Files.write(targetFile, fileData);
        } catch (IOException e) {
            throw new UpdateException("Download failed", e);
        }
    }

    @Override
    public boolean downloadUpdate(GitHubAssetInfo asset) {
        Path pluginFile = jarProvider.get(); // /plugins/XXX.jar
        Path updateFolder = server.getUpdateFolderFile().toPath();
        SRHelpers.createDirectoriesSafe(updateFolder);

        Path updateFile = updateFolder.resolve(pluginFile.getFileName()); // /plugins/update/XXX.jar

        logger.info("[GitHubUpdate] Downloading update...");
        try {
            long start = System.currentTimeMillis();
            download(asset.getBrowserDownloadUrl(), updateFile, parseSha256Digest(asset.getDigest()));

            logger.info("[GitHubUpdate] Downloaded update in %dms".formatted(System.currentTimeMillis() - start));
            logger.info("[GitHubUpdate] Update saved as %s".formatted(updateFile.getFileName()));
            logger.info("[GitHubUpdate] The update will be loaded on the next server restart");
        } catch (UpdateException e) {
            logger.warning("[GitHubUpdate] Could not download update", e);
            return false;
        }

        return true;
    }

    private @Nullable String parseSha256Digest(@Nullable String digest) {
        if (digest == null || digest.isBlank()) {
            return null;
        } else if (digest.startsWith("sha256:")) {
            return digest.substring(7).strip();
        } else {
            return null;
        }
    }
}
