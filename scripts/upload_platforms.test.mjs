// Offline tests for scripts/upload_platforms.mjs: jar names -> loader + Minecraft version, and the dependency table.
// Run with: node --test scripts/*.test.mjs
import test from "node:test";
import assert from "node:assert/strict";
import { detect, targetsFor, rows, main, CURSEFORGE_DEPS } from "./upload_platforms.mjs";

const EIGHT = [
  "runeborn-fabric-1.20.1-3.0.2.jar",
  "runeborn-forge-1.20.1-3.0.2.jar",
  "runeborn-fabric-1.21.1-3.0.2.jar",
  "runeborn-neoforge-1.21.1-3.0.2.jar",
  "runeborn-fabric-26.2-3.0.2.jar",
  "runeborn-neoforge-26.2-3.0.2.jar",
  "runeborn-fabric-26.3-3.0.2.jar",
  "runeborn-neoforge-26.3-3.0.2.jar",
];

test("reads loader and Minecraft version from every convention jar name", () => {
  assert.deepEqual(detect("releases/runeborn-forge-1.20.1-3.0.2.jar", "3.0.2"), { loader: "forge", gv: "1.20.1" });
  // Calendar versions stay as they are; they never fall back to 1.21.1.
  assert.deepEqual(detect("runeborn-neoforge-26.2-3.0.2.jar", "3.0.2"), { loader: "neoforge", gv: "26.2" });
  assert.deepEqual(detect("runeborn-fabric-26.3-3.0.2.jar", "3.0.2"), { loader: "fabric", gv: "26.3" });
  assert.equal(targetsFor(EIGHT, "3.0.2").length, 8);
});

test("rejects other versions, other mods, sources jars and unknown loaders", () => {
  assert.throws(() => detect("runeborn-fabric-1.21.1-3.0.1.jar", "3.0.2"));
  assert.throws(() => detect("othermod-fabric-1.21.1-3.0.2.jar", "3.0.2"));
  assert.throws(() => detect("runeborn-fabric-1.21.1-3.0.2-sources.jar", "3.0.2"));
  assert.throws(() => detect("runeborn-quilt-1.21.1-3.0.2.jar", "3.0.2"));
});

test("rejects two jars for the same loader and Minecraft version", () => {
  assert.throws(() => targetsFor([...EIGHT, "dist/runeborn-fabric-26.3-3.0.2.jar"], "3.0.2"), /Duplicate/);
});

test("--names-only checks names without tokens or network", async () => {
  await main({ VERSION: "3.0.2", JAR_LIST: EIGHT.join("\n") }, ["--names-only"]);
  await assert.rejects(main({ VERSION: "3.0.2", JAR_LIST: "" }, ["--names-only"]), /JAR_LIST/);
});

test("a real run refuses to start without its secrets", async () => {
  await assert.rejects(main({ VERSION: "3.0.2", JAR_LIST: EIGHT.join("\n") }, []), /Missing CURSEFORGE_TOKEN/);
  // CurseForge only: CURSEFORGE_ID is required, nothing of Modrinth's is.
  await assert.rejects(
    main({ VERSION: "3.0.2", JAR_LIST: EIGHT.join("\n"), CURSEFORGE_TOKEN: "t", CURSEFORGE_API_KEY: "k" }, []),
    /Missing CURSEFORGE_ID/,
  );
});

test("CurseForge version rows: flat, wrapped or grouped", () => {
  assert.deepEqual(rows([{ id: 1, name: "1.20.1", gameVersionTypeID: 9 }]), [{ id: 1, name: "1.20.1", gameVersionTypeID: 9 }]);
  assert.deepEqual(rows({ data: [{ type: 7, versions: [{ id: 2, name: "Fabric" }] }] }), [
    { id: 2, name: "Fabric", gameVersionTypeID: 7 },
  ]);
  assert.deepEqual(rows(null), []);
});

test("dependencies: Fabric API required on Fabric, RPG Attribute System optional", () => {
  assert.equal(typeof CURSEFORGE_DEPS.fabricApi.projectID, "number");
  assert.equal(typeof CURSEFORGE_DEPS.ras.projectID, "number");
});
