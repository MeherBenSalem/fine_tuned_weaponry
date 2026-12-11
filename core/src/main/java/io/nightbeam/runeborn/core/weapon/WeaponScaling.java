package io.nightbeam.runeborn.core.weapon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.nightbeam.runeborn.core.stat.Attr;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Per-world weapon scaling, kept in {@code <world>/runeborn/}. Two files:
 * <ul>
 * <li>{@code weapon_scaling_reference.json}: every Runeborn weapon, seal and staff with its scaling and requirements.
 * Rewritten at every start, never read, so it always shows the current mod's values.</li>
 * <li>{@code weapon_scaling.json}: the server's changes. {@code weapons} overrides Runeborn weapons by id;
 * {@code items} gives any other item (vanilla or another mod's) its own class, scaling and requirements. Created
 * empty, read at start and on {@code /runeborn reload}.</li>
 * </ul>
 * Grades are letters (E, D, C, B, A, S) or plain numbers. An entry that gives {@code scaling} replaces all of that
 * weapon's scaling (attributes it leaves out scale 0); the same for {@code requirements}. Leaving a block out keeps
 * the weapon's own values.
 */
public final class WeaponScaling {
    public static final String FOLDER = "runeborn";
    public static final String FILE = "weapon_scaling.json";
    public static final String REFERENCE = "weapon_scaling_reference.json";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String[] LETTERS = {"E", "D", "C", "B", "A", "S"};
    private static final double[] VALUES = {Weapons.E, Weapons.D, Weapons.C, Weapons.B, Weapons.A, Weapons.S};

    /** A changed weapon or a listed item. A null array keeps the weapon's own values. */
    public record Entry(WeaponClass cls, double[] scaling, int[] requirements) {
    }

    /** What a load found, for the log and for {@code /runeborn reload}. */
    public record Result(int weapons, int items, List<String> problems) {
        public String summary() {
            String text = weapons + " weapon" + (weapons == 1 ? "" : "s") + " changed, " + items + " other item"
                    + (items == 1 ? "" : "s") + " listed";
            return problems.isEmpty() ? text : text + ", " + problems.size() + " problem"
                    + (problems.size() == 1 ? "" : "s") + " (see the server log)";
        }
    }

    private static volatile Map<String, Entry> weapons = Map.of();
    private static volatile Map<String, Entry> items = Map.of();
    private static final Map<String, WeaponSpec> ITEM_SPECS = new HashMap<>();

    private WeaponScaling() {
    }

    /** Writes the reference file, creates an empty weapon_scaling.json if there is none, and reads it. */
    public static Result load(Path folder) {
        List<String> problems = new ArrayList<>();
        try {
            Files.createDirectories(folder);
            Files.writeString(folder.resolve(REFERENCE), GSON.toJson(reference()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            problems.add("could not write " + REFERENCE + ": " + e.getMessage());
        }
        Path file = folder.resolve(FILE);
        JsonObject json = null;
        if (Files.isRegularFile(file)) {
            try {
                json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                problems.add(FILE + " is not valid JSON, so no changes apply: " + e.getMessage());
            }
        } else {
            try {
                Files.writeString(file, GSON.toJson(empty()), StandardCharsets.UTF_8);
            } catch (IOException e) {
                problems.add("could not write " + FILE + ": " + e.getMessage());
            }
        }
        Result result = apply(json == null ? new JsonObject() : json, problems);
        for (String problem : result.problems()) {
            System.err.println("[runeborn] " + FILE + ": " + problem);
        }
        return result;
    }

    /** Reads the changes from parsed JSON. Exposed for tests. */
    public static Result apply(JsonObject json, List<String> problems) {
        Map<String, Entry> newWeapons = new HashMap<>();
        Map<String, Entry> newItems = new HashMap<>();
        JsonObject w = object(json, "weapons", problems);
        if (w != null) {
            for (Map.Entry<String, JsonElement> e : w.entrySet()) {
                String id = e.getKey().startsWith("runeborn:") ? e.getKey().substring(9) : e.getKey();
                if (id.startsWith("_")) {
                    continue;
                }
                if (Weapons.get(id) == null) {
                    problems.add("unknown Runeborn weapon \"" + e.getKey() + "\"");
                    continue;
                }
                Entry entry = entry(e.getKey(), e.getValue(), false, problems);
                if (entry != null) {
                    newWeapons.put(id, entry);
                }
            }
        }
        JsonObject it = object(json, "items", problems);
        if (it != null) {
            for (Map.Entry<String, JsonElement> e : it.entrySet()) {
                String id = e.getKey().toLowerCase(Locale.ROOT);
                if (id.startsWith("_")) {
                    continue;
                }
                if (!id.contains(":")) {
                    id = "minecraft:" + id;
                }
                Entry entry = entry(e.getKey(), e.getValue(), true, problems);
                if (entry != null) {
                    newItems.put(id, entry);
                }
            }
        }
        synchronized (ITEM_SPECS) {
            ITEM_SPECS.clear();
            weapons = Collections.unmodifiableMap(newWeapons);
            items = Collections.unmodifiableMap(newItems);
        }
        return new Result(newWeapons.size(), newItems.size(), Collections.unmodifiableList(problems));
    }

    /** Forgets every change, for when a world closes. */
    public static void clear() {
        apply(new JsonObject(), new ArrayList<>());
    }

    static double[] scaling(WeaponSpec spec, double[] own) {
        Entry e = weapons.get(spec.id);
        return e == null || e.scaling() == null ? own : e.scaling();
    }

    static int[] requirements(WeaponSpec spec, int[] own) {
        Entry e = weapons.get(spec.id);
        return e == null || e.requirements() == null ? own : e.requirements();
    }

    /** True when weapon_scaling.json lists this item id, so it scales even with vanillaWeaponsScale off. */
    public static boolean listed(String itemId) {
        return itemId != null && items.containsKey(itemId);
    }

    /**
     * The profile for a listed item, or null if the file does not list it. {@code detected} is the class Runeborn
     * would guess (may be null); {@code attackDamage} is the item's attack damage including the base of 1.
     */
    public static WeaponSpec item(String itemId, WeaponClass detected, double attackDamage) {
        Entry e = itemId == null ? null : items.get(itemId);
        if (e == null) {
            return null;
        }
        WeaponClass cls = e.cls() != null ? e.cls() : detected != null ? detected : WeaponClass.STRAIGHT_SWORD;
        double attack = attackDamage > 1.0 ? attackDamage : cls.damage;
        String key = itemId + "@" + Math.round(attack * 100);
        synchronized (ITEM_SPECS) {
            return ITEM_SPECS.computeIfAbsent(key, k -> Weapons.listed(itemId, cls, attack,
                    e.scaling() != null ? e.scaling() : Weapons.vanilla(cls, attack).scalingArray(),
                    e.requirements() != null ? e.requirements() : new int[Attr.COUNT]));
        }
    }

    /** "C" for a grade that is exactly a letter, otherwise the number. */
    public static String grade(double value) {
        for (int i = 0; i < VALUES.length; i++) {
            if (Math.abs(VALUES[i] - value) < 1e-9) {
                return LETTERS[i];
            }
        }
        return String.valueOf(value);
    }

    /** Parses "C", "c" or "0.9"; null if it is neither. */
    public static Double parseGrade(JsonElement value) {
        try {
            String text = value.getAsString().trim();
            for (int i = 0; i < LETTERS.length; i++) {
                if (LETTERS[i].equalsIgnoreCase(text)) {
                    return VALUES[i];
                }
            }
            double d = Double.parseDouble(text);
            return d >= 0 && d <= 10 ? d : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    static JsonObject reference() {
        JsonObject root = new JsonObject();
        root.addProperty("_readme", "Every Runeborn weapon, seal and staff with its scaling and requirements. "
                + "This file is rewritten at every start and is never read. To change a weapon, copy its entry into "
                + "the \"weapons\" block of weapon_scaling.json in this folder, edit it, then restart or run /runeborn "
                + "reload. Grades: E=" + Weapons.E + ", D=" + Weapons.D + ", C=" + Weapons.C + ", B=" + Weapons.B
                + ", A=" + Weapons.A + ", S=" + Weapons.S + " (numbers work too).");
        JsonObject list = new JsonObject();
        for (WeaponSpec spec : Weapons.all()) {
            JsonObject w = new JsonObject();
            w.addProperty("class", spec.cls.name().toLowerCase(Locale.ROOT));
            JsonObject s = new JsonObject();
            JsonObject r = new JsonObject();
            for (Attr a : Attr.ALL) {
                double own = spec.ownScaling()[a.ordinal()];
                int req = spec.ownRequirements()[a.ordinal()];
                if (own > 0) {
                    s.addProperty(a.name().toLowerCase(Locale.ROOT), grade(own));
                }
                if (req > 0) {
                    r.addProperty(a.name().toLowerCase(Locale.ROOT), req);
                }
            }
            w.add("scaling", s);
            w.add("requirements", r);
            list.add(spec.id, w);
        }
        root.add("weapons", list);
        return root;
    }

    static JsonObject empty() {
        JsonObject root = new JsonObject();
        root.addProperty("_readme", "Weapon scaling for this world. \"weapons\": change Runeborn weapons by id (copy "
                + "entries from weapon_scaling_reference.json). \"items\": give any other item, from vanilla or another "
                + "mod, a class, scaling and requirements, for example \"examplemod:iron_greatsword\": {\"class\": "
                + "\"greatsword\", \"scaling\": {\"strength\": \"B\", \"dexterity\": \"D\"}, \"requirements\": "
                + "{\"strength\": 16}}. Grades: E, D, C, B, A, S or a number. Restart or run /runeborn reload to apply.");
        root.add("weapons", new JsonObject());
        root.add("items", new JsonObject());
        return root;
    }

    private static JsonObject object(JsonObject json, String key, List<String> problems) {
        if (!json.has(key)) {
            return null;
        }
        if (!json.get(key).isJsonObject()) {
            problems.add("\"" + key + "\" must be an object");
            return null;
        }
        return json.getAsJsonObject(key);
    }

    private static Entry entry(String id, JsonElement value, boolean item, List<String> problems) {
        if (!value.isJsonObject()) {
            problems.add("\"" + id + "\" must be an object");
            return null;
        }
        JsonObject o = value.getAsJsonObject();
        WeaponClass cls = null;
        if (o.has("class")) {
            if (!item) {
                problems.add("\"" + id + "\": a Runeborn weapon's class can't be changed, so \"class\" is ignored");
            } else {
                String name = o.get("class").isJsonPrimitive() ? o.get("class").getAsString() : "";
                cls = classOf(name);
                if (cls == null) {
                    problems.add("\"" + id + "\": unknown class \"" + name + "\"");
                }
            }
        }
        double[] scaling = null;
        if (o.has("scaling")) {
            if (!o.get("scaling").isJsonObject()) {
                problems.add("\"" + id + "\": \"scaling\" must be an object");
            } else {
                scaling = new double[Attr.COUNT];
                for (Map.Entry<String, JsonElement> s : o.getAsJsonObject("scaling").entrySet()) {
                    Attr a = Attr.byCode(s.getKey());
                    Double g = parseGrade(s.getValue());
                    if (a == null) {
                        problems.add("\"" + id + "\": unknown attribute \"" + s.getKey() + "\"");
                    } else if (g == null) {
                        problems.add("\"" + id + "\": bad grade for " + s.getKey());
                    } else {
                        scaling[a.ordinal()] = g;
                    }
                }
            }
        }
        int[] reqs = null;
        if (o.has("requirements")) {
            if (!o.get("requirements").isJsonObject()) {
                problems.add("\"" + id + "\": \"requirements\" must be an object");
            } else {
                reqs = new int[Attr.COUNT];
                for (Map.Entry<String, JsonElement> s : o.getAsJsonObject("requirements").entrySet()) {
                    Attr a = Attr.byCode(s.getKey());
                    if (a == null) {
                        problems.add("\"" + id + "\": unknown attribute \"" + s.getKey() + "\"");
                        continue;
                    }
                    try {
                        reqs[a.ordinal()] = Math.max(0, Math.min(Attr.MAX, s.getValue().getAsInt()));
                    } catch (RuntimeException ex) {
                        problems.add("\"" + id + "\": bad requirement for " + s.getKey());
                    }
                }
            }
        }
        return new Entry(cls, scaling, reqs);
    }

    private static WeaponClass classOf(String name) {
        String key = name.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        for (WeaponClass c : WeaponClass.values()) {
            if (c.name().equals(key)) {
                return c;
            }
        }
        return null;
    }
}
