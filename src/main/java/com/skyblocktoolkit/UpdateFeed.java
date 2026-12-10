package com.skyblocktoolkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Select strictly newer trusted assets, regardless of feed order or Minecraft patch line. */
final class UpdateFeed {
    record Release(String version, String url, String summary) {}
    record Included(String version, String summary) {}
    record QueueNotice(String target, List<Included> included) {
        QueueNotice { included = List.copyOf(included); }
        int count() { return included.size(); }

        List<String> tooltip(int limit) {
            var lines = new ArrayList<String>();
            lines.add("Queued for restart · v" + target);
            lines.add("One download includes:");
            for (var item : included.stream().limit(limit).toList()) {
                lines.add("v" + item.version() + (item.summary().isBlank() ? "" : " · " + item.summary()));
            }
            int extra = count() - limit;
            if (extra > 0) lines.add("+" + extra + (extra == 1 ? " more compatible patch" : " more compatible patches"));
            return lines;
        }
    }

    private UpdateFeed() {}

    static Release newest(String jsonBody, String installed, String queued, String minecraft) {
        return newest(compatible(jsonBody, installed, minecraft), queued);
    }

    static Release newest(List<Release> feed, String queued) {
        return feed.stream().filter(r -> UpdateChannel.compareVersions(r.version(), queued) > 0).findFirst().orElse(null);
    }

    static List<Release> compatible(String jsonBody, String installed, String minecraft) {
        var releases = new TreeMap<String, Release>((a, b) -> UpdateChannel.compareVersions(b, a));
        for (JsonElement element : JsonParser.parseString(jsonBody).getAsJsonArray()) {
            if (!(element instanceof JsonObject release) || flag(release, "prerelease") || flag(release, "draft")) continue;
            String candidate = UpdateChannel.releaseVersion(string(release, "tag_name"));
            if (candidate.isEmpty() || UpdateChannel.compareVersions(candidate, installed) <= 0
                    || !release.has("assets") || !release.get("assets").isJsonArray()) continue;
            for (JsonElement assetElement : release.getAsJsonArray("assets")) {
                if (!(assetElement instanceof JsonObject asset)) continue;
                String name = string(asset, "name"), url = string(asset, "browser_download_url");
                if (!UpdateChannel.matches(name, candidate, minecraft) || !UpdateChannel.isTrustedDownloadUrl(url)) continue;
                var entry = new Release(candidate, url, changeSummary(string(release, "body")));
                releases.merge(candidate, entry, (previous, next) -> previous.summary().isBlank() ? next : previous);
                break;
            }
        }
        return List.copyOf(releases.values());
    }

    static QueueNotice notice(String installed, String staged, List<Release> feed, QueueNotice previous) {
        var known = new TreeMap<String, Included>((a, b) -> UpdateChannel.compareVersions(b, a));
        if (previous != null) {
            for (var item : previous.included()) addIfIncluded(known, installed, staged, item);
        }
        for (var release : feed) {
            addIfIncluded(known, installed, staged, new Included(release.version(), release.summary()));
        }
        known.putIfAbsent(staged, new Included(staged, ""));
        return new QueueNotice(staged, List.copyOf(known.values()));
    }

    private static void addIfIncluded(TreeMap<String, Included> known, String installed, String staged, Included item) {
        if (UpdateChannel.compareVersions(item.version(), installed) > 0
                && UpdateChannel.compareVersions(item.version(), staged) <= 0) {
            known.merge(item.version(), item, (a, b) -> b.summary().isBlank() ? a : b);
        }
    }

    private static String changeSummary(String body) {
        var line = body.lines().limit(12).filter(s -> s.startsWith("Change: ")).findFirst().orElse("");
        if (line.isEmpty()) return "";
        String summary = line.substring("Change: ".length()).replaceAll("[\\p{Cc}\\p{Cf}]", "").strip();
        int max = 68;
        int n = summary.codePointCount(0, summary.length());
        return n > max ? summary.substring(0, summary.offsetByCodePoints(0, max - 1)) + "…" : summary;
    }

    private static boolean flag(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsBoolean();
    }

    private static String string(JsonObject o, String k) {
        var e = o.get(k);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : "";
    }
}
