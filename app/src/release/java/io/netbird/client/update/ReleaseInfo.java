package io.netbird.client.update;

import java.util.List;

/**
 * The few fields of a GitHub release that the updater looks at, kept free of Android and JSON
 * types so the decision logic can be unit tested on the JVM.
 */
final class ReleaseInfo {

    /** One downloadable file attached to a release. */
    static final class Asset {
        final String name;
        final String url;
        final long size;

        Asset(String name, String url, long size) {
            this.name = name;
            this.url = url;
            this.size = size;
        }
    }

    final String tag;
    final boolean draft;
    final boolean prerelease;
    final List<Asset> assets;

    ReleaseInfo(String tag, boolean draft, boolean prerelease, List<Asset> assets) {
        this.tag = tag;
        this.draft = draft;
        this.prerelease = prerelease;
        this.assets = assets;
    }
}
