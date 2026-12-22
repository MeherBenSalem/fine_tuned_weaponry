package io.nightbeam.remnantminimaps.client.session;

import io.nightbeam.remnantminimaps.core.marker.MarkerStore;

/** Stand-in for Remnants Minimap's class of this name: only what MapMarkers uses. */
public final class MapSession {
    public final String worldId;
    public final MarkerStore markers = new MarkerStore();

    public MapSession(String worldId) {
        this.worldId = worldId;
    }
}
