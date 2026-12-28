# Jarvis Sandbox: runs a script from the workspace folder, on the phone.
import hashlib
import importlib.util
import io
import json
import os
import re
import runpy
import shutil
import sys
import traceback
import urllib.request
import zipfile


def _inside(workspace, name):
    root = os.path.realpath(workspace)
    path = os.path.realpath(os.path.join(root, name))
    if not path.startswith(root + os.sep):
        raise ValueError("the file must stay inside the workspace")
    return path


def _fetch(workspace, url, name=None):
    if not url.startswith("https://"):
        raise ValueError("only https links are allowed")
    name = name or url.split("?")[0].rstrip("/").split("/")[-1] or "download.bin"
    path = _inside(workspace, name)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    part = path + ".part"
    req = urllib.request.Request(url, headers={"User-Agent": "Jarvis-Sandbox"})
    with urllib.request.urlopen(req, timeout=60) as r:
        total = int(r.headers.get("Content-Length") or 0)
        if total and total > shutil.disk_usage(workspace).free - 200_000_000:
            raise OSError("not enough free space on the phone")
        done, shown = 0, -10
        with open(part, "wb") as f:
            while True:
                chunk = r.read(262144)
                if not chunk:
                    break
                f.write(chunk)
                done += len(chunk)
                if total and done * 100 // total >= shown + 10:
                    shown = done * 100 // total
                    print(f"downloading {name}: {shown}%", flush=True)
    if total and done != total:
        raise OSError("the download was cut off, try again")
    os.replace(part, path)
    print(f"saved {name} ({done / 1e6:.1f} MB)", flush=True)
    return path


def _install(site, name, seen=None):
    """Installs a pure-Python package from PyPI. Packages with C code cannot be installed on the phone."""
    seen = set() if seen is None else seen
    key = re.sub(r"[-_.]+", "-", name).lower()
    if key in seen:
        return
    seen.add(key)
    if importlib.util.find_spec(key.replace("-", "_")) is not None:
        print(f"{key} is already available", flush=True)
        return
    print(f"installing {key}", flush=True)
    with urllib.request.urlopen(f"https://pypi.org/pypi/{key}/json", timeout=60) as r:
        data = json.load(r)
    wheel = next((f for f in data["urls"] if f["filename"].endswith("py3-none-any.whl")), None)
    if wheel is None:
        raise OSError(f"{key} needs compiled code, so it cannot be installed on the phone")
    os.makedirs(site, exist_ok=True)
    path = os.path.join(site, wheel["filename"])
    urllib.request.urlretrieve(wheel["url"], path)
    with open(path, "rb") as f:
        if hashlib.sha256(f.read()).hexdigest() != wheel["digests"]["sha256"]:
            raise OSError("the package download was damaged, try again")
    with zipfile.ZipFile(path) as z:
        z.extractall(site)
    os.remove(path)
    importlib.invalidate_caches()
    for need in data["info"].get("requires_dist") or []:
        if ";" not in need:
            _install(site, re.match(r"[A-Za-z0-9_.-]+", need).group(0), seen)
    print(f"installed {key}", flush=True)


def _render(workspace, name, frames, total, fps, width, height):
    """Draws frames with make(i) -> PIL image and saves them as an MP4."""
    from java import jclass
    path = _inside(workspace, name)
    width, height = width // 2 * 2, height // 2 * 2
    video = jclass("com.jarvis.app.VideoWriter")(path, width, height, fps)
    shown = -1
    for i in range(total):
        image = frames(i).convert("RGB")
        if image.size != (width, height):
            image = image.resize((width, height))
        video.addFrame(image.tobytes())
        percent = (i + 1) * 100 // total
        if percent != shown:
            shown = percent
            print(f"rendering video: {percent}%", flush=True)
    video.close()
    print(f"saved {name}", flush=True)


def _video_frame(workspace, name, seconds):
    from java import jclass
    from PIL import Image
    reader = jclass("android.media.MediaMetadataRetriever")()
    reader.setDataSource(_inside(workspace, name))
    bitmap = reader.getFrameAtTime(int(seconds * 1_000_000))
    if bitmap is None:
        reader.release()
        raise ValueError("no frame at that time")
    stream = jclass("java.io.ByteArrayOutputStream")()
    bitmap.compress(jclass("android.graphics.Bitmap$CompressFormat").PNG, 100, stream)
    reader.release()
    return Image.open(io.BytesIO(bytes(stream.toByteArray()))).convert("RGB")


def _with_log(log_path, job):
    old = sys.stdout, sys.stderr, sys.stdin
    with open(log_path, "w", encoding="utf-8", buffering=1) as log:
        sys.stdout = sys.stderr = log
        sys.stdin = io.StringIO("")
        try:
            job()
            print("\n[finished]")
            return "ok"
        except SystemExit:
            print("\n[finished]")
            return "ok"
        except BaseException:
            traceback.print_exc()
            return "error"
        finally:
            sys.stdout, sys.stderr, sys.stdin = old


def run(workspace, filename, log_path, site, skills):
    def job():
        os.environ["SKILLS_DIR"] = skills
        folders = [os.path.join(skills, d) for d in os.listdir(skills)] if os.path.isdir(skills) else []
        for folder in [site] + folders + [os.path.join(f, "scripts") for f in folders]:
            if folder not in sys.path:
                sys.path.append(folder)
        path = _inside(workspace, filename)
        os.chdir(workspace)
        if workspace not in sys.path:
            sys.path.insert(0, workspace)
        # forget modules from the workspace, so edited files are loaded again
        for key, mod in list(sys.modules.items()):
            if str(getattr(mod, "__file__", "") or "").startswith(workspace):
                del sys.modules[key]
        runpy.run_path(path, run_name="__main__", init_globals={
            "download": lambda url, name=None: _fetch(workspace, url, name),
            "install": lambda name: _install(site, name),
            "render_video": lambda name, make_frame, total, fps=24, width=854, height=480:
                _render(workspace, name, make_frame, total, fps, width, height),
            "video_frame": lambda name, seconds: _video_frame(workspace, name, seconds),
            "progress": lambda percent, text="working": print(f"{text}: {int(percent)}%", flush=True)})
    return _with_log(log_path, job)


def download(workspace, url, name, log_path):
    return _with_log(log_path, lambda: _fetch(workspace, url, name or None))
