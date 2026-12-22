#!/usr/bin/env python3
"""Plays one Minecraft version and loader for real, with Remnants Minimap installed.

Runs the in-game self-test on a server, opens its world in a client with the scripted walkthrough
(RUNEBORN_UITEST), types a new shrine name on the keyboard, and checks that a kindled shrine is marked on the map and
that the marker follows the new name. Leaves the screenshots in --out.

Needs a display (Xvfb is enough), xdotool and ImageMagick, and a Minimap jar for the same version and loader. Used by
.github/workflows/client-test.yml:
  python3 scripts/client_test.py --minecraft 1.21.1 --loader neoforge --minimap minimap.jar --out shots
"""
import argparse
import base64
import os
import pathlib
import re
import shutil
import signal
import subprocess
import sys
import time

ROOT = pathlib.Path(__file__).resolve().parent.parent
NAME = "Home of Embers"
# Also printed to the log, for whoever can read the log but not the attachments.
PRINTED = ("08_shrine_travel", "15_codex_shrines", "18_shrine_rest", "19_rename", "20_renamed", "21_minimap")


class Failed(Exception):
    pass


class Game:
    """One Gradle run task, with its output in a file."""

    def __init__(self, workspace, task, log, extra=(), **env):
        self.log = log
        init = ROOT / "build" / "client-test.init.gradle"
        init.parent.mkdir(exist_ok=True)
        init.write_text("""
allprojects { afterEvaluate { tasks.matching { it.name == 'runClient' && it instanceof JavaExec }.configureEach {
    // Loom starts a hidden display of its own on CI, where nothing can type.
    if (it.hasProperty('useXvfb')) { it.useXvfb = false }
} } }
""")
        self.out = open(log, "w")
        self.process = subprocess.Popen(["./gradlew", "--no-daemon", "--console=plain", "-I", str(init), *extra, task], cwd=workspace,
                                        stdout=self.out, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
                                        env=dict(os.environ, **env), start_new_session=True)

    def text(self):
        return pathlib.Path(self.log).read_text(errors="replace")

    def wait(self, pattern, seconds, what):
        end = time.time() + seconds
        while time.time() < end:
            stopped = self.process.poll() is not None
            match = re.search(pattern, self.text())
            if match:
                return match
            if stopped:
                raise Failed(f"{what}: the game stopped (exit {self.process.returncode})")
            time.sleep(0.5)
        raise Failed(f"{what}: not seen within {seconds} s")

    def stop(self, seconds):
        try:
            self.process.wait(seconds)
        except subprocess.TimeoutExpired:
            pass
        for sig in (signal.SIGTERM, signal.SIGKILL):
            try:
                os.killpg(self.process.pid, sig)
                self.process.wait(20)
            except (ProcessLookupError, subprocess.TimeoutExpired):
                pass
        self.out.close()


def x(*args):
    subprocess.run(["xdotool", *args], check=False)


def focus():
    # xdotool's own search misses the 26.3 window.
    tree = subprocess.run(["xwininfo", "-root", "-tree"], capture_output=True, text=True).stdout
    found = re.search(r'(0x[0-9a-f]+) "Minecraft.* [0-9]+\.[0-9]', tree)
    if not found:
        raise Failed("no game window on the display")
    x("windowactivate", "--sync", found.group(1))


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--minecraft", required=True)
    p.add_argument("--loader", required=True)
    p.add_argument("--minimap", required=True)
    p.add_argument("--out", required=True)
    p.add_argument("--minimap-properties", help="Minimap's gradle.properties: the client runs on the loader versions it needs")
    a = p.parse_args()
    workspace = ROOT / a.minecraft
    out = pathlib.Path(a.out).resolve()
    out.mkdir(parents=True, exist_ok=True)
    label = f"{a.minecraft}-{a.loader}"
    server_dir = workspace / a.loader / "runs" / "server"
    client_dir = workspace / a.loader / "runs" / "client"
    server_dir.mkdir(parents=True, exist_ok=True)
    (server_dir / "eula.txt").write_text("eula=true\n")
    (server_dir / "server.properties").write_text("online-mode=false\nserver-port=25571\nlevel-seed=42\nmax-tick-time=-1\n"
                                                  "view-distance=6\nsimulation-distance=4\ngamemode=creative\n")
    game = None
    try:
        game = Game(workspace, f":{a.loader}:runServer", out / f"{label}-server.log", RUNEBORN_SELFTEST="1")
        print(game.wait(r"RUNEBORN SELFTEST PASSED \(\d+ checks\)", 1200, "server self-test").group(0), flush=True)
        game.stop(90)

        (client_dir / "saves").mkdir(parents=True, exist_ok=True)
        shutil.copytree(server_dir / "world", client_dir / "saves" / "uitest")
        (client_dir / "mods").mkdir(exist_ok=True)
        shutil.copy(a.minimap, client_dir / "mods")
        (client_dir / "options.txt").write_text("onboardAccessibility:false\ntutorialStep:none\npauseOnLostFocus:false\n"
                                                "renderDistance:6\nguiScale:2\nsoundCategory_master:0.0\nnarrator:0\n")
        extra = []
        if a.minimap_properties:
            for line in pathlib.Path(a.minimap_properties).read_text().splitlines():
                if re.match(r"(fabric_loader_version|fabric_version|neoforge_version)=", line):
                    extra.append("-P" + line.strip())
        game = Game(workspace, f":{a.loader}:runClient", out / f"{label}-client.log", extra, RUNEBORN_UITEST="1")
        game.wait(r"\[uitest\] rename box open", 1200, "walkthrough reaches the rename box")
        first = game.wait(r'\[uitest\] kindled "(.+)" marker "(.+)"', 5, "kindled shrine")
        if first.group(1) != first.group(2):
            raise Failed(f"kindling did not mark the map: {first.group(0)}")
        print("ok: kindling marks the shrine on the map as", first.group(2), flush=True)
        focus()
        x("key", "ctrl+a")
        time.sleep(0.5)
        x("type", "--delay", "60", NAME)
        time.sleep(1)
        subprocess.run(["import", "-window", "root", str(out / f"{label}-typed.png")], check=False)
        x("key", "Return")
        renamed = game.wait(r'\[uitest\] renamed "(.*)" marker "(.*)" server "(.*)"', 120, "renamed shrine")
        if renamed.groups() != (NAME, NAME, NAME):
            raise Failed(f"the new name did not reach everything: {renamed.group(0)}")
        print("ok: typing a name renames the shrine on the server, in the menu and on the map", flush=True)
        game.wait(r"RUNEBORN UITEST DONE", 60, "walkthrough ends")
        game.stop(60)
        problem = re.search(r".*can't show shrine markers.*", game.text())
        if problem:
            raise Failed(problem.group(0))
    except Failed as e:
        print("FAILED:", e)
        subprocess.run(["import", "-window", "root", str(out / f"{label}-failed.png")], check=False)
        if game:
            game.stop(1)
        for log in sorted(out.glob(f"{label}-*.log")):
            print(f"--- end of {log.name}")
            print("\n".join(log.read_text(errors="replace").splitlines()[-80:]))
        return 1
    finally:
        for png in sorted((client_dir / "screenshots").glob("runeborn_*.png")):
            shutil.copy(png, out / f"{label}-{png.name}")
        for png in sorted(out.glob(f"{label}-*.png")):
            if png.stem.endswith(("typed", "failed") + PRINTED):
                small = png.with_suffix(".jpg")
                subprocess.run(["convert", str(png), "-resize", "960x", "-quality", "70", str(small)], check=False)
                if small.exists():
                    print(f"picture {small.name} {base64.b64encode(small.read_bytes()).decode()}", flush=True)
    print(f"{label}: passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
