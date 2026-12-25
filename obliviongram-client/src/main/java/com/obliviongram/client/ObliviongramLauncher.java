package com.obliviongram.client;

/**
 * Non-Application launcher wrapper so Obliviongram can be launched from both Maven and IDEs without JPMS issues.
 */
public final class ObliviongramLauncher {
    public static void main(String[] args) {
        ObliviongramApp.main(args);
    }
}
