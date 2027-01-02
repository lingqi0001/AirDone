#!/usr/bin/env python3
"""
Zero-dependency Python 3.9+ Local MCP stdio server for building, testing,
installing, launching, capturing screenshots, and reading crash logs for
the Notes Android app (/Users/moss/code/Notes).

Usage in Gemini Desktop (Local MCP):
    Server Name: Notes Android
    Command: /usr/bin/python3 /Users/moss/code/Notes/tools/notes_android_mcp.py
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

PROJECT_DIR = Path("/Users/moss/code/Notes")
GRADLEW = PROJECT_DIR / "gradlew"
APK_PATH = PROJECT_DIR / "notes/build/outputs/apk/debug/notes-debug.apk"
APP_PACKAGE = "com.moss.notes"
MAIN_ACTIVITY = "com.moss.notes/.MainActivity"
SCREENSHOT_DIR = PROJECT_DIR / "build/mcp-screenshots"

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
    omitted = len(text) - limit
    return f"... (truncated {omitted} leading chars) ...\n" + text[-limit:]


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
    if device_serial:
        return [ADB, "-s", str(device_serial)]
    return [ADB]


def _text_result(text: str, is_error: bool = False) -> Dict[str, Any]:
    return {
        "content": [{"type": "text", "text": text}],
        "isError": is_error,
    }


def _tool_adb_devices(_args: Dict[str, Any]) -> Dict[str, Any]:
    code, out, err = _run_cmd([ADB, "devices", "-l"], timeout=20)
    combined = (out + ("\n" + err if err else "")).strip()
    return _text_result(combined or "(no output)", is_error=(code != 0))


def _tool_build_and_test(args: Dict[str, Any]) -> Dict[str, Any]:
    run_tests = bool(args.get("run_tests", True))
    skip_rust = bool(args.get("skip_rust", True))
    rebuild_rust = bool(args.get("rebuild_rust", False))

    cmd = [str(GRADLEW)]
    if run_tests:
        cmd.append(":notes:testDebugUnitTest")
    cmd.append(":notes:assembleDebug")
    if rebuild_rust:
        cmd.append("-PrebuildRust")
    elif skip_rust:
        cmd.append("-PskipRust")
    cmd.append("--console=plain")

    timeout = 900 if rebuild_rust or not skip_rust else 300
    t0 = time.time()
    code, out, err = _run_cmd(cmd, cwd=PROJECT_DIR, timeout=timeout)
    elapsed = time.time() - t0

    apk_info = ""
    if APK_PATH.exists():
        size_mb = APK_PATH.stat().st_size / (1024 * 1024)
        apk_info = f"\nAPK: {APK_PATH} ({size_mb:.1f} MB)"

    header = f"Exit code: {code} | Elapsed: {elapsed:.1f}s{apk_info}\n"
    body = _tail((out + ("\nSTDERR:\n" + err if err.strip() else "")).strip())
    return _text_result(header + body, is_error=(code != 0))


def _tool_install_and_launch(args: Dict[str, Any]) -> Dict[str, Any]:
    serial = args.get("device_serial") or None
    clear_logcat = bool(args.get("clear_logcat", True))
    wait_seconds = float(args.get("wait_seconds", 2.0))
    wait_seconds = max(0.0, min(wait_seconds, 15.0))

    if not APK_PATH.exists():
        return _text_result(f"APK not found at {APK_PATH}. Run build_and_test first.", is_error=True)

    adb = _adb_prefix(serial)
    parts: List[str] = []

    if clear_logcat:
        _run_cmd(adb + ["logcat", "-c"], timeout=15)

    code, out, err = _run_cmd(adb + ["install", "-r", str(APK_PATH)], timeout=120)
    parts.append(f"[install exit={code}]\n{(out + err).strip()}")
    if code != 0:
        return _text_result("\n\n".join(parts), is_error=True)

    code, out, err = _run_cmd(adb + ["shell", "am", "start", "-n", MAIN_ACTIVITY], timeout=30)
    parts.append(f"[launch exit={code}]\n{(out + err).strip()}")
    if code != 0:
        return _text_result("\n\n".join(parts), is_error=True)

    if wait_seconds > 0:
        time.sleep(wait_seconds)

    _, pid_out, _ = _run_cmd(adb + ["shell", "pidof", APP_PACKAGE], timeout=15)
    pid = pid_out.strip()
    parts.append(f"[pid] {pid or 'NOT RUNNING'}")

    _, crash_out, _ = _run_cmd(
        adb + ["logcat", "-d", "-s", "AndroidRuntime:E", "FATAL:E", "DEBUG:E"],
        timeout=20,
    )
    crash_text = _tail(crash_out.strip(), 8000)
    parts.append(f"[crash_logs]\n{crash_text if crash_text else '(none)'}")

    has_error = (not pid) or bool(crash_text)
    return _text_result("\n\n".join(parts), is_error=has_error)


def _tool_build_install_launch(args: Dict[str, Any]) -> Dict[str, Any]:
    build_res = _tool_build_and_test(args)
    if build_res["isError"]:
        return build_res
    install_res = _tool_install_and_launch(args)
    combined = build_res["content"][0]["text"] + "\n\n---\n\n" + install_res["content"][0]["text"]
    return _text_result(_tail(combined), is_error=install_res["isError"])


def _tool_get_crash_logs(args: Dict[str, Any]) -> Dict[str, Any]:
    serial = args.get("device_serial") or None
    max_lines = max(10, min(int(args.get("max_lines", 150)), 500))
    adb = _adb_prefix(serial)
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
    serial = args.get("device_serial") or None
    max_lines = max(10, min(int(args.get("max_lines", 150)), 500))
    pattern = args.get("filter_regex") or ""
    tag_specs = args.get("tags") or []
    adb = _adb_prefix(serial)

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
    serial = args.get("device_serial") or None
    include_image = bool(args.get("include_image", True))
    adb = _adb_prefix(serial)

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

    SCREENSHOT_DIR.mkdir(parents=True, exist_ok=True)
    out_file = SCREENSHOT_DIR / f"screen_{time.strftime('%Y%m%d_%H%M%S')}.png"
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
            "name": "adb_devices",
            "description": "List Android devices currently connected via ADB (including wireless ADB).",
            "inputSchema": {"type": "object", "properties": {}, "additionalProperties": False},
        },
        _tool_adb_devices,
    ),
    (
        {
            "name": "build_and_test",
            "description": "Compile Notes debug APK (and optionally run unit tests) via Gradle.",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "run_tests": {"type": "boolean", "default": True, "description": "Run :notes:testDebugUnitTest before assembling."},
                    "skip_rust": {"type": "boolean", "default": True, "description": "Pass -PskipRust to reuse existing libquince_mobile.so."},
                    "rebuild_rust": {"type": "boolean", "default": False, "description": "Pass -PrebuildRust to force rebuilding Skykeep Rust crates."},
                },
                "additionalProperties": False,
            },
        },
        _tool_build_and_test,
    ),
    (
        {
            "name": "install_and_launch",
            "description": "Install notes-debug.apk onto the connected device via adb install -r, launch com.moss.notes/.MainActivity, verify PID, and report crash logs.",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "device_serial": {"type": "string", "description": "Optional ADB serial; omit when one device is connected."},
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
            "description": "One-shot pipeline: Gradle unit tests + assembleDebug + adb install -r + launch + PID & crash check.",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "run_tests": {"type": "boolean", "default": True},
                    "skip_rust": {"type": "boolean", "default": True},
                    "rebuild_rust": {"type": "boolean", "default": False},
                    "device_serial": {"type": "string"},
                    "clear_logcat": {"type": "boolean", "default": True},
                    "wait_seconds": {"type": "number", "default": 2.0},
                },
                "additionalProperties": False,
            },
        },
        _tool_build_install_launch,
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

    # Notifications have no id and must not receive a response.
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
                "serverInfo": {"name": "notes-android", "version": "1.0.0"},
            },
        })
    elif method == "ping":
        _send({"jsonrpc": "2.0", "id": req_id, "result": {}})
    elif method == "tools/list":
        _send({
            "jsonrpc": "2.0",
            "id": req_id,
            "result": {"tools": [spec for spec, _ in TOOLS]},
        })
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
            result = handler(arguments)
            _send({"jsonrpc": "2.0", "id": req_id, "result": result})
        except subprocess.TimeoutExpired as exc:
            _send({
                "jsonrpc": "2.0",
                "id": req_id,
                "result": _text_result(f"Command timed out after {exc.timeout}s", is_error=True),
            })
        except Exception as exc:  # pragma: no cover - defensive boundary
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
