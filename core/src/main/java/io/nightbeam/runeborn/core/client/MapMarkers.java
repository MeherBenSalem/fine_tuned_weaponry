package io.nightbeam.runeborn.core.client;

import io.nightbeam.runeborn.core.Rb;
import io.nightbeam.runeborn.core.config.ClientConfig;
import io.nightbeam.runeborn.core.config.ConfigIO;
import io.nightbeam.runeborn.core.player.PlayerData;
import io.nightbeam.runeborn.core.shrine.ShrineRecord;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Marks kindled shrines on Remnants Minimap (mod id {@code remnantminimaps}), when it is installed. A shrine gets its
 * marker when it is kindled, or the next time it is used if it was kindled before. The marker follows the shrine's name
 * and goes away when the shrine has gone cold. A marker the player deletes stays deleted.
 *
 * <p>There is no compile-time dependency: Minimap has no marker API, so this goes through the public classes behind its
 * own marker editor, and turns itself off if they ever change. Main-thread only.
 */
public final class MapMarkers {
    public static final String MOD_ID = "remnantminimaps";
    /** Minimap's campfire emblem, in its "Rest &amp; Home" group. */
    private static final String ICON = "CAMP";

    /** Shrines that already got a marker, per Minimap world, so a deleted marker isn't put back. */
    private static final class Marked {
        Map<String, Set<String>> worlds = new LinkedHashMap<>();
    }

    private interface Task {
        void run(MinimapLink link, Object session) throws ReflectiveOperationException;
    }

    /** Minimap opens its map a moment after joining, so work waits here until then. */
    private static final Deque<Task> TASKS = new ArrayDeque<>();
    private static Path file;
    private static Marked marked;
    private static MinimapLink link;
    private static ShrineRecord travelTarget;

    /** Called once by the client when Minimap is installed. */
    public static void minimap(Path configDir) {
        file = configDir.resolve("runeborn-map-markers.json");
        marked = null;
        link = null;
    }

    /** The player used this shrine: mark it, unless it was marked before. */
    static void used(ShrineRecord shrine) {
        if (file == null || !ClientConfig.INSTANCE.markShrinesOnMap) {
            return;
        }
        ShrineRecord s = shrine.copy();
        TASKS.add((link, session) -> {
            if (!markedIn(link.worldId(session)).add(key(s))) {
                return;
            }
            ConfigIO.save(file, marked);
            if (!link.anyAt(session, s)) {
                link.add(session, id(s), s);
            }
        });
    }

    /** The player asked to travel to this shrine; if it is gone from the next sync, it has gone cold. */
    public static void travelling(ShrineRecord shrine) {
        travelTarget = shrine.copy();
    }

    /** Follows renamed shrines, and the one shrine that was found gone when travelling to it. */
    static void synced(PlayerData before, PlayerData now) {
        ShrineRecord target = travelTarget;
        travelTarget = null;
        if (file == null || before == null) {
            return;
        }
        for (ShrineRecord old : before.shrines) {
            int i = now.shrineIndex(old.dimension, old.x, old.y, old.z);
            if (i >= 0) {
                ShrineRecord s = now.shrines.get(i);
                if (!String.valueOf(s.name).equals(old.name)) {
                    ShrineRecord renamed = s.copy();
                    TASKS.add((link, session) -> link.rename(session, id(renamed), renamed.name));
                }
            } else if (target != null && old.at(target.dimension, target.x, target.y, target.z)) {
                TASKS.add((link, session) -> {
                    link.remove(session, id(target));
                    if (markedIn(link.worldId(session)).remove(key(target))) {
                        ConfigIO.save(file, marked);
                    }
                });
            }
        }
    }

    static void tick() {
        if (TASKS.isEmpty()) {
            return;
        }
        try {
            if (link == null) {
                link = new MinimapLink();
            }
            Object session = link.session();
            if (session == null) {
                return;
            }
            while (!TASKS.isEmpty()) {
                TASKS.poll().run(link, session);
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            System.err.println("[runeborn] This version of Remnants Minimap can't show shrine markers: " + e);
            file = null;
            TASKS.clear();
        }
    }

    static void reset() {
        TASKS.clear();
        travelTarget = null;
    }

    /** Name of this shrine's marker, or null when it has none. For the scripted client test. */
    public static String markerName(ShrineRecord shrine) {
        try {
            Object session = link == null ? null : link.session();
            return session == null ? null : link.name(session, id(shrine));
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static Set<String> markedIn(String world) {
        if (marked == null) {
            marked = ConfigIO.load(file, Marked.class, Marked::new);
            if (marked.worlds == null) {
                marked.worlds = new LinkedHashMap<>();
            }
        }
        return marked.worlds.computeIfAbsent(world, w -> new LinkedHashSet<>());
    }

    private static String key(ShrineRecord s) {
        return s.dimension + " " + s.x + " " + s.y + " " + s.z;
    }

    private static String id(ShrineRecord s) {
        return UUID.nameUUIDFromBytes((Rb.MOD_ID + ":shrine " + key(s)).getBytes(StandardCharsets.UTF_8)).toString();
    }

    /** The few members of Minimap this needs, unchanged since its 2.0.0. */
    private static final class MinimapLink {
        private static final String ROOT = "io.nightbeam.remnantminimaps.";

        private final Method session;
        private final Field worldId;
        private final Field markers;
        private final Method byId;
        private final Method all;
        private final Method add;
        private final Method remove;
        private final Method changed;
        private final Constructor<?> marker;
        private final Object icon;
        private final Field markerId;
        private final Field name;
        private final Field dimension;
        private final Field x;
        private final Field y;
        private final Field z;

        MinimapLink() throws ReflectiveOperationException {
            session = Class.forName(ROOT + "client.RemnantClient").getMethod("session");
            Class<?> sessionType = Class.forName(ROOT + "client.session.MapSession");
            worldId = sessionType.getField("worldId");
            markers = sessionType.getField("markers");
            Class<?> type = Class.forName(ROOT + "core.marker.Marker");
            Class<?> store = Class.forName(ROOT + "core.marker.MarkerStore");
            byId = store.getMethod("byId", String.class);
            all = store.getMethod("all");
            add = store.getMethod("add", type);
            remove = store.getMethod("remove", type);
            changed = store.getMethod("changed");
            Class<?> iconType = Class.forName(ROOT + "core.marker.MarkerIcon");
            icon = iconType.getField(ICON).get(null);
            marker = type.getConstructor(String.class, iconType, String.class, int.class, int.class, int.class, boolean.class);
            markerId = type.getField("id");
            name = type.getField("name");
            dimension = type.getField("dimension");
            x = type.getField("x");
            y = type.getField("y");
            z = type.getField("z");
        }

        Object session() throws ReflectiveOperationException {
            return session.invoke(null);
        }

        String worldId(Object session) throws ReflectiveOperationException {
            return String.valueOf(worldId.get(session));
        }

        boolean anyAt(Object session, ShrineRecord s) throws ReflectiveOperationException {
            for (Object m : (Iterable<?>) all.invoke(markers.get(session))) {
                if (x.getInt(m) == s.x && y.getInt(m) == s.y && z.getInt(m) == s.z && s.dimension.equals(dimension.get(m))) {
                    return true;
                }
            }
            return false;
        }

        void add(Object session, String id, ShrineRecord s) throws ReflectiveOperationException {
            Object m = marker.newInstance(s.name, icon, s.dimension, s.x, s.y, s.z, true);
            markerId.set(m, id);
            add.invoke(markers.get(session), m);
        }

        String name(Object session, String id) throws ReflectiveOperationException {
            Object m = byId.invoke(markers.get(session), id);
            return m == null ? null : (String) name.get(m);
        }

        void rename(Object session, String id, String to) throws ReflectiveOperationException {
            Object store = markers.get(session);
            Object m = byId.invoke(store, id);
            if (m != null) {
                name.set(m, to);
                changed.invoke(store);
            }
        }

        void remove(Object session, String id) throws ReflectiveOperationException {
            Object store = markers.get(session);
            Object m = byId.invoke(store, id);
            if (m != null) {
                remove.invoke(store, m);
            }
        }
    }

    private MapMarkers() {
    }
}
