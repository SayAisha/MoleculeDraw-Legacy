package com.moldraw.config;

public final class ConfigState {
    private static volatile int version;

    private ConfigState() {}

    public static int version() {
        return version;
    }

    public static void invalidate() {
        version++;
    }
}
