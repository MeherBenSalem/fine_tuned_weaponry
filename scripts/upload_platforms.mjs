#!/usr/bin/env node
// Uploads Runeborn's 8 release jars to CurseForge and Modrinth (called by .github/workflows/publish.yml).
//
// This is the upload body that used to sit inline in publish.yml, moved here unchanged in behaviour so the workflow can
// run it twice: once as a plan (every store id resolved, nothing uploaded; this runs on dry runs too) and once for
// the real upload. Every store id is resolved before the first upload, so a bad tag, token or game version can't
// leave one store published and the other not. Re-running is safe: files that already exist with the same hash are
// skipped, and a file that exists with a different hash stops the run.
//
// Env: VERSION, JAR_LIST (newline-separated jar paths), MODRINTH_TOKEN, CURSEFORGE_TOKEN, CURSEFORGE_API_KEY,
//      MODRINTH_ID, CURSEFORGE_ID, DRY_RUN ("true": plan only).
// Flags: --dry-run    same as DRY_RUN=true (resolves every store id, uploads nothing; needs the tokens)
//        --names-only check the jar names only (offline, no tokens): exactly one runeborn-<loader>-<mc>-<VERSION>.jar
//                     per loader + Minecraft pair

import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import { pathToFileURL } from "node:url";

// Fabric builds need Fabric API. RPG Attribute System (listed as "Remnants | RPG Stats,
// Skills & Progression") is optional on every build and unlocks shrine leveling.
// CurseForge rejects a relation projectID sent as a string, so these stay integers.
export const MODRINTH_DEPS = { fabricApi: "P7dR8mSH", ras: "d85UTOuq" };
export const CURSEFORGE_DEPS = {
  fabricApi: { slug: "fabric-api", projectID: 306612 },
  ras: { slug: "remnants-rpg-stats-skills-progression", projectID: 1079687 },
};
export const LOADERS = { fabric: "Fabric", forge: "Forge", neoforge: "NeoForge" };

export function detect(jar, version) {
  const m = path.basename(jar).match(/^runeborn-(fabric|forge|neoforge)-(\d+\.\d+(?:\.\d+)?)-(.+)\.jar$/);
  if (!m || m[3] !== version) throw new Error("Unexpected release artifact: " + jar);
  return { loader: m[1], gv: m[2] };
}

// One target per jar; two jars for the same loader + Minecraft version stop the run.
export function targetsFor(jars, version) {
  const targets = jars.map((jar) => ({ jar, file: path.basename(jar), ...detect(jar, version) }));
  const seen = new Set();
  for (const t of targets) {
    if (seen.has(t.loader + t.gv)) throw new Error("Duplicate artifact for " + t.loader + " " + t.gv);
    seen.add(t.loader + t.gv);
  }
  return targets;
}

// The legacy Upload API answers with flat rows; tolerate a {data} wrapper or grouped rows.
export function rows(payload) {
  const data = payload?.data ?? payload;
  if (!Array.isArray(data)) return [];
  return data.flatMap((e) =>
    Array.isArray(e?.versions) ? e.versions.map((v) => ({ ...v, gameVersionTypeID: v.gameVersionTypeID ?? e.type })) : [e],
  );
}

const hash = (jar, algorithm) => crypto.createHash(algorithm).update(fs.readFileSync(jar)).digest("hex");

async function getJson(url, headers, what) {
  const res = await fetch(url, { headers });
  if (!res.ok) throw new Error(`${what}: HTTP ${res.status} ${(await res.text()).slice(0, 300)}`);
  return res.json();
}

export async function main(env = process.env, argv = process.argv.slice(2)) {
  const version = env.VERSION;
  if (!version) throw new Error("VERSION is not set");
  const dryRun = env.DRY_RUN === "true" || argv.includes("--dry-run");
  const jars = (env.JAR_LIST || "").split(/\n/).map((s) => s.trim()).filter(Boolean);
  if (!jars.length) throw new Error("JAR_LIST is empty");
  const targets = targetsFor(jars, version);

  if (argv.includes("--names-only")) {
    for (const t of targets) console.log(`${t.file}: ${LOADERS[t.loader]} ${t.gv}`);
    return;
  }
  for (const v of ["MODRINTH_TOKEN", "CURSEFORGE_TOKEN", "CURSEFORGE_API_KEY", "MODRINTH_ID", "CURSEFORGE_ID"]) {
    if (!env[v]) throw new Error("Missing " + v);
  }

  // Release notes: patchnotes/<version>.md, else the changelog.
  const notes = [`patchnotes/${version}.md`, "CHANGELOG.md"].find((f) => fs.existsSync(f));
  const changelog = notes ? fs.readFileSync(notes, "utf8") : `Release ${version}`;

  // ---- Plan: resolve every store id before any upload, so a bad tag, token or game
  // version cannot leave one store published and the other not.
  const mrAuth = { Authorization: env.MODRINTH_TOKEN };
  const mrProject = await getJson(`https://api.modrinth.com/v2/project/${env.MODRINTH_ID}`, mrAuth, "Modrinth project");
  const mrExisting = new Map(
    (await getJson(`https://api.modrinth.com/v2/project/${env.MODRINTH_ID}/version`, mrAuth, "Modrinth versions")).map((v) => [
      v.version_number,
      v,
    ]),
  );
  const mrGameVersions = new Set(
    (await getJson("https://api.modrinth.com/v2/tag/game_version", {}, "Modrinth game versions")).map((v) => v.version),
  );
  const mrLoaders = new Set((await getJson("https://api.modrinth.com/v2/tag/loader", {}, "Modrinth loaders")).map((l) => l.name));

  const cfAuth = { "X-Api-Token": env.CURSEFORGE_TOKEN };
  const cfTypes = rows(await getJson("https://minecraft.curseforge.com/api/game/version-types", cfAuth, "CurseForge version types"));
  const cfVersions = rows(await getJson("https://minecraft.curseforge.com/api/game/versions", cfAuth, "CurseForge game versions"));
  function cfVersion(name, typeSlug) {
    const types = cfTypes.filter((t) => t.slug === typeSlug);
    if (types.length !== 1) throw new Error(`CurseForge version type ${typeSlug}: ${types.length} matches`);
    const hits = cfVersions.filter((v) => v.gameVersionTypeID === types[0].id && v.name === name);
    if (hits.length !== 1) throw new Error(`CurseForge ${typeSlug} / ${name}: ${hits.length} matches`);
    return hits[0].id;
  }
  const cfEnvironments = [cfVersion("Client", "environment"), cfVersion("Server", "environment")];
  const cfProject = await getJson(
    `https://api.curseforge.com/v1/mods/${env.CURSEFORGE_ID}`,
    { "x-api-key": env.CURSEFORGE_API_KEY },
    "CurseForge project",
  );
  const cfExisting = new Map();
  for (let index = 0; ; index += 50) {
    const page = await getJson(
      `https://api.curseforge.com/v1/mods/${env.CURSEFORGE_ID}/files?pageSize=50&index=${index}`,
      { "x-api-key": env.CURSEFORGE_API_KEY },
      "CurseForge files",
    );
    for (const file of page.data) cfExisting.set(file.fileName, file);
    if (index + page.data.length >= page.pagination.totalCount || !page.data.length) break;
  }
  console.log(`Modrinth: ${mrProject.title} (${mrProject.slug}), ${mrExisting.size} versions`);
  console.log(`CurseForge: ${cfProject.data.name} (${cfProject.data.slug}), ${cfExisting.size} files`);

  const differing = [];
  const differs = (message) => {
    if (!dryRun || env.PLAN_STRICT === "true") throw new Error(message);
    differing.push(message);
  };
  const plan = targets.map((t) => {
    if (!mrGameVersions.has(t.gv)) throw new Error("Modrinth has no game version " + t.gv);
    if (!mrLoaders.has(t.loader)) throw new Error("Modrinth has no loader " + t.loader);
    const minecraftType = "minecraft-" + t.gv.split(".").slice(0, 2).join("-");
    const sha1 = hash(t.jar, "sha1");
    const mrNumber = `${version}+${t.loader}-${t.gv}`;
    const mrOld = mrExisting.get(mrNumber);
    if (mrOld && !mrOld.files.some((f) => f.primary && f.hashes.sha1 === sha1)) {
      // A dry run of a version that is already out rebuilds jars that can differ byte for byte; report it, since a
      // real run would stop here. A real release needs a new version number.
      differs("Existing Modrinth version differs; inspect before retry: " + mrNumber);
    }
    const cfOld = cfExisting.get(t.file);
    if (cfOld && !cfOld.hashes.some((h) => h.algo === 1 && h.value === sha1)) {
      differs("Existing CurseForge file differs; inspect before retry: " + cfOld.id);
    }
    return {
      ...t,
      sha1,
      mrNumber,
      mrDone: !!mrOld,
      cfDone: !!cfOld,
      name: `Runeborn ${version} · ${LOADERS[t.loader]} · ${t.gv}`,
      cfGameVersions: [cfVersion(t.gv, minecraftType), cfVersion(LOADERS[t.loader], "modloader"), ...cfEnvironments],
    };
  });
  for (const p of plan) {
    console.log(
      `plan ${p.file}: CurseForge ${p.cfDone ? "exists" : "upload " + JSON.stringify(p.cfGameVersions)}, ` +
        `Modrinth ${p.mrDone ? "exists" : "upload " + p.mrNumber}, sha1=${p.sha1}`,
    );
  }
  if (dryRun) {
    for (const message of differing) console.log("::warning::" + message + " (a real run stops here; release a new version)");
    console.log("Dry run: every target resolved, nothing uploaded.");
    return;
  }

  // ---- CurseForge first: it is the store that rejects malformed metadata.
  for (const p of plan) {
    if (p.cfDone) {
      console.log("CurseForge skip (verified exists)", p.file);
      continue;
    }
    const projects = [{ ...CURSEFORGE_DEPS.ras, type: "optionalDependency" }];
    if (p.loader === "fabric") projects.unshift({ ...CURSEFORGE_DEPS.fabricApi, type: "requiredDependency" });
    const meta = {
      changelog,
      changelogType: "markdown",
      displayName: p.name,
      gameVersions: p.cfGameVersions,
      releaseType: "release",
      relations: { projects },
    };
    const form = new FormData();
    form.append("metadata", JSON.stringify(meta));
    form.append("file", new Blob([fs.readFileSync(p.jar)]), p.file);
    const res = await fetch(`https://minecraft.curseforge.com/api/projects/${env.CURSEFORGE_ID}/upload-file`, {
      method: "POST",
      headers: { "X-Api-Token": env.CURSEFORGE_TOKEN },
      body: form,
    });
    const text = await res.text();
    if (!res.ok) throw new Error("CurseForge " + res.status + " " + text.slice(0, 500));
    console.log("CurseForge OK", JSON.parse(text).id, p.name);
  }

  // ---- Modrinth
  for (const p of plan) {
    if (p.mrDone) {
      console.log("Modrinth skip (verified exists)", p.mrNumber);
      continue;
    }
    const dependencies = [{ project_id: MODRINTH_DEPS.ras, dependency_type: "optional" }];
    if (p.loader === "fabric") dependencies.unshift({ project_id: MODRINTH_DEPS.fabricApi, dependency_type: "required" });
    const body = {
      name: p.name,
      version_number: p.mrNumber,
      changelog,
      dependencies,
      game_versions: [p.gv],
      version_type: "release",
      loaders: [p.loader],
      featured: false,
      status: "listed",
      project_id: env.MODRINTH_ID,
      file_parts: ["file_0"],
      primary_file: "file_0",
    };
    const form = new FormData();
    form.append("data", JSON.stringify(body));
    form.append("file_0", new Blob([fs.readFileSync(p.jar)]), p.file);
    const res = await fetch("https://api.modrinth.com/v2/version", {
      method: "POST",
      headers: { Authorization: env.MODRINTH_TOKEN },
      body: form,
    });
    const text = await res.text();
    if (!res.ok) throw new Error("Modrinth " + res.status + " " + text.slice(0, 500));
    console.log("Modrinth OK", JSON.parse(text).id, p.mrNumber);
  }
}

if (import.meta.url === pathToFileURL(process.argv[1] || "").href) {
  main().catch((e) => {
    console.error(e);
    process.exit(1);
  });
}
