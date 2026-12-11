#!/usr/bin/env python3
"""
Generates app/src/main/java/com/cyberlab/app/i18n/Strings.kt from one table.

Why a generator: the three languages must stay in perfect key parity. A single
table makes a missing translation impossible to commit, and tools/verify.py
re-parses the generated file to prove parity again.

Placeholders are printf style (%s / %d) and must appear in every language.
"""
from __future__ import annotations

import pathlib
import sys

# (key, english, kurdish-sorani, arabic)
TABLE: list[tuple[str, str, str, str]] = [
    # ---------------------------------------------------------------- brand
    ("appName", "Yousf Cyber", "یوسف سایبەر", "يوسف سايبر"),
    ("appLatin", "Yousf Cyber", "Yousf Cyber", "Yousf Cyber"),
    ("brandTagline", "defensive lab · proot debian", "تاقیگەی بەرگری · proot debian", "مختبر دفاعي · proot debian"),
    ("versionPrefix", "v", "v", "v"),

    # ----------------------------------------------------------------- tabs
    ("tabTerm", "TERM", "تێرمیناڵ", "الطرفية"),
    ("tabActions", "ACTIONS", "کردارەکان", "الإجراءات"),
    ("tabReports", "REPORT", "ڕاپۆرت", "التقارير"),
    ("tabGuide", "GUIDE", "ڕێبەر", "الدليل"),
    ("tabSettings", "SETUP", "ڕێکخستن", "الإعدادات"),

    # --------------------------------------------------------------- status
    ("stReady", "LINUX READY", "لینکس ئامادەیە", "لينكس جاهز"),
    ("stWorking", "BOOTSTRAPPING", "لە دامەزراندندایە", "قيد التجهيز"),
    ("stFailed", "ATTENTION", "سەرنج", "تنبيه"),
    ("stNotReady", "NO ROOTFS", "بێ ڕوتفس", "لا نظام"),
    ("stIdle", "IDLE", "بێکار", "خامل"),
    ("stRunning", "RUNNING", "دەگەڕێت", "قيد التشغيل"),
    ("stDone", "DONE", "تەواو", "مكتمل"),
    ("stFailedS", "FAILED", "شکست", "فشل"),
    ("stTimeout", "TIMEOUT", "کاتی تەواوبوو", "انتهت المهلة"),
    ("stStopped", "STOPPED", "وەستێنرا", "متوقف"),

    # --------------------------------------------------------------- runtime
    ("rtReadyMsg", "Debian ready · rootfs %s", "دێبیان ئامادەیە · ڕوتفس %s", "ديبيان جاهز · النظام %s"),
    ("rtMissingRootfs", "Linux rootfs not installed yet", "ڕوتفسی لینکس هێشتا دامەزرێنراو نییە", "لم يُثبَّت نظام لينكس بعد"),
    ("rtProotMissing", "libproot.so missing — rebuild with tools/fetch-proot.sh", "libproot.so نەدۆزرایەوە — بە tools/fetch-proot.sh دووبارە بنیات بنێ", "libproot.so مفقود — أعد البناء بـ tools/fetch-proot.sh"),
    ("rtDl", "Downloading Debian rootfs… %d%%", "داگرتنی ڕوتفسی دێبیان… %d%%", "تنزيل نظام ديبيان… %d%%"),
    ("rtUnpack", "Unpacking rootfs… %d MB", "کردنەوەی ڕوتفس… %d MB", "فكّ النظام… %d MB"),
    ("rtHelpers", "Installing Yousf Cyber helpers…", "دامەزراندنی یاریدەدەرەکانی یوسف سایبەر…", "تثبيت أدوات يوسف سايبر…"),
    ("rtInit", "INITIALISE LINUX", "لینکس دابمەزرێنە", "تهيئة لينكس"),
    ("rtProotLabel", "proot · debian", "proot · debian", "proot · debian"),

    # -------------------------------------------------------------- bootstrap
    ("bsTitle", "INITIALISE LINUX", "لینکس دابمەزرێنە", "تهيئة لينكس"),
    ("bsHelp", "Paste a Debian/Ubuntu rootfs tarball (.tar.xz or .tar.gz). It is unpacked into app-private storage — HOME=/root, TMPDIR=/tmp and XDG_* live inside it and persist.",
     "بەستەری ئەرشیفی ڕوتفسی دێبیان/ئوبونتو بلکێنە (.tar.xz یان .tar.gz). لەناو کۆگای تایبەتی ئەپ دەکرێتەوە — HOME=/root و TMPDIR=/tmp و XDG_* لەناویدا دەمێننەوە.",
     "ألصق رابط أرشيف نظام ديبيان/أوبونتو (.tar.xz أو .tar.gz). يُفكّ داخل تخزين التطبيق الخاص — HOME=/root و TMPDIR=/tmp و XDG_* تبقى محفوظة."),
    ("bsUrl", "Rootfs URL", "بەستەری ڕوتفس", "رابط النظام"),
    ("bsUrlHint", "https://…/debian-bookworm-aarch64.tar.xz", "https://…/debian-bookworm-aarch64.tar.xz", "https://…/debian-bookworm-aarch64.tar.xz"),
    ("bsSourceHint", "Good sources: termux/proot-distro release assets (aarch64) or your own docker export. Only HTTP(S) is accepted.",
     "سەرچاوەی باش: ئەرشیفەکانی termux/proot-distro (aarch64) یان docker export ی خۆت. تەنها HTTP(S) وەردەگیرێت.",
     "مصادر جيدة: إصدارات termux/proot-distro (aarch64) أو docker export خاص بك. يُقبل HTTP(S) فقط."),
    ("bsInstall", "INSTALL", "دامەزراندن", "تثبيت"),
    ("bsWorking", "WORKING…", "لە کارکردندایە…", "جارٍ العمل…"),
    ("bsClose", "CLOSE", "داخستن", "إغلاق"),
    ("bsReset", "RESET ROOTFS", "سڕینەوەی ڕوتفس", "حذف النظام"),
    ("bsResetDone", "rootfs removed", "ڕوتفس سڕایەوە", "تم حذف النظام"),
    ("bsUrlRequired", "Paste a rootfs URL first", "سەرەتا بەستەری ڕوتفس بلکێنە", "ألصق رابط النظام أولاً"),
    ("bsFailed", "bootstrap failed", "دامەزراندن شکست هێنا", "فشل التثبيت"),
    ("bsBuiltIn", "Built-in source: Debian 12 (bookworm) built for proot — nothing to paste, just install.",
     "سەرچاوەی ناوخۆیی: دێبیانی ١٢ (bookworm) بۆ proot دروستکراوە — پێویست بە لکاندنی هیچ نییە، تەنها دامەزراندن.",
     "مصدر مدمج: ديبيان 12 (bookworm) مبنيّ لـ proot — لا حاجة للصق شيء، فقط ثبّت."),
    ("bsTrying", "source %s of the built-in list — the next one is tried automatically",
     "سەرچاوەی %s لە لیستی ناوخۆیی — بە خۆکاری بۆ دواترین دەچێت",
     "المصدر %s من القائمة المدمجة — يجرّب التالي تلقائياً"),
    ("termNeedInstall", "Linux is not installed yet — install it and your command runs automatically when it is ready",
     "لینکس هێشتا دامەزرێنراو نییە — دایمەزرێنە، فەرمانەکەت خۆکارانە جێبەجێ دەبێت کاتێک ئامادە بوو",
     "لينكس غير مثبّت — ثبّته وسيُنفَّذ أمرك تلقائياً عند الجهوزية"),
    ("termInstallNow", "INSTALL LINUX NOW", "ئێستا لینکس دابمەزرێنە", "ثبّت لينكس الآن"),

    # --------------------------------------------------------------- terminal
    ("termNoSession", "no session yet", "هێشتا دانیشتن نییە", "لا جلسة بعد"),
    ("termFromActions", "run an action from the ACTIONS tab", "کردارێک لە «کردارەکان» جێبەجێ بکە", "شغّل إجراءً من تبويب الإجراءات"),
    ("termStop", "STOP", "وەستاندن", "إيقاف"),
    ("termClear", "CLEAR", "سڕینەوە", "مسح"),
    ("termExport", "EXPORT", "هەناردە", "تصدير"),
    ("termLines", "%d lines", "%d دێر", "%d سطر"),
    ("termFilter", "Filter output", "پاڵاوتنی دەرئەنجام", "تصفية المخرجات"),
    ("termFilterHint", "search the visible log…", "بگەڕێ لە لۆگی دیار…", "ابحث في السجل الظاهر…"),
    ("termCmdLabel", "Allow-listed command", "فەرمانی ڕێگەپێدراو", "أمر مسموح"),
    ("termCmdHintReady", "e.g. ip -4 neigh show", "بۆ نموونە: ip -4 neigh show", "مثال: ip -4 neigh show"),
    ("termCmdHintNo", "initialise Linux first", "سەرەتا لینکس دابمەزرێنە", "هيّئ لينكس أولاً"),
    ("termRun", "RUN", "جێبەجێکردن", "تشغيل"),
    ("termEmptyWaiting", "waiting for output…", "چاوەڕوانی دەرئەنجام…", "بانتظار المخرجات…"),
    ("termEmptyTitle", "no output yet", "هێشتا دەرئەنجام نییە", "لا مخرجات بعد"),
    ("termEmptyHint", "Start with a preset in ACTIONS, or type an allow-listed command below.", "بە پریسێتێک لە کردارەکان دەست پێبکە، یان فەرمانێکی ڕێگەپێدراو بنووسە.", "ابدأ بإعداد جاهز من الإجراءات، أو اكتب أمراً مسموحاً أدناه."),
    ("termNoticeStarted", "session started", "دانیشتن دەستی پێکرد", "بدأت الجلسة"),

    # ---------------------------------------------------------------- actions
    ("actTitle", "Defensive toolkit", "کۆمەڵە بەرگرییەکان", "عدة دفاعية"),
    ("actCveTitle", "CVE-2023-45866 self-check", "پشکنینی خۆیی CVE-2023-45866", "فحص ذاتي CVE-2023-45866"),
    ("actCveSub", "Is this phone exposed to unauthenticated Bluetooth keystroke injection?", "ئایا ئەم مۆبایلە بەرکەوتەی هەڵمژینی تەختەکلیل بێ مۆڵەتی بلوتوثە؟", "هل هذا الهاتف معرّض لحقن لوحة مفاتيح بلوتوث بدون مصادقة؟"),
    ("actNote", "Every action is read-only or fully local. Network checks stay inside your own subnet and nothing leaves the device unless you export it.",
     "هەموو کردارەکان خوێندنەوە-تەنها یان تەواو ناوخۆیین. پشکنینی تۆڕ تەنها لەناو سەرڤەری خۆتدا دەبێت و هیچ شتێک لە ئامێرەکە دەرناچێت مەگەر خۆت هەناردەی بکەیت.",
     "كل الإجراءات للقراءة فقط أو محلية تماماً. فحوص الشبكة تبقى داخل شبكتك، ولا شيء يخرج من الجهاز إلا إذا صدّرته."),
    ("actRun", "RUN", "جێبەجێکردن", "تشغيل"),
    ("actLocal", "local", "ناوخۆیی", "محلي"),
    ("actRootfs", "rootfs", "ڕوتفس", "نظام"),
    ("actSeconds", "%ds", "%d چرکە", "%d ث"),
    ("actCancel", "CANCEL", "پاشگەزبوونەوە", "إلغاء"),
    ("actPick", "PICK", "هەڵبژاردن", "اختيار"),
    ("actFileUnreadable", "could not read that file", "نەتوانرا ئەو فایلە بخوێنرێتەوە", "تعذّرت قراءة الملف"),
    ("actDialogNote", "Validation runs before anything starts: private ranges only, own subnet only, no shell metacharacters.",
     "پشکنین پێش هەر شتێک ئەنجام دەدرێت: تەنها ئادرەسی ناوخۆیی، تەنها سەرڤەری خۆت، بێ هێمای شێڵ.",
     "التحقق يسبق التنفيذ: نطاقات خاصة فقط، شبكتك فقط، دون رموز شل."),

    ("aSysinfoT", "Linux health", "تەندروستی لینکس", "صحة لينكس"),
    ("aSysinfoS", "uname · uptime · disk · memory · identity", "uname · uptime · دیسک · بیرگە · ناسنامە", "uname · uptime · القرص · الذاكرة · الهوية"),
    ("aProvisionT", "Install tooling", "دامەزراندنی ئامرازەکان", "تثبيت الأدوات"),
    ("aProvisionS", "apt: nmap · iproute2 · procps · python3", "apt: nmap · iproute2 · procps · python3", "apt: nmap · iproute2 · procps · python3"),
    ("aNeighbourT", "Neighbour cache", "کاشی دراوسێکان", "ذاكرة الجيران"),
    ("aNeighbourS", "Devices your phone has already talked to", "ئەو ئامێرانەی مۆبایلەکەت پێیان قسەی کردووە", "أجهزة تحدّث معها هاتفك"),
    ("aPortT", "LAN port check", "پشکنینی پۆرتی تۆڕ", "فحص منافذ الشبكة"),
    ("aPortS", "TCP connect check of your own subnet only", "پشکنینی TCP تەنها بۆ سەرڤەری خۆت", "فحص TCP لشبكتك فقط"),
    ("aLoggrepT", "Grep a log in Linux", "گەڕان لە لۆگ بە لینکس", "بحث في سجل داخل لينكس"),
    ("aLoggrepS", "Search the picked file inside the container", "گەڕان لە فایلی هەڵبژێردراو لەناو کۆنتەینەر", "ابحث في الملف المختار داخل الحاوية"),
    ("aHashT", "Hash identify", "ناسینەوەی هاش", "تحديد نوع الهاش"),
    ("aHashS", "Offline format detection, no lookups", "ناسینەوەی فۆرمات بەبێ ئینتەرنێت", "تحديد التنسيق دون اتصال"),
    ("aPwT", "Password audit", "پشکنینی وشەی نهێنی", "تدقيق كلمة المرور"),
    ("aPwS", "Entropy + policy check, stays on the phone", "ئینترۆپی و سیاسەت، لە مۆبایل دەمێنێت", "الإنتروبيا والسياسة، تبقى على الهاتف"),
    ("aLogTriageT", "Log triage", "پاڵاوتنی لۆگ", "فرز السجل"),
    ("aLogTriageS", "Errors, warnings, bursts, noisy hosts", "هەڵە، ئاگاداری، تەقینەوە، میوانداری قسەکەر", "أخطاء، تحذيرات، انفجارات، مضيفون مزعجون"),

    # ----------------------------------------------------------------- fields
    ("fSubnet", "Subnet", "سەرڤەر", "الشبكة"),
    ("fPorts", "Ports", "پۆرتەکان", "المنافذ"),
    ("fPattern", "Pattern", "نموونە", "النمط"),
    ("fFile", "File", "فایل", "الملف"),
    ("fHash", "Hash", "هاش", "الهاش"),
    ("fPassword", "Test password", "وشەی نهێنی تاقیکردنەوە", "كلمة مرور تجريبية"),

    # ------------------------------------------------------------- validation
    ("eTargetRequired", "Subnet is required", "سەرڤەر پێویستە", "الشبكة مطلوبة"),
    ("eTargetCharset", "Only digits, dots, slashes and commas are allowed", "تەنها ژمارە و خاڵ و سلاش و کۆما ڕێگەپێدراون", "يُسمح بالأرقام والنقاط والشرطات والفواصل فقط"),
    ("eInvalidCidr", "Not a valid IPv4 CIDR (e.g. 192.168.1.0/24)", "CIDR ی IPv4 دروست نییە (نموونە 192.168.1.0/24)", "CIDR غير صالح (مثال 192.168.1.0/24)"),
    ("ePrivateOnly", "Only private LAN ranges are allowed", "تەنها ئادرەسی ناوخۆیی ڕێگەپێدراوە", "النطاقات الخاصة فقط مسموحة"),
    ("eTooWide", "Refusing /%d: keep the sweep to /22 or smaller", "ڕەتکرایەوە /%d: پشکنین بۆ /22 یان بچووکتر", "مرفوض /%d: اجعل الفحص /22 أو أصغر"),
    ("eNoNetwork", "No Wi-Fi/Ethernet network detected on this device", "هیچ تۆڕێکی Wi-Fi/Ethernet نەدۆزرایەوە", "لم يُكتشف Wi-Fi/Ethernet على الجهاز"),
    ("eBadSubnet", "Cannot read the device subnet", "نەتوانرا سەرڤەری ئامێر بخوێنرێتەوە", "تعذّرت قراءة شبكة الجهاز"),
    ("eOutsideSubnet", "Target must be inside your own network (%s)", "ئامانج دەبێت لەناو تۆڕی خۆتدا بێت (%s)", "يجب أن يكون الهدف داخل شبكتك (%s)"),
    ("ePortsRequired", "Ports are required (e.g. 22,80,443)", "پۆرتەکان پێویستن (نموونە 22,80,443)", "المنافذ مطلوبة (مثال 22,80,443)"),
    ("ePortsFormat", "Use digits, dashes and commas only", "تەنها ژمارە و خاڵ و کۆما", "أرقام وشرطات وفواصل فقط"),
    ("ePortRange", "Port out of range: %s", "پۆرت لە دەرەوەی مەودایە: %s", "منفذ خارج النطاق: %s"),
    ("ePatternRequired", "A search pattern is required", "نموونەی گەڕان پێویستە", "نمط البحث مطلوب"),
    ("ePatternCharset", "Letters, digits and . _ @ : / - only", "تەنها پیت و ژمارە و . _ @ : / -", "حروف وأرقام و . _ @ : / - فقط"),
    ("eFileRequired", "Choose a file first", "سەرەتا فایلێک هەڵبژێرە", "اختر ملفاً أولاً"),
    ("eBadFileName", "Unsupported file name", "ناوی فایل پشتگیری نەکراوە", "اسم ملف غير مدعوم"),
    ("eFileMissing", "That file is not in the exchange folder any more", "ئەو فایلە ئیتر لە فۆڵدەری ئاڵوگۆڕ نییە", "الملف لم يعد في مجلد التبادل"),
    ("eCmdEmpty", "Command is empty", "فەرمان بەتاڵە", "الأمر فارغ"),
    ("eBinaryNotAllowed", "\"%s\" is not in the allow-list", "\"%s\" لە لیستی ڕێگەپێدراو نییە", "\"%s\" ليس في القائمة المسموحة"),
    ("eUnsafeArg", "Unsafe argument rejected: %s", "ئارگیومێنتی نە پارێزراو ڕەتکرایەوە: %s", "وسيط غير آمن مرفوض: %s"),
    ("eHashRequired", "Paste a hash first", "سەرەتا هاشێک بلکێنە", "ألصق هاشاً أولاً"),
    ("ePasswordRequired", "Enter a throwaway password", "وشەی نهێنی کاتی بنووسە", "أدخل كلمة مرور مؤقتة"),
    ("eNothingAnalyse", "Nothing to analyse", "هیچ شتێک نییە بۆ شیکردنەوە", "لا شيء للتحليل"),
    ("eLinuxNotReady", "Linux is not ready — initialise the rootfs first", "لینکس ئامادە نییە — سەرەتا ڕوتفس دابمەزرێنە", "لينكس غير جاهز — هيّئ النظام أولاً"),
    ("eFieldRequired", "%s is required", "%s پێویستە", "%s مطلوب"),
    ("eSessionBusy", "A session is already running — stop it first", "دانیشتنێک لە کارکردندایە — سەرەتا بیوەستێنە", "هناك جلسة قيد التشغيل — أوقفها أولاً"),
    ("eRateLimit", "Rate limit: wait %ds before the next run", "سنووری خێرایی: %d چرکە چاوەڕوان بە", "حدّ المعدل: انتظر %d ثانية"),

    # ---------------------------------------------------------------- session
    ("sysStarted", "started", "دەستی پێکرد", "بدأت"),
    ("sysRetry", "retry %d of %d", "دووبارەکردنەوە %d لە %d", "إعادة %d من %d"),
    ("sysEndedCode", "ended with code %d", "بە کۆدی %d تەواو بوو", "انتهى بالرمز %d"),
    ("sysTimeout", "timeout after %ds", "کاتی تەواوبوو دوای %d چرکە", "انتهت المهلة بعد %d ث"),
    ("sysStopRequested", "stop requested", "داواکاری وەستاندن", "طُلب الإيقاف"),
    ("sysSigkill", "SIGKILL sent", "SIGKILL نێردرا", "أُرسل SIGKILL"),
    ("sysFinishedOk", "finished cleanly", "بە پاکی تەواو بوو", "انتهى بنجاح"),
    ("sysFailedCode", "exited with code %d", "بە کۆدی %d دەرچوو", "خرج بالرمز %d"),

    # ---------------------------------------------------------------- reports
    ("repSessions", "Sessions in this run", "دانیشتنەکانی ئەم جارە", "جلسات هذه الجلسة"),
    ("repNothing", "Nothing to export yet — run an action, then come back.", "هێشتا هیچ نییە بۆ هەناردە — کردارێک جێبەجێ بکە و بگەڕێوە.", "لا شيء للتصدير — شغّل إجراءً ثم عد."),
    ("repExported", "exported %s", "هەناردە کرا %s", "صُدِّر %s"),
    ("repNoFiles", "No files yet. Reports land in the app's private folder and never touch the network.", "هێشتا فایل نییە. ڕاپۆرتەکان لە فۆڵدەری تایبەتی ئەپ دەمێنن و هەرگیز ناچنە تۆڕ.", "لا ملفات بعد. تُحفظ التقارير في مجلد التطبيق الخاص ولا تلمس الشبكة."),
    ("repFiles", "Exported files", "فایلە هەناردەکراوەکان", "الملفات المصدَّرة"),
    ("repClearHistory", "CLEAR HISTORY", "سڕینەوەی مێژوو", "مسح السجل"),
    ("secHistory", "History", "مێژوو", "السجل"),
    ("repCleared", "history cleared", "مێژوو سڕایەوە", "تم مسح السجل"),
    ("repShare", "Share report", "هاوبەشکردنی ڕاپۆرت", "مشاركة التقرير"),
    ("repFailed", "export failed", "هەناردە شکست هێنا", "فشل التصدير"),
    ("repCannotShare", "cannot share %s", "ناتوانرێت %s هاوبەش بکرێت", "تعذّرت مشاركة %s"),
    ("repCopied", "copied to clipboard", "لە کلیپبۆرد کۆپی کرا", "نُسخ إلى الحافظة"),
    ("repTitle", "Yousf Cyber report", "ڕاپۆرتی یوسف سایبەر", "تقرير يوسف سايبر"),
    ("repGenerated", "generated", "دروستکراوە", "أُنشئ"),
    ("repSession", "session", "دانیشتن", "الجلسة"),
    ("repKind", "kind", "جۆر", "النوع"),
    ("repStarted", "started", "دەستپێک", "البداية"),
    ("repEnded", "ended", "کۆتایی", "النهاية"),
    ("repDuration", "duration", "ماوە", "المدة"),
    ("repState", "state", "دۆخ", "الحالة"),
    ("repExit", "exit code", "کۆدی دەرچوون", "رمز الخروج"),
    ("repCommand", "command", "فەرمان", "الأمر"),
    ("repOutput", "output", "دەرئەنجام", "المخرجات"),
    ("repFooter", "Generated locally by Yousf Cyber. No data left the device.", "لەناو ئامێرەکە دروستکراوە لەلایەن یوسف سایبەر. هیچ داتایەک دەرنەچوو.", "أُنشئ محلياً بواسطة يوسف سايبر. لم تخرج أي بيانات."),

    # ------------------------------------------------------------------ guide
    ("gSection", "Bluetooth keystroke injection", "هەڵمژینی تەختەکلیل بە بلوتوث", "حقن لوحة المفاتيح بالبلوتوث"),
    ("cveTitle", "CVE-2023-45866", "CVE-2023-45866", "CVE-2023-45866"),
    ("cveBody", "A Bluetooth HID authentication flaw: an attacker within radio range can pair a fake keyboard without confirmation and type into the device — zero clicks from you.",
     "کێشەیەکی مۆڵەتپێدان لە Bluetooth HID: هێرشبەرێک لە مەودای ڕادیۆوە دەتوانێت تەختەکلیلێکی ساختە ببەستێتەوە بەبێ دڵنیاکردنەوە و لە ئامێرەکە بنووسێت — بێ هیچ کلیکێک لە تۆوە.",
     "ثغرة في مصادقة Bluetooth HID: يمكن لمهاجم داخل المدى الراديوي أن يقترن بلوحة مفاتيح مزيفة دون تأكيد ويكتب في الجهاز — دون أي نقرة منك."),
    ("gDevice", "This device", "ئەم ئامێرە", "هذا الجهاز"),
    ("gAndroid", "Android", "ئەندرۆید", "أندروید"),
    ("gPatch", "Security patch", "پاکەتی ئاسایش", "رقعة الأمان"),
    ("gBuild", "Build", "بنیات", "البناء"),
    ("gAssessmentL", "Assessment", "هەڵسەنگاندن", "التقييم"),
    ("gAssessment", "Patched releases carry the fix from December 2023 onwards. Compare your patch level, not the version name.",
     "وەشانە پاککراوەکان چاککردنەوە لە کانوونی یەکەمی 2023 بەدواوە هەڵدەگرن. ئاستی پاکەتەکەت بەراورد بکە، نەک ناوی وەشان.",
     "الإصدارات المرقّعة تحمل الإصلاح من ديسمبر 2023 فصاعداً. قارن مستوى الرقعة لا اسم الإصدار."),
    ("gChecklist", "Exposure checklist", "لیستی پشکنین", "قائمة الفحص"),
    ("chk1", "Security patch level is December 2023 or newer", "ئاستی پاکەتی ئاسایش کانوونی یەکەمی 2023 یان نوێترە", "مستوى الرقعة ديسمبر 2023 أو أحدث"),
    ("chk2", "Bluetooth is off when not in use", "بلوتوث ئۆفە کاتێک بەکارنەهێنرێت", "البلوتوث مغلق عند عدم الاستخدام"),
    ("chk3", "“Pair new device” is not left open", "«بەستنەوەی ئامێری نوێ» کراوە نەهێڵرێت", "لا تترك «اقتران جهاز جديد» مفتوحاً"),
    ("chk4", "Unknown keyboards are removed from paired devices", "تەختەکلیلی نەناسراو لە ئامێرە بەستراوەکان لابرێت", "أزل لوحات المفاتيح المجهولة من الأجهزة المقترنة"),
    ("chk5", "Vendor bulletin for your exact model has been checked", "ڕاگەیاندنی کۆمپانیا بۆ مۆدێلی خۆت پشکنراوە", "راجع نشرة الشركة لطرازك بالتحديد"),
    ("gOpenBt", "OPEN BLUETOOTH SETTINGS", "کردنەوەی ڕێکخستنی بلوتوث", "فتح إعدادات البلوتوث"),
    ("cveSafe", "patch level covers the December 2023 fix", "ئاستی پاکەت چاککردنەوەی کانوونی یەکەمی 2023 دەگرێتەوە", "مستوى الرقعة يشمل إصلاح ديسمبر 2023"),
    ("cveExposed", "patch level predates the fix — update before using Bluetooth", "ئاستی پاکەت کۆنترە لە چاککردنەوە — نوێی بکەرەوە پێش بەکارهێنانی بلوتوث", "مستوى الرقعة أقدم من الإصلاح — حدّث قبل استخدام البلوتوث"),
    ("cveUnknown", "patch level could not be read", "نەتوانرا ئاستی پاکەت بخوێنرێتەوە", "تعذّرت قراءة مستوى الرقعة"),
    ("gMitigation", "Mitigation", "چارەسەر", "التخفيف"),
    ("step1", "Update the OS: the fix shipped in the December 2023 Android/iOS releases.",
     "سیستەم نوێ بکەرەوە: چاککردنەوە لە وەشانەکانی کانوونی یەکەمی 2023 دا هاتووە.",
     "حدّث النظام: صدر الإصلاح في إصدارات ديسمبر 2023."),
    ("step2", "Turn Bluetooth off when idle and disable Bluetooth scanning in Location.", "بلوتوث ئۆف بکە کاتی بێکاری و سکانکردنی بلوتوث لە شوێن بکوژێنەرەوە.", "أوقف البلوتوث عند الخمول وعطّل مسح البلوتوث في الموقع."),
    ("step3", "Remove paired devices you do not recognise.", "ئەو ئامێرانەی ناناسیت لە لیستی بەستراوەکان لابەرە.", "أزل الأجهزة المقترنة التي لا تعرفها."),
    ("step4", "Watch for unexpected installs, accessibility toggles or OTP reads after Bluetooth was on in public.", "چاودێری دامەزراندنی نەخوازراو، گۆڕینی دەستڕاگەیشتن یان خوێندنەوەی OTP بکە دوای بلوتوث لە شوێنی گشتی.", "راقب التثبيتات غير المتوقعة أو تفعيل إمكانية الوصول أو قراءة OTP بعد استخدام البلوتوث في الأماكن العامة."),
    ("step5", "On managed devices enforce a security patch policy through MDM.", "لە ئامێرە بەڕێوەبردراوەکان سیاسەتی پاکەتی ئاسایش بە MDM جێبەجێ بکە.", "في الأجهزة المُدارة، طبّق سياسة رقعة أمان عبر MDM."),
    ("gStops", "Where Yousf Cyber stops", "یوسف سایبەر لە کوێ دەوەستێت", "أين يتوقف يوسف سايبر"),
    ("gStopsBody", "No exploit, no HID injection, no payload runner. This app audits your own phone, your own logs and your own LAN — nothing else.",
     "هیچ ئێکسپلۆیت، هیچ هەڵمژینی HID، هیچ ڕاکەری پەی لۆد نییە. ئەم ئەپە تەنها مۆبایل و لۆگ و تۆڕی خۆت پشکنین دەکات — هیچی تر.",
     "لا استغلال، لا حقن HID، لا مشغّل حمولات. هذا التطبيق يدقق هاتفك وسجلاتك وشبكتك فقط — لا شيء آخر."),
    ("gRefs", "References", "سەرچاوەکان", "المراجع"),
    ("gRefNvd", "NVD entry", "تۆماری NVD", "سجل NVD"),
    ("gRefAnalysis", "Technical analysis", "شیکاری تەکنیکی", "تحليل تقني"),
    ("gRefBulletin", "Android bulletin", "ڕاگەیاندنی ئەندرۆید", "نشرة أندرويد"),
    ("gTip", "Runbook: after any suspected injection, rotate the accounts the phone can reach, check installed apps and accessibility services, then update before re-enabling Bluetooth.",
     "ڕێنمایی: دوای گومانی هەر هێرشێک، وشەی نهێنی ئەو هەژمارانە بگۆڕە کە مۆبایل دەیانگات، ئەپ و خزمەتگوزارییەکانی دەستڕاگەیشتن بپشکنە، پاشان نوێکردنەوە بکە پێش چالاککردنی بلوتوث.",
     "إجراء: بعد أي اشتباه، غيّر كلمات مرور الحسابات التي يصل إليها الهاتف، وافحص التطبيقات وخدمات إمكانية الوصول، ثم حدّث قبل إعادة تشغيل البلوتوث."),
    ("gRuntime", "Linux runtime: %s", "ڕەنتی لینکس: %s", "زمن تشغيل لينكس: %s"),

    # --------------------------------------------------------------- settings
    ("setTitle", "Setup", "ڕێکخستن", "الإعدادات"),
    ("setLanguage", "Language", "زمان", "اللغة"),
    ("setLanguageHint", "Switches instantly, no restart. Kurdish and Arabic flip the layout to RTL.", "دەستبەجێ دەگۆڕێت، بێ داخستنەوە. کوردی و عەرەبی ڕوکار بۆ RTL دەگۆڕن.", "يتغير فوراً دون إعادة تشغيل. الكردية والعربية تحوّلان التخطيط إلى RTL."),
    ("setTheme", "Theme", "ڕووکار", "المظهر"),
    ("setThemeHint", "Two cohesive skins. The accent, emblem and scanlines follow the choice instantly.", "دوو ڕووکاری تەواو. ڕەنگ و نیشان و هێڵەکان دەستبەجێ دەگۆڕێن.", "مظهران متناسقان. يتغير اللون والشعار والخطوط فوراً."),
    ("themeVoid", "VOID", "بۆشایی", "الفراغ"),
    ("themeNeon", "NEON", "نیۆن", "نيون"),
    ("setRuntime", "Linux runtime", "ڕەنتی لینکس", "زمن تشغيل لينكس"),
    ("setRuntimeHint", "Rootfs, proot and the persistent home live in app-private storage.", "ڕوتفس و proot و ماڵی هەمیشەیی لە کۆگای تایبەتی ئەپدان.", "النظام وproot والمجلد المنزلي في تخزين التطبيق الخاص."),
    ("setReset", "RESET ROOTFS", "سڕینەوەی ڕوتفس", "حذف النظام"),
    ("setSafety", "Safety envelope", "سنووری ئاسایش", "حدود الأمان"),
    ("setSafetyBody", "Targets must be RFC1918 and inside this phone's subnet (max /22). Arguments are whitelisted. No exploit or injection modules exist.",
     "ئامانجەکان دەبێت RFC1918 بن و لەناو تۆڕی ئەم مۆبایلەدا (زۆرترین /22). ئارگیومێنتەکان لیستکراون. هیچ مۆدیولێکی ئێکسپلۆیت یان هەڵمژین نییە.",
     "يجب أن تكون الأهداف RFC1918 وداخل شبكة الهاتف (بحد أقصى /22). الوسائط مسموحة فقط. لا توجد وحدات استغلال أو حقن."),
    ("setAllowList", "Allow-listed binaries", "باینەرییەکانی ڕێگەپێدراو", "البرامج المسموحة"),
    ("setAbout", "About", "دەربارە", "حول"),
    ("setAboutBody", "Yousf Cyber · offensive capability deliberately absent. Defensive diagnostics and learning only.",
     "یوسف سایبەر · بە ئەنقەست بێ توانای هێرش. تەنها شیکاری بەرگری و فێربوون.",
     "يوسف سايبر · دون قدرات هجومية عمداً. تشخيص دفاعي وتعلّم فقط."),
    ("setVersion", "version %s", "وەشان %s", "الإصدار %s"),
    ("telSessions", "%d sessions", "%d دانیشتن", "%d جلسة"),

    # ------------------------------------------------------- analysis labels
    ("anInput", "Input", "ئینپوت", "المدخل"),
    ("anLength", "Length", "درێژی", "الطول"),
    ("anCharset", "Charset", "کۆمەڵە پیت", "مجموعة المحارف"),
    ("anAlgorithm", "Algorithm", "ئەلگۆریتم", "الخوارزمية"),
    ("anCost", "Cost", "تێچوو", "التكلفة"),
    ("anVerdict", "Verdict", "بڕیار", "الحكم"),
    ("anLikely", "Likely", "ئەگەری", "المحتمل"),
    ("anConfidence", "Confidence", "متمانە", "الثقة"),
    ("anPatternScan", "Pattern scan", "پشکنینی نموونە", "فحص الأنماط"),
    ("anEntropy", "Estimated entropy", "ئینترۆپی خەمڵێنراو", "الإنتروبيا المقدّرة"),
    ("anClasses", "Character classes", "جۆرەکانی پیت", "أصناف المحارف"),
    ("anFile", "File", "فایل", "الملف"),
    ("anLines", "Lines scanned", "دێرە پشکنراوەکان", "الأسطر المفحوصة"),
    ("anErrors", "Errors / critical", "هەڵە / گرنگ", "أخطاء / حرجة"),
    ("anWarnings", "Warnings", "ئاگادارییەکان", "التحذيرات"),
    ("anHosts", "Distinct IPv4 addresses", "ئادرەسی IPv4 جیاواز", "عناوين IPv4 مختلفة"),
    ("anWindow", "Time window", "ماوەی کات", "نافذة الوقت"),
    ("anTopMessages", "Top recurring messages", "دووبارەبوونەوەی سەرەکی", "أكثر الرسائل تكراراً"),
    ("anTopHosts", "Most mentioned hosts", "زۆرترین میواندار", "أكثر المضيفين ذكراً"),
    ("anSamples", "Representative lines", "دێری نموونەیی", "أسطر ممثلة"),
    ("anTruncated", "Only the first %d lines were analysed", "تەنها %d دێری یەکەم شیکرا", "حُللت أول %d سطر فقط"),
    ("anCapped", "(capped)", "(سنووردار)", "(محدود)"),
    ("anBurst", "Burst: %d errors within one minute", "تەقینەوە: %d هەڵە لە یەک خولەکدا", "انفجار: %d أخطاء خلال دقيقة"),
    ("anQuiet", "No error burst detected", "هیچ تەقینەوەی هەڵە نەدۆزرایەوە", "لم يُكتشف انفجار أخطاء"),
    ("anEmpty", "empty", "بەتاڵ", "فارغ"),

    # ------------------------------------------------------------- charsets
    ("csHex", "hexadecimal", "هێکسادێسیمال", "ست عشري"),
    ("csPrefixed", "prefixed / base64-ish", "پێشگری / وەک base64", "بادئة / شبيه base64"),
    ("csNone", "none", "هیچ", "لا شيء"),
    ("csLower", "lower", "بچووک", "صغير"),
    ("csUpper", "UPPER", "گەورە", "كبير"),
    ("csDigits", "digits", "ژمارە", "أرقام"),
    ("csSymbols", "symbols", "هێما", "رموز"),
    ("csSpaces", "spaces", "بۆشایی", "مسافات"),

    # -------------------------------------------------------------- verdicts
    ("vWeak", "weak / legacy — rehash with Argon2id or bcrypt", "لاواز / کۆن — بە Argon2id یان bcrypt دووبارە هاش بکە", "ضعيف / قديم — أعد التهشير بـ Argon2id أو bcrypt"),
    ("vPlausible", "plausible modern format", "فۆرماتی نوێی گونجاو", "تنسيق حديث معقول"),
    ("vUnknown", "unknown", "نەناسراو", "غير معروف"),
    ("vUnrecognised", "unrecognised hex length (%d)", "درێژی هێکسی نەناسراو (%d)", "طول ست عشري غير معروف (%d)"),
    ("vReplace", "weak — replace it", "لاواز — بیگۆڕە", "ضعيف — استبدله"),
    ("vImprovable", "usable but improvable", "بەکارهێنراو بەڵام باشتر دەکرێت", "مقبول لكنه قابل للتحسين"),
    ("vStrong", "strong for a human-chosen secret", "بەهێز بۆ نهێنییەکی مرۆیی", "قوي لسرّ يختاره إنسان"),
    ("vHighFormat", "high on format, ambiguous on algorithm", "فۆرمات مسۆگەر، ئەلگۆریتم ناڕوون", "التنسيق مؤكد والخوارزمية غير واضحة"),
    ("vNoPattern", "no obvious pattern found", "هیچ نموونەیەکی ئاشکرا نەدۆزرایەوە", "لا نمط واضح"),
    ("vCommon", "appears in the common-password list", "لە لیستی وشە باوەکاندا هەیە", "موجودة في قائمة كلمات المرور الشائعة"),
    ("vKnownWord", "contains a well-known word", "وشەیەکی بەناوبانگی تێدایە", "تحتوي كلمة شائعة"),
    ("vRepeat", "has a character repeated 3+ times", "پیتێک ٣ جار یان زیاتر دووبارە بووەتەوە", "محرف مكرر ٣ مرات أو أكثر"),
    ("vSequence", "contains a keyboard/alphabet sequence", "زنجیرەی تەختەکلیل/ئەلفوبێی تێدایە", "تحتوي تسلسل لوحة مفاتيح/أبجدية"),
    ("vYear", "contains a year", "ساڵێکی تێدایە", "تحتوي سنة"),
    ("vPalindrome", "is a palindrome", "پاڵیندرۆمە", "متناظرة (باليندروم)"),
    ("vNPattern", "Pattern %d", "نموونە %d", "النمط %d"),

    # ----------------------------------------------------------- audit notes
    ("nBcrypt", "bcrypt is intentionally slow; a cost of 10-12 is the norm.", "bcrypt بە ئەنقەست هێواشە؛ تێچووی 10-12 ئاساییە.", "bcrypt بطيء عمداً؛ التكلفة 10-12 هي المعتاد."),
    ("nArgon2", "Argon2id with strong parameters is the modern recommendation.", "Argon2id بە پارامیتەرە بەهێزەکان پێشنیاری نوێیە.", "Argon2id بمعاملات قوية هو التوصية الحديثة."),
    ("nUnsalted", "A bare MD5/SHA-1 digest is unsalted and fast to attack — treat it as compromised.", "هاشی MD5/SHA-1 بێ خوێ ی خێرا هێرش دەکرێت — وەک شکاو بیبینە.", "هاش MD5/SHA-1 بلا ملح سريع الهجوم — اعتبره مخترقاً."),
    ("nSha2", "Unsalted SHA-2 digests are fine for file checksums, not for passwords.", "هاشی SHA-2 بێ خوێ بۆ چێکسی فایل باشە، نەک بۆ وشەی نهێنی.", "هاش SHA-2 بلا ملح مناسب للتحقق من الملفات لا لكلمات المرور."),
    ("nUnknownFormat", "Not a recognised hex or modular-crypt format. Copy the exact string, including any $ prefixes.", "فۆرماتی ناسراو نییە. هەمان دەقەکە کۆپی بکە لەگەڵ پێشگری $ەکان.", "تنسيق غير معروف. انسخ النص كما هو مع بادئات $."),
    ("nTarget12", "Target 12+ characters or a 4-word passphrase (about 80 bits).", "ئامانج ١٢ پیت یان دەستەواژەی ٤ وشەیی (نزیکەی ٨٠ بیت).", "استهدف ١٢ محرفاً أو عبارة من ٤ كلمات (نحو ٨٠ بت)."),
    ("nNoReuse", "Never reuse it: one breach should never open a second account.", "هەرگیز دووبارە بەکاری مەهێنەرەوە: شکاندنێک نابێت هەژمارێکی تر بکاتەوە.", "لا تعِد استخدامها: اختراق واحد يجب ألا يفتح حساباً آخر."),
    ("nManager", "A password manager beats memorising; keep the master phrase offline.", "بەڕێوەبەری وشەی نهێنی باشترە لە لەبەرکردن؛ دەستەواژەی سەرەکی دەرەوەی ئینتەرنێت بهێڵە.", "مدير كلمات المرور أفضل من الحفظ؛ احفظ العبارة الرئيسية دون اتصال."),
    ("nMixClasses", "Mix cases, digits and symbols, or simply make it longer.", "پیتە گەورە و بچووک و ژمارە و هێما تێکەڵ بکە، یان درێژتری بکە.", "امزج الحروف الكبيرة والصغيرة والأرقام والرموز، أو أطِلها."),

    # ------------------------------------------------------------- telemetry
    ("telSessionsShort", "%d", "%d", "%d"),

    # ------------------------------------------------------------------ misc
    ("copy", "COPY", "کۆپی", "نسخ"),
]


def escape(value: str) -> str:
    return value.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$")


def main() -> int:
    keys = [row[0] for row in TABLE]
    if len(keys) != len(set(keys)):
        dupes = sorted({k for k in keys if keys.count(k) > 1})
        print("duplicate keys:", dupes, file=sys.stderr)
        return 1

    for key, en, ckb, ar in TABLE:
        for lang, text in (("en", en), ("ckb", ckb), ("ar", ar)):
            if not text.strip():
                print(f"empty translation: {key}/{lang}", file=sys.stderr)
                return 1
            if text.count("%s") + text.count("%d") != en.count("%s") + en.count("%d"):
                print(f"placeholder mismatch: {key}/{lang}: {text!r}", file=sys.stderr)
                return 1

    out = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/java/com/cyberlab/app/i18n/Strings.kt"
    out.parent.mkdir(parents=True, exist_ok=True)

    lines: list[str] = []
    lines.append("package com.cyberlab.app.i18n")
    lines.append("")
    lines.append("// GENERATED by tools/gen_strings.py — edit the table there, not this file.")
    lines.append("")
    lines.append("enum class Lang(val code: String, val native: String, val tag: String) {")
    lines.append('    EN("en", "English", "EN"),')
    lines.append('    CKB("ckb", "کوردی", "KU"),')
    lines.append('    AR("ar", "العربية", "AR"),')
    lines.append("    ;")
    lines.append("    val isRtl: Boolean get() = this != EN")
    lines.append("}")
    lines.append("")
    lines.append("/** Every user-visible string key. */")
    lines.append("enum class K {")
    for key, _, _, _ in TABLE:
        lines.append(f"    {key},")
    lines.append("}")
    lines.append("")
    lines.append("class Strings(val lang: Lang, private val values: Map<K, String>) {")
    lines.append("    operator fun get(key: K): String = values[key] ?: key.name")
    lines.append("    fun f(key: K, vararg args: Any?): String =")
    lines.append("        runCatching { String.format(get(key), *args) }.getOrElse { get(key) }")
    lines.append("    fun missing(): List<K> = K.entries.filter { !values.containsKey(it) }")
    lines.append("}")
    lines.append("")

    for obj, lang, idx in (("EnStrings", "EN", 1), ("KuStrings", "CKB", 2), ("ArStrings", "AR", 3)):
        lines.append(f"val {obj} = Strings(")
        lines.append(f"    Lang.{lang},")
        lines.append("    mapOf(")
        for row in TABLE:
            lines.append(f'        K.{row[0]} to "{escape(row[idx])}",')
        lines.append("    ),")
        lines.append(")")
        lines.append("")

    lines.append("fun stringsFor(lang: Lang): Strings = when (lang) {")
    lines.append("    Lang.EN -> EnStrings")
    lines.append("    Lang.CKB -> KuStrings")
    lines.append("    Lang.AR -> ArStrings")
    lines.append("}")
    lines.append("")

    out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"wrote {out} ({len(TABLE)} keys x 3 languages)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
