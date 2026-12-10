#!/usr/bin/env python3
"""
Yousf Cyber static verification harness.

There is no JDK/Android SDK on this machine, so this script is the compiler we
have: it checks structure, imports, resources, localisation parity, argument
arity of every formatted string, and the safety invariants of the action
catalogue. Exit code 0 means "safe to hand to Gradle".

    python3 tools/verify.py [-v]
"""
from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAIN = ROOT / "app/src/main"
JAVA = MAIN / "java/com/cyberlab/app"
RES = MAIN / "res"
VERBOSE = "-v" in sys.argv

problems: list[str] = []
notes: list[str] = []


def fail(msg: str) -> None:
    problems.append(msg)


def ok(msg: str) -> None:
    if VERBOSE:
        print(f"  ok  {msg}")


def rel(path: Path) -> str:
    return str(path.relative_to(ROOT))


def kt_files() -> list[Path]:
    return sorted(JAVA.rglob("*.kt"))


# --------------------------------------------------------------------------
# 1. Kotlin structure: strings/comments stripped, then bracket balance
# --------------------------------------------------------------------------

def strip_kotlin(source: str) -> str:
    out: list[str] = []
    i = 0
    n = len(source)
    while i < n:
        c = source[i]
        if c == '/' and i + 1 < n and source[i + 1] == '/':
            while i < n and source[i] != '\n':
                out.append(' ')
                i += 1
            continue
        if c == '/' and i + 1 < n and source[i + 1] == '*':
            depth = 1
            i += 2
            while i < n and depth:
                if source.startswith('/*', i):
                    depth += 1
                    i += 2
                elif source.startswith('*/', i):
                    depth -= 1
                    i += 2
                else:
                    if source[i] == '\n':
                        out.append('\n')
                    i += 1
            continue
        if source.startswith('"""', i):
            i += 3
            while i < n and not source.startswith('"""', i):
                if source[i] == '\n':
                    out.append('\n')
                i += 1
            i += 3
            out.append('""')
            continue
        if c == '"':
            i += 1
            while i < n and source[i] != '"':
                if source[i] == '\\':
                    i += 1
                i += 1
            i += 1
            out.append('""')
            continue
        if c == "'":
            i += 1
            while i < n and source[i] != "'":
                if source[i] == '\\':
                    i += 1
                i += 1
            i += 1
            out.append("''")
            continue
        out.append(c)
        i += 1
    return ''.join(out)


def check_structure() -> None:
    for path in kt_files():
        raw = path.read_text(encoding="utf-8")
        if not raw.endswith("\n"):
            fail(f"{rel(path)}: file does not end with a newline")
        code = strip_kotlin(raw)
        for opener, closer in (("{", "}"), ("(", ")"), ("[", "]")):
            depth = 0
            for index, ch in enumerate(code):
                if ch == opener:
                    depth += 1
                elif ch == closer:
                    depth -= 1
                    if depth < 0:
                        line = code[:index].count("\n") + 1
                        fail(f"{rel(path)}:{line}: unbalanced '{closer}'")
                        break
            if depth > 0:
                fail(f"{rel(path)}: {depth} unclosed '{opener}'")
        if "Modifier2" in raw:
            fail(f"{rel(path)}: Modifier2 helper does not exist")
        if re.search(r"^import\s+import\b", raw, re.M):
            fail(f"{rel(path)}: reserved word used as import name")
        ok(f"structure {rel(path)}")


# --------------------------------------------------------------------------
# 2. imports: every symbol imported is used, and core Compose symbols imported
# --------------------------------------------------------------------------

DELEGATE_HELPERS = {"getValue", "setValue", "provideDelegate"}

REQUIRED_IMPORTS = {
    "Column(": "androidx.compose.foundation.layout.Column",
    "Row(": "androidx.compose.foundation.layout.Row",
    "Spacer(": "androidx.compose.foundation.layout.Spacer",
    "Modifier": "androidx.compose.ui.Modifier",
    ".dp": "androidx.compose.ui.unit.dp",
    ".sp": "androidx.compose.ui.unit.sp",
}


def check_imports() -> None:
    for path in kt_files():
        raw = path.read_text(encoding="utf-8")
        imported = re.findall(r"^import\s+([\w.]+)", raw, re.M)
        body = raw
        for symbol in imported:
            body = body.replace(f"import {symbol}", "")
        for symbol in imported:
            tail = symbol.split(".")[-1]
            if tail == "*" or tail in DELEGATE_HELPERS:
                continue
            if not re.search(rf"(?<![\w]){re.escape(tail)}(?![\w])", body):
                fail(f"{rel(path)}: unused import {symbol}")
        for token, wanted in REQUIRED_IMPORTS.items():
            if token in body and wanted not in imported:
                if "androidx.compose.material3" in raw or "androidx.compose.foundation" in raw:
                    fail(f"{rel(path)}: uses {token} without importing {wanted}")
        # composable files must not use internal Compose APIs by full path twice
        if raw.count("androidx.compose.runtime.CompositionLocalProvider") > 2:
            notes.append(f"{rel(path)}: consider importing CompositionLocalProvider")
        ok(f"imports {rel(path)}")



# --------------------------------------------------------------------------
# 2b. symbol → import mapping (catches the classic "missing import" build break)
# --------------------------------------------------------------------------

SYMBOL_IMPORTS = {
    "Text": "androidx.compose.material3.Text",
    "Icon": "androidx.compose.material3.Icon",
    "Scaffold": "androidx.compose.material3.Scaffold",
    "AlertDialog": "androidx.compose.material3.AlertDialog",
    "DropdownMenu": "androidx.compose.material3.DropdownMenu",
    "DropdownMenuItem": "androidx.compose.material3.DropdownMenuItem",
    "OutlinedTextField": "androidx.compose.material3.OutlinedTextField",
    "Icons": "androidx.compose.material.icons.Icons",
    "ImageVector": "androidx.compose.ui.graphics.vector.ImageVector",
    "AnnotatedString": "androidx.compose.ui.text.AnnotatedString",
    "SpanStyle": "androidx.compose.ui.text.SpanStyle",
    "Brush": "androidx.compose.ui.graphics.Brush",
    "Path": "androidx.compose.ui.graphics.Path",
    "Stroke": "androidx.compose.ui.graphics.drawscope.Stroke",
    "StrokeCap": "androidx.compose.ui.graphics.StrokeCap",
    "StrokeJoin": "androidx.compose.ui.graphics.StrokeJoin",
    "Canvas": "androidx.compose.foundation.Canvas",
    "Offset": "androidx.compose.ui.geometry.Offset",
    "Color": "androidx.compose.ui.graphics.Color",
    "Box": "androidx.compose.foundation.layout.Box",
    "Column": "androidx.compose.foundation.layout.Column",
    "Row": "androidx.compose.foundation.layout.Row",
    "Spacer": "androidx.compose.foundation.layout.Spacer",
    "Arrangement": "androidx.compose.foundation.layout.Arrangement",
    "Alignment": "androidx.compose.ui.Alignment",
    "Modifier": "androidx.compose.ui.Modifier",
    "FontWeight": "androidx.compose.ui.text.font.FontWeight",
    "TextAlign": "androidx.compose.ui.text.style.TextAlign",
    "KeyboardOptions": "androidx.compose.foundation.text.KeyboardOptions",
    "KeyboardType": "androidx.compose.ui.text.input.KeyboardType",
    "VisualTransformation": "androidx.compose.ui.text.input.VisualTransformation",
    "PasswordVisualTransformation": "androidx.compose.ui.text.input.PasswordVisualTransformation",
    "TextStyle": "androidx.compose.ui.text.TextStyle",
    "Dp": "androidx.compose.ui.unit.Dp",
    "LayoutDirection": "androidx.compose.ui.unit.LayoutDirection",
    "LocalLayoutDirection": "androidx.compose.ui.platform.LocalLayoutDirection",
    "LocalClipboardManager": "androidx.compose.ui.platform.LocalClipboardManager",
    "LocalContext": "androidx.compose.ui.platform.LocalContext",
    "LazyColumn": "androidx.compose.foundation.lazy.LazyColumn",
    "LazyRow": "androidx.compose.foundation.lazy.LazyRow",
    "rememberLazyListState": "androidx.compose.foundation.lazy.rememberLazyListState",
    "PaddingValues": "androidx.compose.foundation.layout.PaddingValues",
    "RoundedCornerShape": "androidx.compose.foundation.shape.RoundedCornerShape",
    "Uri": "android.net.Uri",
    "Intent": "android.content.Intent",
    "Build": "android.os.Build",
    "Settings": "android.provider.Settings",
    "SimpleDateFormat": "java.text.SimpleDateFormat",
    "Date": "java.util.Date",
    "Locale": "java.util.Locale",
    "File": "java.io.File",
    "JSONArray": "org.json.JSONArray",
    "JSONObject": "org.json.JSONObject",
    "UUID": "java.util.UUID",
    "ConnectivityManager": "android.net.ConnectivityManager",
}

MODIFIER_EXT_IMPORTS = {
    "fillMaxSize": "androidx.compose.foundation.layout.fillMaxSize",
    "fillMaxWidth": "androidx.compose.foundation.layout.fillMaxWidth",
    "padding": "androidx.compose.foundation.layout.padding",
    "size": "androidx.compose.foundation.layout.size",
    "height": "androidx.compose.foundation.layout.height",
    "width": "androidx.compose.foundation.layout.width",
    "background": "androidx.compose.foundation.background",
    "border": "androidx.compose.foundation.border",
    "clickable": "androidx.compose.foundation.clickable",
    "clip": "androidx.compose.ui.draw.clip",
    "drawBehind": "androidx.compose.ui.draw.drawBehind",
}


def check_symbols() -> None:
    for path in kt_files():
        raw = path.read_text(encoding="utf-8")
        imported = set(re.findall(r"^import\s+([\w.]+)", raw, re.M))
        code = strip_kotlin(raw)
        for symbol, origin in SYMBOL_IMPORTS.items():
            if origin in imported:
                continue
            # same-package helper (e.g. Cyber, GlassPanel) is not in this map on purpose
            declared = re.search(
                rf"^\s*(?:val|var|class|object|fun|interface)\s+{symbol}\b", code, re.M
            )
            if declared:
                continue
            if re.search(rf"(?<![\w.]){symbol}(?![\w])", code):
                fail(f"{rel(path)}: uses {symbol} without importing {origin}")
        for name, origin in MODIFIER_EXT_IMPORTS.items():
            if origin in imported:
                continue
            if re.search(rf"\.{name}\(", code):
                fail(f"{rel(path)}: uses .{name}() without importing {origin}")
        ok(f"symbols {rel(path)}")


# --------------------------------------------------------------------------
# 3. localisation: K enum, three tables, parity, placeholders, arity
# --------------------------------------------------------------------------

PLACEHOLDER = re.compile(r"%[sd]")


def parse_strings() -> tuple[set[str], dict[str, dict[str, str]]]:
    path = JAVA / "i18n/Strings.kt"
    raw = path.read_text(encoding="utf-8")
    enum_block = raw.split("enum class K {", 1)[1].split("}", 1)[0]
    keys = {line.strip().rstrip(",") for line in enum_block.splitlines() if line.strip()}
    tables: dict[str, dict[str, str]] = {}
    for table in ("EnStrings", "KuStrings", "ArStrings"):
        block = raw.split(f"val {table}", 1)[1].split("mapOf(", 1)[1]
        depth = 1
        index = 0
        while depth and index < len(block):
            if block[index] == "(":
                depth += 1
            elif block[index] == ")":
                depth -= 1
            index += 1
        block = block[:index]
        entries = dict(re.findall(r'K\.(\w+)\s+to\s+"((?:[^"\\]|\\.)*)"', block))
        tables[table] = entries
    return keys, tables


def check_localization() -> None:
    keys, tables = parse_strings()
    if not keys:
        fail("Strings.kt: K enum is empty")
        return
    for table, entries in tables.items():
        missing = keys - set(entries)
        extra = set(entries) - keys
        if missing:
            fail(f"{table}: {len(missing)} missing keys e.g. {sorted(missing)[:5]}")
        if extra:
            fail(f"{table}: keys not in enum: {sorted(extra)[:5]}")
        empty = [k for k, v in entries.items() if not v.strip()]
        if empty:
            fail(f"{table}: empty values {empty[:5]}")
    reference = tables["EnStrings"]
    for table in ("KuStrings", "ArStrings"):
        for key, value in tables[table].items():
            expected = len(PLACEHOLDER.findall(reference.get(key, "")))
            actual = len(PLACEHOLDER.findall(value))
            if expected != actual:
                fail(f"{table}.{key}: {actual} placeholders, English has {expected}")
    ok(f"parity {len(keys)} keys x 3 languages")

    # every K.<name> referenced in Kotlin must exist
    used: set[str] = set()
    for path in kt_files():
        if path.name == "Strings.kt":
            continue
        used |= set(re.findall(r"\bK\.(\w+)", path.read_text(encoding="utf-8")))
    unknown = used - keys
    if unknown:
        fail(f"unknown string keys referenced: {sorted(unknown)[:8]}")
    unused = keys - used
    if unused:
        notes.append(f"{len(unused)} declared but unreferenced keys: {sorted(unused)[:8]}")

    # s.f(K.x, a, b) arity vs placeholders
    for path in kt_files():
        raw = path.read_text(encoding="utf-8")
        for match in re.finditer(r"s\.f\(\s*K\.(\w+)", raw):
            key = match.group(1)
            start = raw.index("(", match.start())
            depth = 0
            index = start
            while index < len(raw):
                if raw[index] == "(":
                    depth += 1
                elif raw[index] == ")":
                    depth -= 1
                    if depth == 0:
                        break
                index += 1
            call = raw[start:index]
            inner = call[1:]
            depth = 0
            commas = 0
            for ch in inner:
                if ch in "([{":
                    depth += 1
                elif ch in ")]}":
                    depth -= 1
                elif ch == "," and depth == 0:
                    commas += 1
            args = commas  # first arg is the key itself
            expected = len(PLACEHOLDER.findall(reference.get(key, "")))
            if args != expected:
                line = raw[:match.start()].count("\n") + 1
                fail(f"{rel(path)}:{line}: s.f({key}) passes {args} args, string needs {expected}")
    ok("format arity")


# --------------------------------------------------------------------------
# 4. no hardcoded user-facing literals
# --------------------------------------------------------------------------

LITERAL_ALLOWLIST = {
    "$", "✗ ", "› ", "↗", "—", "-", "·", "…", "▸", "■", "↻", "⏱", "✓", "!",
    "ANDROID · iOS · LINUX", "INFO", "OK", "WARN", "CRIT",
    "https://nvd.nist.gov/vuln/detail/CVE-2023-45866",
    "https://github.com/0xbitx/DEDSEC_BKIF",
    "https://source.android.com/docs/security/bulletin",
}

TECH_TOKENS = {"API", "IOS", "ANDROID", "LINUX", "JSON", "MD", "TXT", "HTML", "ID", "URL", "CVE", "PORT", "IPV4", "TCP"}


def is_technical(text: str) -> bool:
    """Strings made only of interpolations + technical tokens are not copy."""
    core = re.sub(r"\$\{?[\w.]+\}?", "", text)
    core = re.sub(r"[^A-Za-z]+", " ", core)
    tokens = [t for t in core.split() if t]
    return all(t.upper() in TECH_TOKENS for t in tokens)


UI_CALLS = (
    "Text", "HintText", "NeonButton", "GhostButton", "StatusBadge",
    "SectionTitle", "KeyValueRow", "CyberField", "CopyChip",
)


def check_literals() -> None:
    for path in kt_files():
        raw = path.read_text(encoding="utf-8")
        for line_no, line in enumerate(raw.splitlines(), start=1):
            stripped = line.strip()
            if stripped.startswith("//") or stripped.startswith("*"):
                continue
            for call in UI_CALLS:
                if not re.search(rf"(?<![\w]){call}\(", line):
                    continue
                for literal in re.findall(r'"(?:[^"\\]|\\.)+"', line):
                    text = literal[1:-1]
                    if not re.search(r"[A-Za-z\u0600-\u06FF]", text):
                        continue
                    if text in LITERAL_ALLOWLIST:
                        continue
                    if "://" in text:
                        continue
                    if is_technical(text):
                        continue
                    fail(f"{rel(path)}:{line_no}: hardcoded UI string {literal} (use K + strings)")
        ok(f"literals {rel(path)}")


# --------------------------------------------------------------------------
# 5. resources: XML validity and reference resolution
# --------------------------------------------------------------------------

def check_resources() -> None:
    xml_files = sorted(MAIN.rglob("*.xml"))
    defined: dict[str, set[str]] = {}
    for path in xml_files:
        try:
            tree = ET.parse(path)
        except ET.ParseError as error:
            fail(f"{rel(path)}: XML parse error: {error}")
            continue
        root = tree.getroot()
        for element in root.iter():
            if "name" in element.attrib and element.tag in {"string", "color", "style", "dimen"}:
                defined.setdefault(element.tag, set()).add(element.attrib["name"])
            if element.tag in {"drawable", "adaptive-icon"}:
                pass
    for folder, tag in (("drawable", "drawable"), ("mipmap-anydpi-v26", "mipmap"), ("xml", "xml")):
        names = {p.stem for p in (RES / folder).glob("*")} if (RES / folder).exists() else set()
        defined[tag] = names

    for path in xml_files:
        raw = path.read_text(encoding="utf-8")
        for kind, name in re.findall(r"@(drawable|mipmap|color|string|style|xml)/([\w.+-]+)", raw):
            pool = defined.get(kind, set())
            if name not in pool:
                fail(f"{rel(path)}: unresolved @{kind}/{name}")

    manifest = (MAIN / "AndroidManifest.xml").read_text(encoding="utf-8")
    if 'android:supportsRtl="true"' not in manifest:
        fail("manifest: supportsRtl must be true for Kurdish/Arabic")
    if "@mipmap/ic_launcher_round" not in manifest:
        fail("manifest: roundIcon should point at ic_launcher_round")
    if "monochrome" not in (RES / "mipmap-anydpi-v26/ic_launcher.xml").read_text(encoding="utf-8"):
        fail("adaptive icon: monochrome layer missing")
    ok(f"resources {len(xml_files)} xml files")



# --------------------------------------------------------------------------
# 5b. resource names must be legal Android identifiers (this caught `void`)
# --------------------------------------------------------------------------

JAVA_RESERVED_WORDS = {
    "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
    "const", "continue", "default", "do", "double", "else", "enum", "extends", "final",
    "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
    "interface", "long", "native", "new", "package", "private", "protected", "public",
    "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
    "throw", "throws", "transient", "try", "void", "volatile", "while", "true", "false",
    "null", "var", "record", "sealed", "yield",
}
ANDROID_RES_NAME = re.compile(r"^[a-z_][a-z0-9_]*$")


def check_resource_names() -> None:
    named_tags = {"string", "color", "dimen", "bool", "integer", "fraction", "array"}
    for path in sorted(MAIN.rglob("*.xml")):
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError:
            continue
        for element in root.iter():
            name = element.attrib.get("name")
            if not name or element.tag not in named_tags | {"style"}:
                continue
            if element.tag == "style":
                # Theme.CyberLab → every dot-separated segment must be safe
                for segment in name.split("."):
                    if segment.lower() in JAVA_RESERVED_WORDS:
                        fail(f"{rel(path)}: style segment '{segment}' is a reserved word")
                    if not segment[:1].isalpha() and not segment.startswith("_"):
                        fail(f"{rel(path)}: style '{name}' must start with a letter")
                continue
            if name.lower() in JAVA_RESERVED_WORDS:
                fail(f"{rel(path)}: <{element.tag} name=\"{name}\"> — reserved Java keyword, "
                     f"AAPT rejects it (rename to e.g. cyber_{name})")
            if not ANDROID_RES_NAME.match(name):
                fail(f"{rel(path)}: <{element.tag} name=\"{name}\"> is not a valid Android resource name")

    for folder in RES.iterdir():
        if not folder.is_dir():
            continue
        for entry in folder.iterdir():
            if entry.is_dir():
                continue
            base = entry.name.split(".")[0]
            if base.lower() in JAVA_RESERVED_WORDS:
                fail(f"{rel(entry)}: file name '{base}' is a reserved Java keyword")
            if not ANDROID_RES_NAME.match(base):
                fail(f"{rel(entry)}: file name '{base}' is not a valid Android resource name")
    ok("resource names")


# --------------------------------------------------------------------------
# 6. safety invariants of the action catalogue
# --------------------------------------------------------------------------

def check_safety() -> None:
    actions = (JAVA / "core/Actions.kt").read_text(encoding="utf-8")
    ids = re.findall(r'id\s*=\s*"([\w-]+)"', actions)
    if len(ids) != len(set(ids)):
        fail(f"Actions: duplicate ids {ids}")
    ids = re.findall(r'id\s*=\s*"([\w-]+)"', actions)
    if len(ids) != len(set(ids)):
        fail("Actions: duplicate ids")
    if actions.count("ActionKind.ANALYSIS") < 3:
        notes.append("Actions: fewer analysis actions than expected")

    validate = (JAVA / "core/Validate.kt").read_text(encoding="utf-8")
    for needle in ("10L", "16L..31L", "168L", "22", "ALLOWED_BINARIES"):
        if needle not in validate:
            fail(f"Validate: expected safety marker {needle}")
    for forbidden in ('"python3"', '"bash"', '"sh"', '"sudo"'):
        if forbidden in validate.split("ALLOWED_BINARIES")[1].split(")")[0]:
            fail(f"Validate: interpreter {forbidden} must stay out of ALLOWED_BINARIES")

    runtime = (JAVA / "core/LinuxRuntime.kt").read_text(encoding="utf-8")
    for needle in ('"HOME" to "/root"', '"TMPDIR" to "/tmp"', '"XDG_CONFIG_HOME"', "--kill-on-exit"):
        if needle not in runtime:
            fail(f"LinuxRuntime: missing proot invariant {needle}")

    exporter = (JAVA / "core/ReportExporter.kt").read_text(encoding="utf-8")
    for fmt in ("JSON", "MARKDOWN", "TEXT", "HTML"):
        if f"ReportFormat.{fmt} ->" not in exporter:
            fail(f"ReportExporter: {fmt} renderer missing")
    ok("safety invariants")


# --------------------------------------------------------------------------
# 7. gradle / packaging expectations
# --------------------------------------------------------------------------

def check_build() -> None:
    app = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    for needle in ("useLegacyPackaging = true", "compileSdk = 34", "minSdk = 26",
                   "buildConfig = true", "org.tukaani:xz"):
        if needle not in app:
            fail(f"app/build.gradle.kts: expected {needle}")
    if "namespace = \"com.cyberlab.app\"" not in app:
        fail("app/build.gradle.kts: namespace changed unexpectedly")
    ok("gradle config")



# --------------------------------------------------------------------------
# 8. behaviour of the validation rules (regex + boundary level, no JVM needed)
# --------------------------------------------------------------------------

def kotlin_regex(src: str, name: str) -> str:
    match = re.search(rf"private val {name} = Regex\(\"((?:[^\"\\\\]|\\\\.)*)\"\)", src)
    if not match:
        raise AssertionError(f"regex {name} not found")
    return match.group(1).replace("\\\\", "\\")


def check_logic() -> None:
    validate = (JAVA / "core/Validate.kt").read_text(encoding="utf-8")

    token = re.compile(kotlin_regex(validate, "SAFE_TOKEN"))
    for good in ("192.168.1.0/24", "22,80,443", "error", "user@host:8080/a-b_c.d"):
        if not token.match(good):
            fail(f"logic: SAFE_TOKEN should accept {good!r}")
    for bad in ("a;rm -rf /", "a$b", "a`id`", "a b", "a\nb", "$(id)"):
        if token.match(bad):
            fail(f"logic: SAFE_TOKEN must reject {bad!r}")

    ports = re.compile(kotlin_regex(validate, "PORTS"))
    for good in ("22", "22,80,443", "1-1024", "22,8000-8010"):
        if not ports.match(good):
            fail(f"logic: PORTS should accept {good!r}")
    for bad in ("22,", "22;id", "-", "22,80x"):
        if ports.match(bad):
            fail(f"logic: PORTS must reject {bad!r}")

    pattern = re.compile(kotlin_regex(validate, "SAFE_PATTERN"))
    if not pattern.match("error|denied"):
        fail("logic: SAFE_PATTERN should accept an alternation")
    if not pattern.match("denied"):
        fail("logic: SAFE_PATTERN should accept an alternation")
    for bad in ("a' or 1", "a$(id)", "x" * 200):
        if pattern.match(bad):
            fail(f"logic: SAFE_PATTERN must reject {bad!r}")

    if "1..65535" not in validate:
        fail("logic: port range must be 1..65535")
    if "8..32" not in validate:
        fail("logic: CIDR prefix range must be 8..32")
    if "cidr.second < 22" not in validate:
        fail("logic: sweep must be capped at /22")

    binaries_block = validate.split("ALLOWED_BINARIES = setOf(", 1)[1].split(")", 1)[0]
    allowed = set(re.findall(r'"([\w.-]+)"', binaries_block))
    for needed in ("nmap", "ip", "ss", "grep", "journalctl"):
        if needed not in allowed:
            fail(f"logic: {needed} missing from ALLOWED_BINARIES")
    for forbidden in ("sh", "bash", "python3", "sudo", "su", "nc", "ncat", "curl"):
        if forbidden in allowed:
            fail(f"logic: {forbidden} must not be allow-listed")

    security = (JAVA / "core/PasswordAudit.kt").read_text(encoding="utf-8")
    if "password" in security.split("findings")[0].lower() and "return AnalysisResult" in security:
        pass
    if "COMMON" not in security or '"password"' not in security:
        fail("logic: common-password list missing")

    triage = (JAVA / "core/LogTriage.kt").read_text(encoding="utf-8")
    for needle in ("fatal", "denied", "timeout", "warn", "burst"):
        if needle not in triage.lower():
            fail(f"logic: log triage lost the {needle} rule")

    hashes = (JAVA / "core/HashTools.kt").read_text(encoding="utf-8")
    for length in ("16", "32", "40", "64", "128"):
        if f"{length} ->" not in hashes:
            notes.append(f"hash table: no entry for {length} chars")
    ok("logic rules")



# --------------------------------------------------------------------------
# 9. functions that take a `K` parameter must be called with `K.x`, not `s[K.x]`
#    (this is exactly the GuideScreen compile error the runner reported)
# --------------------------------------------------------------------------

def check_key_params() -> None:
    for path in kt_files():
        raw = path.read_text(encoding="utf-8")
        if path.name == "Strings.kt":
            continue
        # declarations whose parameter list mentions a `: K` type
        for match in re.finditer(r"fun\s+(\w+)\s*\(([^)]*)\)", raw, re.S):
            name, params = match.group(1), match.group(2)
            if not re.search(r":\s*K\b", params):
                continue
            # a String parameter may be mixed in; only flag the wrong argument shape
            for call in re.finditer(rf"(?<![\w.]){name}\s*\(\s*s\[", raw):
                line = raw[:call.start()].count("\n") + 1
                fail(f"{rel(path)}:{line}: {name}(…) takes a K, got s[K…] (String)")
        ok(f"key params {rel(path)}")



# --------------------------------------------------------------------------
# 10. every `import` must resolve to a dependency that is actually declared
# --------------------------------------------------------------------------

ALLOWED_IMPORT_ROOTS = (
    "android.", "androidx.", "java.", "javax.", "kotlin.", "kotlinx.",
    "org.json.", "org.tukaani.xz.", "com.cyberlab.app.",
)


def check_import_scopes() -> None:
    for path in kt_files():
        raw = path.read_text(encoding="utf-8")
        for symbol in re.findall(r"^import\s+([\w.]+)", raw, re.M):
            if not symbol.startswith(ALLOWED_IMPORT_ROOTS):
                fail(f"{rel(path)}: import {symbol} is outside the declared dependency set")
    ok("import scopes")


def main() -> int:
    print(f"Yousf Cyber verify · {len(kt_files())} Kotlin files")
    check_structure()
    check_imports()
    check_symbols()
    check_localization()
    check_literals()
    check_resources()
    check_resource_names()
    check_safety()
    check_build()
    check_logic()
    check_key_params()
    check_import_scopes()

    for note in notes:
        print(f"note: {note}")
    if problems:
        print(f"\n{len(problems)} problem(s):")
        for item in problems:
            print(f"  FAIL {item}")
        return 1
    print("\nall checks passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
