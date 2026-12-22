package io.nightbeam.runeborn.core.client;

import io.nightbeam.remnantminimaps.client.RemnantClient;
import io.nightbeam.remnantminimaps.client.session.MapSession;
import io.nightbeam.remnantminimaps.core.marker.Marker;
import io.nightbeam.remnantminimaps.core.marker.MarkerIcon;
import io.nightbeam.runeborn.core.config.ClientConfig;
import io.nightbeam.runeborn.core.player.PlayerData;
import io.nightbeam.runeborn.core.shrine.ShrineRecord;

import java.nio.file.Files;
import java.nio.file.Path;

import static io.nightbeam.runeborn.core.CoreTests.check;

/** Shrine markers against stand-ins for the Minimap classes they use. */
public final class MapMarkersTest {
    private static final String WORLD = "minecraft:overworld";

    public static void run() throws Exception {
        ShrineRecord home = new ShrineRecord("Weeping Birchwood Hollow", WORLD, 10, 64, -20);
        ShrineRecord far = new ShrineRecord("Shattered Dune Cairn", "minecraft:the_nether", 900, 70, 40);

        MapMarkers.used(home);
        MapMarkers.tick();

        Path config = Files.createTempDirectory("runeborn-map");
        MapMarkers.minimap(config);
        RemnantClient.current = null;
        MapMarkers.used(home);
        MapMarkers.tick();
        MapSession map = new MapSession("sp_test");
        RemnantClient.current = map;
        check(map.markers.all().isEmpty(), "nothing is marked before the map opens");
        MapMarkers.tick();
        check(map.markers.all().size() == 1, "the shrine is marked once the map is open");
        Marker m = map.markers.all().get(0);
        check(m.name.equals(home.name) && m.icon == MarkerIcon.CAMP && m.dimension.equals(WORLD) && m.x == 10 && m.y == 64
                && m.z == -20 && m.hasY, "the marker has the shrine's name and place");
        MapMarkers.used(home);
        MapMarkers.tick();
        check(map.markers.all().size() == 1, "using it again adds no second marker");

        PlayerData before = data(home, far);
        PlayerData after = data(new ShrineRecord("Home", WORLD, 10, 64, -20), far);
        MapMarkers.synced(null, before);
        MapMarkers.synced(before, after);
        MapMarkers.tick();
        check(m.name.equals("Home"), "the marker follows the new name");
        check(map.markers.all().size() == 1, "renaming marks nothing else");

        map.markers.remove(m);
        MapMarkers.used(home);
        MapMarkers.tick();
        check(map.markers.all().isEmpty(), "a marker the player deleted stays deleted");
        MapMarkers.minimap(config);
        MapMarkers.used(home);
        MapMarkers.tick();
        check(map.markers.all().isEmpty(), "also after a restart");

        map.markers.add(new Marker("My nether base", MarkerIcon.PIN, far.dimension, far.x, far.y, far.z, true));
        MapMarkers.used(far);
        MapMarkers.tick();
        check(map.markers.all().size() == 1, "a spot the player marked gets no second marker");
        map.markers.remove(map.markers.all().get(0));

        MapSession other = new MapSession("mp_other");
        RemnantClient.current = other;
        MapMarkers.used(far);
        MapMarkers.tick();
        check(other.markers.all().size() == 1, "each world has its own markers");
        MapMarkers.synced(data(home, far), data(home));
        MapMarkers.tick();
        check(other.markers.all().size() == 1, "a shrine missing for any other reason keeps its marker");
        MapMarkers.travelling(far);
        MapMarkers.synced(data(home, far), data(home));
        MapMarkers.tick();
        check(other.markers.all().isEmpty(), "a shrine that has gone cold loses its marker");
        MapMarkers.used(far);
        MapMarkers.tick();
        check(other.markers.all().size() == 1, "and gets one again when it is rekindled");

        ClientConfig.INSTANCE.markShrinesOnMap = false;
        MapMarkers.used(home);
        MapMarkers.tick();
        check(other.markers.all().size() == 1, "markShrinesOnMap turns it off");
        ClientConfig.INSTANCE.markShrinesOnMap = true;
    }

    private static PlayerData data(ShrineRecord... shrines) {
        PlayerData d = new PlayerData();
        for (ShrineRecord s : shrines) {
            d.shrines.add(s.copy());
        }
        return d;
    }

    private MapMarkersTest() {
    }
}
