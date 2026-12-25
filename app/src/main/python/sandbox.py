# Jarvis Sandbox: runs a script from the workspace folder, on the phone.
import io
import os
import runpy
import shutil
import sys
import traceback
import urllib.request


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


def run(workspace, filename, log_path):
    def job():
        path = _inside(workspace, filename)
        os.chdir(workspace)
        if workspace not in sys.path:
            sys.path.insert(0, workspace)
        # forget modules from the workspace, so edited files are loaded again
        for key, mod in list(sys.modules.items()):
            if str(getattr(mod, "__file__", "") or "").startswith(workspace):
                del sys.modules[key]
        runpy.run_path(path, run_name="__main__", init_globals={
            "download": lambda url, name=None: _fetch(workspace, url, name)})
    return _with_log(log_path, job)


def download(workspace, url, name, log_path):
    return _with_log(log_path, lambda: _fetch(workspace, url, name or None))
