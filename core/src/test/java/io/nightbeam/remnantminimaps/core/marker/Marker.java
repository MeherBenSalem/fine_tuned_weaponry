package io.nightbeam.remnantminimaps.core.marker;

import java.util.UUID;

/** Stand-in for Remnants Minimap's class of this name: only what MapMarkers uses. */
public final class Marker {
    public String id = UUID.randomUUID().toString();
    public String name;
    public MarkerIcon icon;
    public String dimension;
    public int x;
    public int y;
    public int z;
    public boolean hasY;

    public Marker(String name, MarkerIcon icon, String dimension, int x, int y, int z, boolean hasY) {
        this.name = name;
        this.icon = icon;
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.hasY = hasY;
    }
}
