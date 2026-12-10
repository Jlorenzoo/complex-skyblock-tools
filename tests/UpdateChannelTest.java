package com.skyblocktoolkit;

public final class UpdateChannelTest {
    public static void main(String[] args) {
        check(UpdateChannel.releaseVersion("v1.1.0-mc1.21.11").equals("1.1.0"));
        check(UpdateChannel.releaseVersion("v1.2.0").equals("1.2.0"));
        check(UpdateChannel.releaseVersion("../../bad").isEmpty());
        check(UpdateChannel.releaseVersion("v1.1.44-mc1.21.11").equals("1.1.44"));
        check(UpdateChannel.matches("complexify-1.1.44+mc1.21.11.jar", "1.1.44", "1.21.11"));
        check(UpdateChannel.matches("skyblock-toolkit-1.1.44+mc1.21.11.jar", "1.1.44", "1.21.11"));
        check(UpdateChannel.compareVersions("1.1.44", "1.1.0") > 0);
        check(UpdateChannel.compareVersions("1.1.45", "1.1.44") > 0);
        check(UpdateChannel.compareVersions("1.1.100", "1.1.99") > 0);
        check(UpdateChannel.compareVersions("1.2.1", "1.1.999") > 0);
        check(UpdateChannel.compareVersions("1.1.44", "1.1.44") == 0);
        check(UpdateChannel.compareVersions("1.1.43", "1.1.44") < 0);
        check(UpdateChannel.matches("complexify-1.2.0+mc1.21.11.jar", "1.2.0", "1.21.11"));
        check(UpdateChannel.matches("skyblock-toolkit-1.2.0+mc1.21.11.jar", "1.2.0", "1.21.11"));
        check(!UpdateChannel.matches("complexify-1.2.0.jar", "1.2.0", "1.21.11"));
        check(!UpdateChannel.matches("skyblock-toolkit-1.2.0.jar", "1.2.0", "1.21.11"));
        check(!UpdateChannel.matches("complexify-1.2.0+mc1.21.11.jar", "1.2.0", "26.2"));
        check(!UpdateChannel.matches("skyblock-toolkit-1.2.0+mc1.21.11.jar", "1.2.0", "26.2"));
        check(UpdateChannel.matches("complexify-1.2.0.jar", "1.2.0", "26.2"));
        check(UpdateChannel.matches("skyblock-toolkit-1.2.0.jar", "1.2.0", "26.2"));
        check(UpdateChannel.matches("complexify-1.2.0+mc26.2.jar", "1.2.0", "26.2"));
        check(UpdateChannel.matches("skyblock-toolkit-1.2.0+mc26.2.jar", "1.2.0", "26.2"));
        check(!UpdateChannel.matches("complexify-1.2.0+mc1.21.11-sources.jar", "1.2.0", "1.21.11"));
        check(!UpdateChannel.matches("complexify-1.2.0+mc1.21.1.jar", "1.2.0", "1.21.11"));
        check(!UpdateChannel.matches("complexify-1.3.0+mc1.21.11.jar", "1.2.0", "1.21.11"));
        check(UpdateChannel.releaseVersion("v2.0.258-mc1.21.11").equals("2.0.258"));
        check(UpdateChannel.releaseVersion("v2.0.258").equals("2.0.258"));
        check(UpdateChannel.compareVersions("2.0.258", "1.1.256") > 0);
        check(UpdateChannel.compareVersions("2.0.259", "2.0.258") > 0);
        check(UpdateChannel.matches("complexify-2.0.258+mc1.21.11.jar", "2.0.258", "1.21.11"));
        check(UpdateChannel.matches("skyblock-toolkit-2.0.258+mc1.21.11.jar", "2.0.258", "1.21.11"));
        check(UpdateChannel.matches("skyblock-toolkit-2.0.258+mc26.2.jar", "2.0.258", "26.2"));
        for (String repo : new String[] {"complex-skyblock-tools", "complexify"}) {
            String prefix = "https://github.com/Jlorenzoo/" + repo + "/releases/download/";
            check(UpdateChannel.isTrustedDownloadUrl(prefix + "v2.0.258/skyblock-toolkit-2.0.258%2Bmc1.21.11.jar"));
            check(UpdateChannel.isTrustedDownloadUrl(prefix + "v2.0.258/skyblock-toolkit-2.0.258+mc26.2.jar"));
        }
        check(!UpdateChannel.isTrustedDownloadUrl("https://github.com/SomeoneElse/complexify/releases/download/v2.0.258/test.jar"));
        check(!UpdateChannel.isTrustedDownloadUrl("https://github.com/Jlorenzoo/complexify/releases/tag/v2.0.258"));
        check(!UpdateChannel.isTrustedDownloadUrl("https://example.com/Jlorenzoo/complexify/releases/download/v2.0.258/test.jar"));
        check(!UpdateChannel.isTrustedDownloadUrl(""));
        System.out.println("PASS: update assets stay on the right Minecraft version and support both repository names");
    }
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
}
