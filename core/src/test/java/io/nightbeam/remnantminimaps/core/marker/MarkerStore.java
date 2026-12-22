package io.nightbeam.remnantminimaps.core.marker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Stand-in for Remnants Minimap's class of this name: only what MapMarkers uses. */
public final class MarkerStore {
    private final List<Marker> markers = new ArrayList<>();
    public int revision;

    public void changed() {
        revision++;
    }

    public List<Marker> all() {
        return Collections.unmodifiableList(markers);
    }

    public Marker byId(String id) {
        return markers.stream().filter(m -> m.id.equals(id)).findFirst().orElse(null);
    }

    public void add(Marker marker) {
        markers.add(marker);
        changed();
    }

    public void remove(Marker marker) {
        if (markers.removeIf(m -> m.id.equals(marker.id))) {
            changed();
        }
    }
}
