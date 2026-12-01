package com.skyblocktoolkit;

/** Optional one-time connection from the title screen. */
public final class StartupJoin {
    public static final String COMPLEX_HUB="hub.mc-complex.com";
    public static final String COMPLEX_SKYBLOCK="skyblock.mc-complex.com";
    enum Destination {
        OFF("Off", ""),
        HUB("Complex Hub", COMPLEX_HUB),
        SKYBLOCK("Complex Skyblock", COMPLEX_SKYBLOCK);

        final String label;
        final String address;

        Destination(String label, String address) {
            this.label = label;
            this.address = address;
        }

        static Destination fromAddress(String address) {
            if (address == null || address.isBlank()) return OFF;
            String host = address.strip();
            for (Destination destination : values()) {
                if (destination == OFF) continue;
                if (host.equalsIgnoreCase(destination.address) || host.equalsIgnoreCase(destination.address + ":25565")) {
                    return destination;
                }
            }
            return null;
        }
    }

    private final String address;
    private final Destination destination;
    private boolean finished;
    private int titleTicks;

    public StartupJoin(String address) {
        this.address=address==null?"":address.trim();
        destination=Destination.fromAddress(this.address);
        finished=this.address.isEmpty();
    }

    boolean isComplexServer() {
        return destination==Destination.HUB||destination==Destination.SKYBLOCK;
    }

    public String poll(boolean loading,boolean titleScreen,boolean otherConnection) {
        if(finished)return null;
        if(otherConnection){finished=true;return null;}
        if(loading||!titleScreen){titleTicks=0;return null;}
        if(++titleTicks<20)return null;
        finished=true;
        return address;
    }
}
