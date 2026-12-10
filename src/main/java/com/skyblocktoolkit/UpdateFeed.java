package com.skyblocktoolkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Select strictly newer trusted assets, regardless of feed order or Minecraft patch line. */
final class UpdateFeed {
    record Release(String version, String url) {}
    private UpdateFeed() {}

    static Release newest(String jsonBody, String installed, String queued, String minecraft) {
        String floor = UpdateChannel.compareVersions(installed, queued) >= 0 ? installed : queued;
        Release result = null;
        for (JsonElement element : JsonParser.parseString(jsonBody).getAsJsonArray()) {
            if (!(element instanceof JsonObject release) || flag(release, "prerelease") || flag(release, "draft")) continue;
            String candidate = UpdateChannel.releaseVersion(string(release, "tag_name"));
            if (candidate.isEmpty() || UpdateChannel.compareVersions(candidate, floor) <= 0
                    || !release.has("assets") || !release.get("assets").isJsonArray()) continue;
            for (JsonElement assetElement : release.getAsJsonArray("assets")) {
                if (!(assetElement instanceof JsonObject asset)) continue;
                String name = string(asset, "name"), url = string(asset, "browser_download_url");
                if (!UpdateChannel.matches(name, candidate, minecraft) || !UpdateChannel.isTrustedDownloadUrl(url)) continue;
                result = new Release(candidate, url);
                floor = candidate;
                break;
            }
        }
        return result;
    }

    private static boolean flag(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsBoolean();
    }

    private static String string(JsonObject o, String k) {
        var e = o.get(k);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : "";
    }
}
