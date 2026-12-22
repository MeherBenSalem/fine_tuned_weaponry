package io.nightbeam.remnantminimaps.client;

import io.nightbeam.remnantminimaps.client.session.MapSession;

/** Stand-in for Remnants Minimap's class of this name: only what MapMarkers uses. */
public final class RemnantClient {
    public static MapSession current;

    public static MapSession session() {
        return current;
    }

    private RemnantClient() {
    }
}
