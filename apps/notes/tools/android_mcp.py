#!/usr/bin/env python3
"""
Universal zero-dependency Python 3.9+ Local MCP stdio server for ANY Android
Gradle project under /Users/moss/code (or any explicit project_dir).

Auto-discovers Gradle roots, Android application modules, applicationIds,
optional Rust skip/rebuild flags (-PskipRust / -PrebuildRust), built APKs,
and launcher activities (including activity-alias entries via `cmd package`).

Usage in Gemini Desktop (Local MCP):
    Server Name: Android Dev
    Command: /usr/bin/python3 /Users/moss/code/Notes/tools/android_mcp.py
"""

import base64
import json
import os
import re
import subprocess
import sys
import time
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

DEFAULT_PROJECTS_ROOT = Path("/Users/moss/code")
DEFAULT_SCREENSHOT_DIR = Path("/Users/moss/code/Notes/build/mcp-screenshots")

ANDROID_HOME = "/opt/homebrew/share/android-commandlinetools"
ADB = f"{ANDROID_HOME}/platform-tools/adb"
ANDROID_NDK_HOME = f"{ANDROID_HOME}/ndk/27.1.12297006"
JAVA_HOME_CANDIDATES = (
    "/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home",
    "/opt/homebrew/opt/openjdk@21",
)

SUPPORTED_PROTOCOLS = (
    "2025-11-25",
    "2025-06-18",
    "2025-03-26",
    "2024-11-05",
)
MAX_OUTPUT_CHARS = 16000
IGNORED_DIR_NAMES = {
    ".git",
    ".gradle",
    ".local-research",
    "build",
    "node_modules",
    "target",
    "target-android",
}
APP_ID_RE = re.compile(r'applicationId\s*(?:=\s*)?["\']([^"\']+)["\']')
APP_PLUGIN_RE = re.compile(r'com\.android\.application')
INCLUDE_MODULE_RE = re.compile(r'["\']:([A-Za-z0-9_.:-]+)["\']')


def _build_env() -> Dict[str, str]:
    env = dict(os.environ)
    java_home = env.get("JAVA_HOME")
    if not java_home or not Path(java_home, "bin/java").exists():
        for candidate in JAVA_HOME_CANDIDATES:
            if Path(candidate, "bin/java").exists():
                java_home = candidate
                break
    if java_home:
        env["JAVA_HOME"] = java_home
    env.setdefault("ANDROID_HOME", ANDROID_HOME)
    env.setdefault("ANDROID_SDK_ROOT", ANDROID_HOME)
    if Path(ANDROID_NDK_HOME).exists():
        env.setdefault("ANDROID_NDK_HOME", ANDROID_NDK_HOME)
    home = str(Path.home())
    extra_paths = [
        f"{java_home}/bin" if java_home else "",
        f"{ANDROID_HOME}/platform-tools",
        f"{home}/.cargo/bin",
        "/opt/homebrew/opt/rustup/bin",
        "/opt/homebrew/bin",
        "/usr/local/bin",
        "/usr/bin",
        "/bin",
    ]
    current_path = env.get("PATH", "")
    merged = [p for p in extra_paths if p] + ([current_path] if current_path else [])
    env["PATH"] = ":".join(merged)
    return env


def _tail(text: str, limit: int = MAX_OUTPUT_CHARS) -> str:
    if len(text) <= limit:
        return text
    return f"... (truncated {len(text) - limit} leading chars) ...\n" + text[-limit:]


def _run_cmd(
    cmd: List[str],
    cwd: Optional[Path] = None,
    timeout: int = 300,
) -> Tuple[int, str, str]:
    proc = subprocess.run(
        cmd,
        cwd=str(cwd) if cwd else None,
        env=_build_env(),
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=timeout,
    )
    return proc.returncode, proc.stdout, proc.stderr


def _adb_prefix(device_serial: Optional[str]) -> List[str]:
    return [ADB, "-s", str(device_serial)] if device_serial else [ADB]


def _text_result(text: str, is_error: bool = False) -> Dict[str, Any]:
    return {"content": [{"type": "text", "text": text}], "isError": is_error}


def _read_text_safe(path: Path) -> str:
    try:
        return path.read_text(encoding="utf-8", errors="replace")
    except OSError:
        return ""


def _parse_gradle_modules(project_dir: Path) -> List[str]:
    settings_file = None
    for name in ("settings.gradle.kts", "settings.gradle"):
        cand = project_dir / name
        if cand.exists():
            settings_file = cand
            break
    if not settings_file:
        return []
    text = _read_text_safe(settings_file)
    modules: List[str] = []
    for match in re.finditer(r'\binclude\s*\(([^)]*)\)|\binclude\s+([^\n]+)', text):
        chunk = match.group(1) or match.group(2) or ""
        for mod in INCLUDE_MODULE_RE.findall(chunk):
            if mod not in modules:
                modules.append(mod)
    return modules


def _find_apks(module_dir: Path, variant: str) -> List[Path]:
    apk_root = module_dir / "build/outputs/apk"
    if not apk_root.exists():
        return []
    variant_lower = variant.lower()
    all_apks = [p for p in apk_root.rglob("*.apk") if p.is_file()]
    matching = [
        p for p in all_apks
        if variant_lower in p.relative_to(apk_root).as_posix().lower()
    ]
    pool = matching or all_apks
    pool.sort(key=lambda p: p.stat().st_mtime, reverse=True)
    return pool


def _inspect_project(project_dir: Path) -> Optional[Dict[str, Any]]:
    if not project_dir.is_dir():
        return None
    has_gradle = (
        (project_dir / "gradlew").exists()
        or (project_dir / "settings.gradle.kts").exists()
        or (project_dir / "settings.gradle").exists()
    )
    if not has_gradle:
        return None

    modules_info: List[Dict[str, Any]] = []
    candidate_modules = _parse_gradle_modules(project_dir)
    if not candidate_modules:
        candidate_modules = [
            child.name
            for child in sorted(project_dir.iterdir())
            if child.is_dir() and child.name not in IGNORED_DIR_NAMES
        ]

    for mod in candidate_modules:
        mod_dir = project_dir / mod.replace(":", "/")
        gradle_file = None
        for name in ("build.gradle.kts", "build.gradle"):
            cand = mod_dir / name
            if cand.exists():
                gradle_file = cand
                break
        if not gradle_file:
            continue
        content = _read_text_safe(gradle_file)
        if not APP_PLUGIN_RE.search(content):
            continue
        app_id_match = APP_ID_RE.search(content)
        if not app_id_match:
            continue
        apks = _find_apks(mod_dir, "debug")
        modules_info.append({
            "module": f":{mod}",
            "application_id": app_id_match.group(1),
            "supports_skip_rust": "skipRust" in content,
            "supports_rebuild_rust": "rebuildRust" in content,
            "latest_debug_apk": str(apks[0]) if apks else None,
        })

    if not modules_info:
        return None
    return {
        "name": project_dir.name,
        "path": str(project_dir),
        "has_gradlew": (project_dir / "gradlew").exists(),
        "app_modules": modules_info,
    }


def _discover_projects(root_dir: Path = DEFAULT_PROJECTS_ROOT) -> List[Dict[str, Any]]:
    if not root_dir.is_dir():
        return []
    found: List[Dict[str, Any]] = []
    for child in sorted(root_dir.iterdir()):
        if child.name.startswith(".") or child.name in IGNORED_DIR_NAMES:
            continue
        info = _inspect_project(child)
        if info:
            found.append(info)
    return found


def _resolve_project(project_ref: str) -> Tuple[Optional[Dict[str, Any]], Optional[str]]:
    if not project_ref:
        return None, "Missing required argument 'project' (e.g. 'Notes', 'Calendar', 'Todo-reminders', or an absolute path)."
    ref_path = Path(project_ref).expanduser()
    if ref_path.is_absolute() and ref_path.exists():
        info = _inspect_project(ref_path)
        if info:
            return info, None
        return None, f"{ref_path} is not a recognized Android Gradle application project."

    projects = _discover_projects(DEFAULT_PROJECTS_ROOT)
    lower = project_ref.strip().lower()
    for proj in projects:
        if proj["name"].lower() == lower:
            return proj, None
    available = ", ".join(p["name"] for p in projects) or "(none)"
    return None, f"Project '{project_ref}' not found under {DEFAULT_PROJECTS_ROOT}. Available: {available}"


def _resolve_module(proj: Dict[str, Any], requested_module: Optional[str]) -> Tuple[Optional[Dict[str, Any]], Optional[str]]:
    mods: List[Dict[str, Any]] = proj["app_modules"]
    if requested_module:
        norm = requested_module.strip()
        if not norm.startswith(":"):
            norm = f":{norm}"
        for m in mods:
            if m["module"].lower() == norm.lower():
                return m, None
        avail = ", ".join(m["module"] for m in mods)
        return None, f"Module '{requested_module}' not found in {proj['name']}. Available: {avail}"

    proj_lower = proj["name"].lower()
    for m in mods:
        if m["module"].lstrip(":").lower() == proj_lower:
            return m, None
    non_aux = [
        m for m in mods
        if m["module"].lstrip(":").lower() not in ("sample", "wear", "demo", "benchmark")
    ]
    return (non_aux[0] if non_aux else mods[0]), None


def _variant_cap(variant: str) -> str:
    return variant[:1].upper() + variant[1:] if variant else "Debug"


def _resolve_launch_component(adb: List[str], package_name: str, explicit_activity: Optional[str]) -> Optional[str]:
    if explicit_activity:
        if "/" in explicit_activity:
            return explicit_activity
        if explicit_activity.startswith("."):
            return f"{package_name}/{explicit_activity}"
        return f"{package_name}/.{explicit_activity}"
    code, out, _ = _run_cmd(
        adb + ["shell", "cmd", "package", "resolve-activity", "--brief", package_name],
        timeout=15,
    )
    if code == 0:
        for line in reversed(out.strip().splitlines()):
            line = line.strip()
            if "/" in line and not line.startswith("priority="):
                return line
    return None


def _launch_app(adb: List[str], package_name: str, explicit_activity: Optional[str]) -> Tuple[int, str]:
    component = _resolve_launch_component(adb, package_name, explicit_activity)
    if component:
        code, out, err = _run_cmd(adb + ["shell", "am", "start", "-n", component], timeout=30)
        return code, f"component={component}\n{(out + err).strip()}"
    code, out, err = _run_cmd(
        adb + ["shell", "monkey", "-p", package_name, "-c", "android.intent.category.LAUNCHER", "1"],
        timeout=30,
    )
    return code, f"fallback=monkey\n{(out + err).strip()}"


def _tool_list_projects(args: Dict[str, Any]) -> Dict[str, Any]:
    root = Path(args["root_dir"]).expanduser() if args.get("root_dir") else DEFAULT_PROJECTS_ROOT
    projects = _discover_projects(root)
    return _text_result(json.dumps({"root_dir": str(root), "projects": projects}, ensure_ascii=False, indent=2))


def _tool_adb_devices(_args: Dict[str, Any]) -> Dict[str, Any]:
    code, out, err = _run_cmd([ADB, "devices", "-l"], timeout=20)
    combined = (out + ("\n" + err if err else "")).strip()
    return _text_result(combined or "(no output)", is_error=(code != 0))


def _tool_build_and_test(args: Dict[str, Any]) -> Dict[str, Any]:
    proj, err = _resolve_project(str(args.get("project", "")))
    if err or proj is None:
        return _text_result(err or "Project not found", is_error=True)
    mod, err = _resolve_module(proj, args.get("module"))
    if err or mod is None:
        return _text_result(err or "Module not found", is_error=True)

    proj_dir = Path(proj["path"])
    gradlew = proj_dir / "gradlew"
    if not gradlew.exists():
        return _text_result(f"gradlew not found in {proj_dir}", is_error=True)

    variant = str(args.get("variant") or "debug").strip()
    variant_cap = _variant_cap(variant)
    run_tests = bool(args.get("run_tests", True))
    rebuild_rust = bool(args.get("rebuild_rust", False))
    skip_rust = args.get("skip_rust")
    if skip_rust is None:
        skip_rust = bool(mod["supports_skip_rust"]) and not rebuild_rust
    else:
        skip_rust = bool(skip_rust)

    cmd = [str(gradlew)]
    module_name = mod["module"]
    if run_tests:
        cmd.append(f"{module_name}:test{variant_cap}UnitTest")
    cmd.append(f"{module_name}:assemble{variant_cap}")
    if rebuild_rust and mod["supports_rebuild_rust"]:
        cmd.append("-PrebuildRust")
    elif skip_rust and mod["supports_skip_rust"]:
        cmd.append("-PskipRust")
    extra_args = args.get("gradle_args") or []
    if isinstance(extra_args, list):
        cmd.extend(str(a) for a in extra_args if str(a).strip())
    cmd.append("--console=plain")

    timeout = 900 if rebuild_rust else 300
    t0 = time.time()
    code, out, stderr = _run_cmd(cmd, cwd=proj_dir, timeout=timeout)
    elapsed = time.time() - t0

    mod_dir = proj_dir / module_name.lstrip(":").replace(":", "/")
    apks = _find_apks(mod_dir, variant)
    apk_info = ""
    if apks:
        size_mb = apks[0].stat().st_size / (1024 * 1024)
        apk_info = f"\nAPK: {apks[0]} ({size_mb:.1f} MB)"

    header = (
        f"Project: {proj['name']} | Module: {module_name} | AppId: {mod['application_id']} | Variant: {variant}\n"
        f"Exit code: {code} | Elapsed: {elapsed:.1f}s{apk_info}\n"
    )
    body = _tail((out + ("\nSTDERR:\n" + stderr if stderr.strip() else "")).strip())
    return _text_result(header + body, is_error=(code != 0))


def _resolve_install_target(args: Dict[str, Any]) -> Tuple[Optional[Path], Optional[str], Optional[str]]:
    variant = str(args.get("variant") or "debug").strip()
    apk_arg = args.get("apk_path")
    pkg_arg = args.get("package_name")

    if args.get("project"):
        proj, err = _resolve_project(str(args["project"]))
        if err or proj is None:
            return None, None, err
        mod, err = _resolve_module(proj, args.get("module"))
        if err or mod is None:
            return None, None, err
        mod_dir = Path(proj["path"]) / mod["module"].lstrip(":").replace(":", "/")
        apk_path = Path(apk_arg).expanduser() if apk_arg else None
        if apk_path is None:
            apks = _find_apks(mod_dir, variant)
            if not apks:
                return None, None, f"No {variant} APK found under {mod_dir / 'build/outputs/apk'}. Run build_and_test first."
            apk_path = apks[0]
        return apk_path, pkg_arg or mod["application_id"], None

    if apk_arg:
        apk_path = Path(apk_arg).expanduser()
        if not apk_path.exists():
            return None, None, f"APK not found: {apk_path}"
        return apk_path, pkg_arg, None

    return None, None, "Provide either 'project' (e.g. 'Calendar', 'Notes', 'Todo-reminders') or 'apk_path'."


def _tool_install_and_launch(args: Dict[str, Any]) -> Dict[str, Any]:
    apk_path, package_name, err = _resolve_install_target(args)
    if err or apk_path is None:
        return _text_result(err or "Failed to resolve APK", is_error=True)
    if not apk_path.exists():
        return _text_result(f"APK not found: {apk_path}", is_error=True)

    serial = args.get("device_serial") or None
    clear_logcat = bool(args.get("clear_logcat", True))
    wait_seconds = max(0.0, min(float(args.get("wait_seconds", 2.0)), 15.0))
    explicit_activity = args.get("activity") or None
    adb = _adb_prefix(serial)

    parts = [f"[target] apk={apk_path} package={package_name or '(unspecified)'}"]
    if clear_logcat:
        _run_cmd(adb + ["logcat", "-c"], timeout=15)

    code, out, stderr = _run_cmd(adb + ["install", "-r", str(apk_path)], timeout=120)
    parts.append(f"[install exit={code}]\n{(out + stderr).strip()}")
    if code != 0:
        return _text_result("\n\n".join(parts), is_error=True)

    pid = ""
    if package_name:
        l_code, l_msg = _launch_app(adb, package_name, explicit_activity)
        parts.append(f"[launch exit={l_code}]\n{l_msg}")
        if l_code != 0:
            return _text_result("\n\n".join(parts), is_error=True)
        if wait_seconds > 0:
            time.sleep(wait_seconds)
        _, pid_out, _ = _run_cmd(adb + ["shell", "pidof", package_name], timeout=15)
        pid = pid_out.strip()
        parts.append(f"[pid] {pid or 'NOT RUNNING'}")

    _, crash_out, _ = _run_cmd(
        adb + ["logcat", "-d", "-s", "AndroidRuntime:E", "FATAL:E", "DEBUG:E"],
        timeout=20,
    )
    crash_text = _tail(crash_out.strip(), 8000)
    parts.append(f"[crash_logs]\n{crash_text if crash_text else '(none)'}")

    has_error = bool(crash_text) or (bool(package_name) and not pid)
    return _text_result("\n\n".join(parts), is_error=has_error)


def _tool_build_install_launch(args: Dict[str, Any]) -> Dict[str, Any]:
    build_res = _tool_build_and_test(args)
    if build_res["isError"]:
        return build_res
    install_res = _tool_install_and_launch(args)
    combined = build_res["content"][0]["text"] + "\n\n---\n\n" + install_res["content"][0]["text"]
    return _text_result(_tail(combined), is_error=install_res["isError"])


def _tool_app_control(args: Dict[str, Any]) -> Dict[str, Any]:
    action = str(args.get("action", "")).strip().lower()
    if action not in ("start", "stop", "restart", "pid", "info"):
        return _text_result("action must be one of: start, stop, restart, pid, info", is_error=True)

    package_name = args.get("package_name") or None
    if not package_name and args.get("project"):
        proj, err = _resolve_project(str(args["project"]))
        if err or proj is None:
            return _text_result(err or "Project not found", is_error=True)
        mod, err = _resolve_module(proj, args.get("module"))
        if err or mod is None:
            return _text_result(err or "Module not found", is_error=True)
        package_name = mod["application_id"]
    if not package_name:
        return _text_result("Provide 'package_name' or 'project'.", is_error=True)

    adb = _adb_prefix(args.get("device_serial") or None)
    if action == "pid":
        _, out, _ = _run_cmd(adb + ["shell", "pidof", package_name], timeout=15)
        pid = out.strip()
        return _text_result(f"{package_name}: {pid or 'NOT RUNNING'}")
    if action == "stop":
        code, out, err = _run_cmd(adb + ["shell", "am", "force-stop", package_name], timeout=15)
        return _text_result((out + err).strip() or f"Stopped {package_name}", is_error=(code != 0))
    if action == "start":
        code, msg = _launch_app(adb, package_name, args.get("activity") or None)
        return _text_result(msg, is_error=(code != 0))
    if action == "restart":
        _run_cmd(adb + ["shell", "am", "force-stop", package_name], timeout=15)
        time.sleep(0.5)
        code, msg = _launch_app(adb, package_name, args.get("activity") or None)
        time.sleep(1.5)
        _, pid_out, _ = _run_cmd(adb + ["shell", "pidof", package_name], timeout=15)
        return _text_result(f"{msg}\n[pid] {pid_out.strip() or 'NOT RUNNING'}", is_error=(code != 0))

    code, out, err = _run_cmd(adb + ["shell", "dumpsys", "package", package_name], timeout=20)
    keep = [
        ln for ln in out.splitlines()
        if any(k in ln for k in ("versionName=", "versionCode=", "firstInstallTime=", "lastUpdateTime=", "targetSdk="))
    ]
    text = "\n".join(keep[:20]) if keep else (out + err).strip()
    return _text_result(_tail(text or f"Package not found: {package_name}"), is_error=(code != 0))


def _tool_get_crash_logs(args: Dict[str, Any]) -> Dict[str, Any]:
    max_lines = max(10, min(int(args.get("max_lines", 150)), 500))
    adb = _adb_prefix(args.get("device_serial") or None)
    code, out, err = _run_cmd(
        adb + ["logcat", "-d", "-s", "AndroidRuntime:E", "FATAL:E", "DEBUG:E"],
        timeout=20,
    )
    if code != 0:
        return _text_result((out + err).strip() or "adb logcat failed", is_error=True)
    lines = out.strip().splitlines()
    if not lines:
        return _text_result("(no crash logs)")
    if len(lines) > max_lines:
        lines = [f"... ({len(lines) - max_lines} earlier lines omitted) ..."] + lines[-max_lines:]
    return _text_result(_tail("\n".join(lines)))


def _tool_get_logcat(args: Dict[str, Any]) -> Dict[str, Any]:
    max_lines = max(10, min(int(args.get("max_lines", 150)), 500))
    pattern = args.get("filter_regex") or ""
    tag_specs = args.get("tags") or []
    adb = _adb_prefix(args.get("device_serial") or None)

    cmd = adb + ["logcat", "-d", "-t", str(max_lines * 3 if pattern else max_lines)]
    if isinstance(tag_specs, list) and tag_specs:
        cmd.append("-s")
        cmd.extend(str(t) for t in tag_specs)

    code, out, err = _run_cmd(cmd, timeout=20)
    if code != 0:
        return _text_result((out + err).strip() or "adb logcat failed", is_error=True)

    lines = out.splitlines()
    if pattern:
        try:
            rx = re.compile(pattern, re.IGNORECASE)
        except re.error as exc:
            return _text_result(f"Invalid filter_regex: {exc}", is_error=True)
        lines = [ln for ln in lines if rx.search(ln)]
    if len(lines) > max_lines:
        lines = lines[-max_lines:]
    return _text_result(_tail("\n".join(lines)) if lines else "(no matching lines)")


def _tool_screencap(args: Dict[str, Any]) -> Dict[str, Any]:
    include_image = bool(args.get("include_image", True))
    label = re.sub(r"[^A-Za-z0-9._-]+", "_", str(args.get("label") or "screen")).strip("_") or "screen"
    adb = _adb_prefix(args.get("device_serial") or None)

    shot_dir = DEFAULT_SCREENSHOT_DIR
    if args.get("project"):
        proj, err = _resolve_project(str(args["project"]))
        if not err and proj is not None:
            shot_dir = Path(proj["path"]) / "build/mcp-screenshots"

    proc = subprocess.run(
        adb + ["exec-out", "screencap", "-p"],
        env=_build_env(),
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        timeout=30,
    )
    if proc.returncode != 0 or not proc.stdout.startswith(b"\x89PNG"):
        err_text = proc.stderr.decode("utf-8", errors="replace").strip()
        return _text_result(f"screencap failed (exit={proc.returncode}): {err_text}", is_error=True)

    shot_dir.mkdir(parents=True, exist_ok=True)
    out_file = shot_dir / f"{label}_{time.strftime('%Y%m%d_%H%M%S')}.png"
    out_file.write_bytes(proc.stdout)

    content: List[Dict[str, Any]] = [
        {"type": "text", "text": f"Saved screenshot to {out_file} ({len(proc.stdout)} bytes)"}
    ]
    if include_image:
        content.append({
            "type": "image",
            "data": base64.b64encode(proc.stdout).decode("ascii"),
            "mimeType": "image/png",
        })
    return {"content": content, "isError": False}


TOOLS: List[Tuple[Dict[str, Any], Any]] = [
    (
        {
            "name": "list_projects",
            "description": "Discover Android Gradle projects, application modules, applicationIds, Rust flags, and latest debug APKs under /Users/moss/code (or root_dir).",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "root_dir": {"type": "string", "description": "Optional root folder to scan; defaults to /Users/moss/code."},
                },
                "additionalProperties": False,
            },
        },
        _tool_list_projects,
    ),
    (
        {
            "name": "adb_devices",
            "description": "List Android devices currently connected via ADB (including wireless ADB).",
            "inputSchema": {"type": "object", "properties": {}, "additionalProperties": False},
        },
        _tool_adb_devices,
    ),
    (
        {
            "name": "build_and_test",
            "description": "Build (and optionally unit-test) any Android Gradle project/module (e.g. project='Calendar', 'Notes', 'Todo', 'Todo-reminders', or an absolute path).",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "project": {"type": "string", "description": "Project folder name under /Users/moss/code or absolute project path."},
                    "module": {"type": "string", "description": "Optional Gradle module (e.g. ':calendar', ':notes', ':todo', ':wear', ':sample'). Auto-detected if omitted."},
                    "variant": {"type": "string", "default": "debug", "description": "Build variant such as 'debug', 'release', or 'demoDebug'."},
                    "run_tests": {"type": "boolean", "default": True},
                    "skip_rust": {"type": "boolean", "description": "Auto-enabled when the module supports -PskipRust unless overridden."},
                    "rebuild_rust": {"type": "boolean", "default": False},
                    "gradle_args": {"type": "array", "items": {"type": "string"}},
                },
                "required": ["project"],
                "additionalProperties": False,
            },
        },
        _tool_build_and_test,
    ),
    (
        {
            "name": "install_and_launch",
            "description": "Install an APK via adb install -r (resolved from project/module or explicit apk_path), launch its main activity automatically, check PID, and return crash logs.",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "project": {"type": "string"},
                    "module": {"type": "string"},
                    "variant": {"type": "string", "default": "debug"},
                    "apk_path": {"type": "string", "description": "Optional explicit APK path."},
                    "package_name": {"type": "string", "description": "Optional override when installing by apk_path."},
                    "activity": {"type": "string", "description": "Optional explicit launcher activity; auto-resolved via cmd package if omitted."},
                    "device_serial": {"type": "string"},
                    "clear_logcat": {"type": "boolean", "default": True},
                    "wait_seconds": {"type": "number", "default": 2.0},
                },
                "additionalProperties": False,
            },
        },
        _tool_install_and_launch,
    ),
    (
        {
            "name": "build_install_launch",
            "description": "One-shot universal pipeline for any Android project: unit tests + assemble + adb install -r + auto-launch + PID & crash check.",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "project": {"type": "string"},
                    "module": {"type": "string"},
                    "variant": {"type": "string", "default": "debug"},
                    "run_tests": {"type": "boolean", "default": True},
                    "skip_rust": {"type": "boolean"},
                    "rebuild_rust": {"type": "boolean", "default": False},
                    "gradle_args": {"type": "array", "items": {"type": "string"}},
                    "activity": {"type": "string"},
                    "device_serial": {"type": "string"},
                    "clear_logcat": {"type": "boolean", "default": True},
                    "wait_seconds": {"type": "number", "default": 2.0},
                },
                "required": ["project"],
                "additionalProperties": False,
            },
        },
        _tool_build_install_launch,
    ),
    (
        {
            "name": "app_control",
            "description": "Start, stop, restart, check PID, or inspect version info for any installed Android app (by project/module or package_name).",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "action": {"type": "string", "enum": ["start", "stop", "restart", "pid", "info"]},
                    "project": {"type": "string"},
                    "module": {"type": "string"},
                    "package_name": {"type": "string"},
                    "activity": {"type": "string"},
                    "device_serial": {"type": "string"},
                },
                "required": ["action"],
                "additionalProperties": False,
            },
        },
        _tool_app_control,
    ),
    (
        {
            "name": "get_crash_logs",
            "description": "Fetch AndroidRuntime:E, FATAL:E, and DEBUG:E crash logs from ADB logcat.",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "device_serial": {"type": "string"},
                    "max_lines": {"type": "integer", "default": 150},
                },
                "additionalProperties": False,
            },
        },
        _tool_get_crash_logs,
    ),
    (
        {
            "name": "get_logcat",
            "description": "Fetch recent ADB logcat lines, optionally filtered by tag list and/or case-insensitive regex.",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "device_serial": {"type": "string"},
                    "max_lines": {"type": "integer", "default": 150},
                    "filter_regex": {"type": "string"},
                    "tags": {"type": "array", "items": {"type": "string"}},
                },
                "additionalProperties": False,
            },
        },
        _tool_get_logcat,
    ),
    (
        {
            "name": "screencap",
            "description": "Capture a PNG screenshot from the connected Android device via adb exec-out screencap -p.",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "device_serial": {"type": "string"},
                    "project": {"type": "string", "description": "Optional project to store screenshot under <project>/build/mcp-screenshots."},
                    "label": {"type": "string", "default": "screen"},
                    "include_image": {"type": "boolean", "default": True},
                },
                "additionalProperties": False,
            },
        },
        _tool_screencap,
    ),
]

TOOL_HANDLERS = {spec["name"]: fn for spec, fn in TOOLS}


def _send(msg: Dict[str, Any]) -> None:
    sys.stdout.write(json.dumps(msg, ensure_ascii=False) + "\n")
    sys.stdout.flush()


def _handle_request(req: Dict[str, Any]) -> None:
    method = req.get("method")
    req_id = req.get("id")
    params = req.get("params") or {}

    if req_id is None:
        return

    if method == "initialize":
        requested = params.get("protocolVersion")
        negotiated = requested if requested in SUPPORTED_PROTOCOLS else "2025-03-26"
        _send({
            "jsonrpc": "2.0",
            "id": req_id,
            "result": {
                "protocolVersion": negotiated,
                "capabilities": {"tools": {}},
                "serverInfo": {"name": "android-dev", "version": "1.0.0"},
            },
        })
    elif method == "ping":
        _send({"jsonrpc": "2.0", "id": req_id, "result": {}})
    elif method == "tools/list":
        _send({"jsonrpc": "2.0", "id": req_id, "result": {"tools": [spec for spec, _ in TOOLS]}})
    elif method == "tools/call":
        name = params.get("name")
        arguments = params.get("arguments") or {}
        handler = TOOL_HANDLERS.get(name)
        if handler is None:
            _send({
                "jsonrpc": "2.0",
                "id": req_id,
                "error": {"code": -32602, "message": f"Unknown tool: {name}"},
            })
            return
        try:
            _send({"jsonrpc": "2.0", "id": req_id, "result": handler(arguments)})
        except subprocess.TimeoutExpired as exc:
            _send({
                "jsonrpc": "2.0",
                "id": req_id,
                "result": _text_result(f"Command timed out after {exc.timeout}s", is_error=True),
            })
        except Exception as exc:  # pragma: no cover
            _send({
                "jsonrpc": "2.0",
                "id": req_id,
                "result": _text_result(f"{type(exc).__name__}: {exc}", is_error=True),
            })
    elif method == "resources/list":
        _send({"jsonrpc": "2.0", "id": req_id, "result": {"resources": []}})
    elif method == "prompts/list":
        _send({"jsonrpc": "2.0", "id": req_id, "result": {"prompts": []}})
    else:
        _send({
            "jsonrpc": "2.0",
            "id": req_id,
            "error": {"code": -32601, "message": f"Method not found: {method}"},
        })


def main() -> int:
    for raw_line in sys.stdin:
        line = raw_line.strip()
        if not line:
            continue
        try:
            req = json.loads(line)
        except json.JSONDecodeError as exc:
            _send({
                "jsonrpc": "2.0",
                "id": None,
                "error": {"code": -32700, "message": f"Parse error: {exc}"},
            })
            continue
        if isinstance(req, dict):
            _handle_request(req)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
