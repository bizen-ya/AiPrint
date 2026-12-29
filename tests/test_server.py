"""Le service entier, avec un faux moteur qui rend une petite image."""
import os
from collections import deque
import re
import stat
import sys
import tempfile
import threading
import time
import unittest
from pathlib import Path

folder = Path(tempfile.mkdtemp())
(folder / "code").write_text("abcd-efgh-ijkl-mnop\n")
engine = folder / "moteur"
engine.write_text(f"""#!{sys.executable}
import os, sys, time
a = sys.argv
prompt = a[a.index("--prompt") + 1]
gpu = os.environ.get("GGML_VK_VISIBLE_DEVICES") != ""
if "lent" in prompt: time.sleep(60)
if "casse" in prompt or ("gpu-en-panne" in prompt and gpu): sys.exit(3)
photo = open(a[a.index("--ref-image") + 1], "rb").read() if "--ref-image" in a else b""
open(a[a.index("--output") + 1], "wb").write(b"\\x89PNG" + (a[a.index("--width") + 1] + "x" + a[a.index("--height") + 1] + prompt).encode() + photo)
""")
engine.chmod(engine.stat().st_mode | stat.S_IEXEC)
os.environ |= {"AIPRINT_CODE_FILE": str(folder / "code"), "AIPRINT_ENGINE": str(engine),
               "AIPRINT_WORK_DIR": str(folder / "travail"), "AIPRINT_MAX_QUEUE": "2",
               "AIPRINT_ROOM_CHECK": "0.05", "AIPRINT_MEMINFO": str(folder / "meminfo"), "AIPRINT_DRM_DIR": str(folder / "drm")}
sys.path.insert(0, str(Path(__file__).parent.parent))

from fastapi.testclient import TestClient  # noqa: E402

from server import config, prompts  # noqa: E402
from server.main import app, manager  # noqa: E402

OK = {"Authorization": "Bearer ABCD EFGH-ijkl-mnop"}


class ServerTest(unittest.TestCase):
    def setUp(self):
        self.client = TestClient(app)
        self.client.__enter__()
        self.addCleanup(self.client.__exit__, None, None, None)

    def ask(self, text, **more):
        return self.client.post("/api/images", json={"description": text, **more}, headers=OK)

    def wait(self, id, *states):
        for _ in range(100):
            job = self.client.get(f"/api/images/{id}", headers=OK).json()
            if job["state"] in states:
                return job
            time.sleep(0.05)
        self.fail(job)

    def test_code_is_required(self):
        self.assertEqual(self.client.get("/api/health").status_code, 200)
        for headers in ({}, {"Authorization": "Bearer faux"}, {"Authorization": "Bearer é".encode()}):
            self.assertEqual(self.client.get("/api/access", headers=headers).status_code, 401)
            self.assertEqual(self.client.post("/api/images", json={"description": "x"}, headers=headers).status_code, 401)
        self.assertEqual(self.client.get("/api/access", headers=OK).status_code, 200)

    def test_image(self):
        answer = self.ask("un chat", style="gravure")
        self.assertEqual(answer.status_code, 202)
        id = answer.json()["id"]
        self.wait(id, "done")
        image = self.client.get(f"/api/images/{id}/image", headers=OK)
        self.assertEqual(image.headers["content-type"], "image/png")
        self.assertIn(b"woodcut", image.content)
        self.assertIn("un chat".encode(), image.content)
        self.assertEqual(self.client.get(f"/api/images/{id}/image").status_code, 401)
        self.assertEqual(self.client.delete(f"/api/images/{id}", headers=OK).status_code, 204)
        self.assertEqual(self.client.get(f"/api/images/{id}", headers=OK).status_code, 404)

    def test_other_services_come_first(self):
        gauge = folder / "drm/card1/device/gpu_busy_percent"
        gauge.parent.mkdir(parents=True)
        meminfo = folder / "meminfo"
        self.addCleanup(meminfo.unlink)
        self.addCleanup(gauge.unlink)
        gauge.write_text("95\n")
        meminfo.write_text("MemTotal: 13000000 kB\nMemAvailable: 9000000 kB\n")
        first, second = self.ask("a").json()["id"], self.ask("b").json()["id"]
        time.sleep(0.4)
        self.wait(first, "waiting")
        gauge.write_text("0\n")
        meminfo.write_text("MemTotal: 13000000 kB\nMemAvailable: 3000000 kB\n")
        time.sleep(0.4)
        self.wait(first, "waiting")
        self.client.delete(f"/api/images/{first}", headers=OK)
        meminfo.write_text("MemTotal: 13000000 kB\nMemAvailable: 9000000 kB\n")
        self.wait(second, "done")
        self.wait(first, "cancelled")

    def test_activity(self):
        self.assertEqual(self.client.get("/api/activity").status_code, 401)
        tablet = {**OK, "X-AiPrint-Device": "Tablette A9"}
        ids = [self.client.post("/api/images", json={"description": "un secret", "style": s}, headers=tablet).json()["id"] for s in ("fresque", "trait")]
        now = self.client.get("/api/activity", headers=OK)
        self.assertNotIn("secret", now.text)
        self.assertNotIn(ids[0], now.text)  # avec le numéro, on pourrait lire le dessin d'un autre
        now = now.json()
        lines = [now["running"]] * bool(now["running"]) + now["waiting"]
        self.assertEqual([(l["kind"], l["device"]) for l in lines][-1], ("vignette", "Tablette A9"))
        self.assertEqual([d["name"] for d in now["devices"]], ["Tablette A9"])
        for id in ids:
            self.wait(id, "done")
        time.sleep(0.1)
        now = self.client.get("/api/activity", headers=OK).json()
        self.assertEqual((now["running"], now["waiting"]), (None, []))
        self.assertEqual([f["kind"] for f in now["finished"][:2]], ["vignette", "fresque"])

    def test_waits_for_a_busy_intel_card(self):
        gauge = folder / "drm/card2/device/hwmon/hwmon3/energy1_input"
        gauge.parent.mkdir(parents=True)
        self.addCleanup(gauge.unlink)
        watts, stop = [190], threading.Event()

        def count():  # un compteur en microjoules, comme celui du pilote
            joules, last = 5e9, time.monotonic()
            while not stop.wait(0.005):
                now = time.monotonic()
                joules, last = joules + watts[0] * 1e6 * (now - last), now
                part = gauge.with_name("part")
                part.write_text(f"{int(joules)}\n")
                part.replace(gauge)
        gauge.write_text("5000000000\n")
        thread = threading.Thread(target=count)
        thread.start()
        try:
            id = self.ask("a").json()["id"]
            time.sleep(0.6)
            self.wait(id, "waiting")
            self.assertEqual(self.client.get("/api/activity", headers=OK).json()["reason"], "gpu")
            watts[0] = 38
            self.wait(id, "done")
        finally:
            stop.set()
            thread.join()

    def test_every_style(self):
        for style in prompts.STYLES:
            id = self.ask("un chat", style=style).json()["id"]
            self.wait(id, "done")

    def test_wide_fresco(self):
        id = self.ask("dragons", style="fresque").json()["id"]
        self.wait(id, "done")
        self.assertIn(b"1536x384", self.client.get(f"/api/images/{id}/image", headers=OK).content)

    def test_frescoes_all_differ(self):
        source = (Path(__file__).parent.parent / "android/app/src/main/java/org/bizen/aiprint/kids/Fresco.java").read_text()
        worlds = re.findall(r'new World\("[^"]+", "[^"]+", "([^"]+)"', source)
        self.assertEqual(len(worlds), 18)
        both = f"on the left, {worlds[0]}; on the right, {worlds[3]}; in the middle, a happy child waves, with hills and stars behind"
        for age in prompts.AGES:
            for wish in worlds + [both]:
                texts = [prompts.build(wish, "fresque", age, seed) for seed in range(20)]
                self.assertGreater(len(set(texts)), 17)
                self.assertNotIn("on the left", "".join(texts))
        self.assertEqual(prompts.build(both, "fresque", 6, 5), prompts.build(both, "fresque", 6, 5))
        for seed in range(20):  # les deux thèmes sont toujours là
            text = prompts.build(both, "fresque", 3, seed)
            self.assertRegex(text, "dragon|wizard|princess")
            self.assertRegex(text, "dolphin|turtle|fish|octopus|mermaid")
        # À 3 ans, deux personnages nommés au singulier : un pluriel ramène une foule.
        for wish in worlds + [both]:
            for seed in range(20):
                self.assertEqual(len(re.findall("one big friendly|Santa Claus", prompts.fresco(wish, 3, seed))), 2)
        self.assertEqual(prompts.single("friendly little dinosaurs"), "one big friendly dinosaur")
        self.assertEqual(prompts.single("cheerful children dressed as pirates"), "one big friendly child dressed as a pirate")

    def test_nothing_childish_for_older_ones(self):
        source = (Path(__file__).parent.parent / "android/app/src/main/java/org/bizen/aiprint/kids/Fresco.java").read_text()
        for wish in re.findall(r'new World\("[^"]+", "[^"]+", "([^"]+)"', source):
            self.assertEqual(sum(k in wish for k in prompts.TEENS), 1, wish)
            for seed in range(20):
                text = prompts.build(wish, "fresque", 9, seed)
                self.assertNotRegex(text, r"\b(cute|friendly|smiling|cheerful|little|children|warrior|knight|combat|armor|soldier|archer|mission|duel|siege|gun|sword|weapon|fight|hero|team|skull|mermaid)\b")
                self.assertIn("Setting: ", text)

    def test_older_ones_never_see_the_same_ideas_in_a_row(self):
        recent, texts = deque(maxlen=400), []
        wish = "friendly little dinosaurs, with palm trees and a volcano"
        for seed in range(8):
            texts.append(prompts.build(wish, "fresque", 9, seed, recent))
        for options in (prompts.VIEWS_TEENS + prompts.PLACED_VIEWS_TEENS, prompts.STORIES_TEENS, prompts.MOODS_TEENS, prompts.HANDS_TEENS,
                        prompts.TEENS["dinosaurs"][1].split("|")):
            used = [o for t in texts for o in options if o.rstrip(".") in t]
            self.assertEqual(len(used), 8)
            self.assertEqual(len(set(used)), 8)

    def test_age(self):
        seen = set()
        for age in (3, 6, 9):
            for style in ("fresque", "coloriage"):
                id = self.ask("dragons", style=style, age=age).json()["id"]
                self.wait(id, "done")
                seen.add(self.client.get(f"/api/images/{id}/image", headers=OK).content)
        self.assertEqual(len(seen), 6)
        self.assertEqual(self.ask("dragons", style="fresque", age=5).status_code, 422)

    def test_character_from_photo(self):
        def send(photo, style="manga", headers=OK):
            return self.client.post(f"/api/characters?style={style}", content=photo, headers=headers)
        photo = b"\xff\xd8\xff" + b"photo" * 100
        id = send(photo).json()["id"]
        self.wait(id, "done")
        image = self.client.get(f"/api/images/{id}/image", headers=OK).content
        self.assertIn(b"manga", image)
        self.assertTrue(image.endswith(photo))
        self.assertEqual(list((folder / "travail").glob("*.jpg")), [])  # la photo n'est pas gardée
        self.assertIsNone(manager.get(id).photo)
        self.assertEqual(send(photo, headers={}).status_code, 401)
        self.assertEqual(send(photo, style="trait").status_code, 422)
        self.assertEqual(send(b"GIF89a").status_code, 422)
        self.assertEqual(send(photo + b"x" * config.MAX_PHOTO).status_code, 413)

    def test_every_character(self):
        for style in prompts.CHARACTERS:
            for seed in range(len(prompts.ANIMALS)):
                self.assertNotIn("{", prompts.character(style, seed))
        self.assertIn("cartoon cat", prompts.character("animal", 1))

    def test_cpu_replaces_a_broken_gpu(self):
        self.wait(self.ask("gpu-en-panne").json()["id"], "done")

    def test_failure(self):
        id = self.ask("casse").json()["id"]
        self.wait(id, "failed")
        self.assertEqual(self.client.get(f"/api/images/{id}/image", headers=OK).status_code, 409)

    def test_queue_and_cancel(self):
        first = self.ask("lent").json()["id"]
        job = self.wait(first, "running")
        self.assertGreater(job["remaining"], 0)
        second, third = self.ask("lent").json()["id"], self.ask("a").json()["id"]
        self.assertEqual(self.ask("b").status_code, 429)
        self.client.delete(f"/api/images/{second}", headers=OK)
        self.client.delete(f"/api/images/{first}", headers=OK)
        self.wait(first, "cancelled")
        self.wait(third, "done")

    def test_bad_requests(self):
        self.assertEqual(self.ask("  ").status_code, 422)
        self.assertEqual(self.ask("x" * 401).status_code, 422)
        self.assertEqual(self.ask("x", style="autre").status_code, 422)


if __name__ == "__main__":
    unittest.main()
