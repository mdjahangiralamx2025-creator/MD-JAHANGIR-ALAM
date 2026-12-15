import os
import sys
import io
import csv
import re
import json
import html
import time
import shutil
import base64
import random
import string
import zipfile
import atexit
import subprocess
import threading
from datetime import datetime
from urllib.parse import quote
from concurrent.futures import ThreadPoolExecutor, as_completed

if sys.platform == "win32":
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass


def _ensure_pkg(import_name, pip_name=None):
    try:
        return __import__(import_name)
    except ImportError:
        pkg = pip_name or import_name
        print(f"Installing {pkg}...")
        subprocess.check_call([sys.executable, "-m", "pip", "install", "-U", pkg])
        return __import__(import_name)


requests = _ensure_pkg("requests")
urllib3 = _ensure_pkg("urllib3")
openpyxl = _ensure_pkg("openpyxl")
telebot = _ensure_pkg("telebot", "pyTelegramBotAPI")

from requests.adapters import HTTPAdapter
from openpyxl import Workbook
from openpyxl.cell import WriteOnlyCell
from openpyxl.styles import Font, PatternFill, Alignment
from openpyxl.utils import get_column_letter
from telebot import apihelper
from telebot.types import (
    ReplyKeyboardMarkup,
    KeyboardButton,
    InlineKeyboardMarkup,
    InlineKeyboardButton,
)

urllib3.disable_warnings(urllib3.exceptions.InsecureRequestWarning)
apihelper.CONNECT_TIMEOUT = 30
apihelper.READ_TIMEOUT = 120

# ============================================================
# কনফিগারেশন
# ============================================================
BOT_TOKEN = "8672055992:AAE-dq9FHbCnckGwODXgmgKsaqBSmiR6E_w"
PRIMARY_ADMIN_ID = 8890963517
CONFIG_FILE = "bot1_config.json"
REPORTS_DIR = "saved_reports"
BACKUPS_DIR = "backups"
os.makedirs(REPORTS_DIR, exist_ok=True)
os.makedirs(BACKUPS_DIR, exist_ok=True)

bot = telebot.TeleBot(BOT_TOKEN.strip(), threaded=True, num_threads=16)
config_lock = threading.Lock()
backup_lock = threading.Lock()
_backup_event = threading.Event()
_db_dirty = False
_emergency_sent = False
user_state = {}
thread_local = threading.local()

USER_AGENTS_POOL = [
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36",
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36",
]

# ============================================================
# A-Z কাস্টম প্রিমিয়াম ইমোজি ও বাটন কালার
# ============================================================
DEFAULT_CUSTOM_EMOJIS = {
    "bolt": "⚡", "globe": "🌐", "chart": "📊", "folder": "📁",
    "cookie": "🍪", "live": "🟢", "dead": "🔴", "cp": "🟠",
    "crown": "👑", "user": "👤", "users": "👥", "id": "🆔",
    "lock": "🔒", "unlock": "🔓", "check": "✅", "cross": "❌",
    "warn": "⚠️", "megaphone": "📢", "chat": "💬", "sos": "🆘",
    "lang": "🌍", "gear": "⚙️", "plus": "➕", "minus": "➖",
    "trash": "🗑️", "refresh": "🔄", "back": "⬅️", "clock": "⏰",
    "cal": "📅", "box": "📦", "card": "💳", "money": "💰",
    "withdraw": "💸", "task": "🎯", "shop": "🛒", "art": "🎨",
    "smile": "✨", "scroll": "📜", "link": "🔗", "thumb": "👍",
    "flag_en": "🇺🇸", "flag_bn": "🇧🇩", "flag_hi": "🇮🇳", "flag_ur": "🇵🇰",
    "flag_ru": "🇷🇺", "flag_ar": "🇸🇦", "flag_es": "🇪🇸", "flag_pt": "🇧🇷",
    "flag_id": "🇮🇩", "flag_tr": "🇹🇷", "flag_fr": "🇫🇷", "flag_zh": "🇨🇳",
}

DEFAULT_BTN_COLORS = {
    "check": "success",
    "excel": "primary",
    "report": "primary",
    "proxy": "primary",
    "support": "primary",
    "lang": "primary",
    "admin": "danger",
    "wallet": "success",
    "referral": "primary",
    "withdraw": "danger",
    "tasks": "primary",
    "shop": "success",
    "join": "primary",
    "verify": "success",
    "refresh": "primary",
    "back": "danger",
    "yes": "success",
    "no": "danger",
}


def default_config():
    return {
        "bot_name": "𝑬𝒂𝒔𝒚 𝑰𝒏𝒄𝒐𝒎𝒆 𝑱𝒐𝒃𝒔 𝑩𝒐𝒕",
        "workers": 100,
        "public_mode": True,
        "startup_admin_ping": True,
        "auto_backup_enabled": True,
        "realtime_sync_enabled": True,
        "auto_backup_mins": 30,
        "backup_bot_token": "",
        "backup_msg_ids": {},
        "admins": [PRIMARY_ADMIN_ID],
        "allowed_users": [],
        "banned_users": [],
        "proxy": "",
        "proxy_enabled": False,
        "proxy_style": "exact",
        "user_proxy_btn_visible": True,
        "user_can_set_proxy": True,
        "user_proxies": {},
        "force_join": True,
        "channel_username": "@EasyIncomeJobs",
        "channel_url": "https://t.me/EasyIncomeJobs",
        "group_url": "https://t.me/EasyIncomeJobsChat",
        "force_join_text": "{lock} Join Our Channel to Use {bot_name}",
        "verified_text": "{check} Thanks! You can use the bot now.",
        "custom_emojis": {},
        "colors_enabled": True,
        "btn_colors": dict(DEFAULT_BTN_COLORS),
        "modules": {
            "wallet": False,
            "referral": False,
            "withdraw": False,
            "tasks": False,
            "shop": False,
        },
        "currency": "$",
        "referral_reward": 0.10,
        "referral_note": "Invite friends with your link and earn per verified user!",
        "min_withdraw": 1.0,
        "withdraw_methods": "Binance Pay, USDT TRC20, bKash, Nagad",
        "withdraw_requests": [],
        "tasks_list": [],
        "task_submissions": [],
        "products": [],
        "orders": [],
        "users": {},
        "excel_settings": {},
        "support_tickets": [],
    }


def _migrate_cfg(data):
    base = default_config()
    if not isinstance(data, dict):
        return base
    for k, v in base.items():
        if k not in data:
            data[k] = v
        elif isinstance(v, dict) and isinstance(data.get(k), dict):
            for sk, sv in v.items():
                data[k].setdefault(sk, sv)
    admins = [int(x) for x in data.get("admins", []) if str(x).lstrip("-").isdigit()]
    if PRIMARY_ADMIN_ID not in admins:
        admins.insert(0, PRIMARY_ADMIN_ID)
    data["admins"] = list(dict.fromkeys(admins))
    if not data.get("bot_name"):
        data["bot_name"] = base["bot_name"]
    for _, u in data.get("users", {}).items():
        if isinstance(u, dict):
            u.setdefault("balance", 0.0)
            u.setdefault("referred_by", None)
            u.setdefault("ref_count", 0)
            u.setdefault("ref_credited", False)
            u.setdefault("file_history", [])
            u.setdefault("daily", {})
            u.setdefault("total_files", 0)
            u.setdefault("total_checked", 0)
            u.setdefault("total_live", 0)
            u.setdefault("total_dead", 0)
            u.setdefault("total_cp", 0)
    return data


def load_cfg():
    for path in (CONFIG_FILE, CONFIG_FILE + ".bak", os.path.join(BACKUPS_DIR, "auto_backup_latest.json")):
        if os.path.exists(path):
            try:
                with open(path, "r", encoding="utf-8") as f:
                    return _migrate_cfg(json.load(f))
            except Exception:
                pass
    cfg = default_config()
    save_cfg(cfg, trigger_sync=False)
    return cfg


def save_cfg(cfg, trigger_sync=True):
    global _db_dirty
    with config_lock:
        tmp = CONFIG_FILE + ".tmp"
        bak = CONFIG_FILE + ".bak"
        latest = os.path.join(BACKUPS_DIR, "auto_backup_latest.json")
        raw_json = json.dumps(cfg, indent=2, ensure_ascii=False)
        with open(tmp, "w", encoding="utf-8") as f:
            f.write(raw_json)
            f.flush()
            try:
                os.fsync(f.fileno())
            except Exception:
                pass
        if os.path.exists(CONFIG_FILE):
            try:
                shutil.copy2(CONFIG_FILE, bak)
            except Exception:
                pass
        os.replace(tmp, CONFIG_FILE)
        try:
            shutil.copy2(CONFIG_FILE, latest)
        except Exception:
            pass
    if trigger_sync:
        _db_dirty = True
        _backup_event.set()


bot1_config = load_cfg()

# ============================================================
# প্রতি মিলিসেকেন্ড অটো ব্যাকআপ + লাইভ টেলিগ্রাম সিঙ্ক + ইমার্জেন্সি রিকভারি
# ============================================================


def create_local_backup(include_zip=False, save_snapshot=True):
    with backup_lock:
        save_cfg(bot1_config, trigger_sync=False)
        now_s = datetime.now().strftime("%d-%m-%Y_%H-%M-%S")
        latest_json = os.path.join(BACKUPS_DIR, "auto_backup_latest.json")
        if save_snapshot:
            hist_json = os.path.join(BACKUPS_DIR, f"backup_{now_s}.json")
            shutil.copy2(CONFIG_FILE, hist_json)
            json_files = sorted(
                [f for f in os.listdir(BACKUPS_DIR) if f.startswith("backup_") and f.endswith(".json")],
                reverse=True,
            )
            for old_f in json_files[20:]:
                try:
                    os.remove(os.path.join(BACKUPS_DIR, old_f))
                except Exception:
                    pass

        zip_path = None
        if include_zip:
            zip_path = os.path.join(BACKUPS_DIR, f"full_backup_{now_s}.zip")
            with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as zf:
                zf.write(CONFIG_FILE, CONFIG_FILE)
                if os.path.isdir(REPORTS_DIR):
                    for root, _, files in os.walk(REPORTS_DIR):
                        for fn in files:
                            fp = os.path.join(root, fn)
                            zf.write(fp, os.path.relpath(fp, "."))
            zips = sorted(
                [f for f in os.listdir(BACKUPS_DIR) if f.startswith("full_backup_") and f.endswith(".zip")],
                reverse=True,
            )
            for old_z in zips[5:]:
                try:
                    os.remove(os.path.join(BACKUPS_DIR, old_z))
                except Exception:
                    pass
        return latest_json, zip_path


def _send_file_via_bot_api(token, chat_id, file_path, caption=""):
    if not token or not file_path or not os.path.exists(file_path):
        return None
    url = f"https://api.telegram.org/bot{token.strip()}/sendDocument"
    for _ in range(3):
        try:
            with open(file_path, "rb") as f:
                r = requests.post(
                    url,
                    data={"chat_id": str(chat_id), "caption": caption, "parse_mode": "HTML", "disable_notification": "true"},
                    files={"document": (os.path.basename(file_path), f)},
                    timeout=90,
                )
            if r.status_code == 200:
                return r.json().get("result", {}).get("message_id")
            if r.status_code in (401, 403, 404):
                return None
        except Exception:
            time.sleep(2)
    return None


def _upsert_live_backup_msg(token, chat_id, file_path, caption):
    if not token or not file_path or not os.path.exists(file_path):
        return False
    msg_ids = bot1_config.setdefault("backup_msg_ids", {})
    old_mid = msg_ids.get(str(chat_id))
    if old_mid:
        url = f"https://api.telegram.org/bot{token.strip()}/editMessageMedia"
        try:
            with open(file_path, "rb") as f:
                r = requests.post(
                    url,
                    data={
                        "chat_id": str(chat_id),
                        "message_id": str(old_mid),
                        "media": json.dumps({"type": "document", "media": "attach://doc", "caption": caption, "parse_mode": "HTML"}),
                    },
                    files={"doc": (os.path.basename(file_path), f)},
                    timeout=90,
                )
            if r.status_code == 200:
                return True
            err_l = r.text.lower()
            if "message is not modified" in err_l:
                return True
            if r.status_code in (401, 403):
                return False
        except Exception:
            pass
    new_mid = _send_file_via_bot_api(token, chat_id, file_path, caption)
    if new_mid:
        msg_ids[str(chat_id)] = new_mid
        save_cfg(bot1_config, trigger_sync=False)
        return True
    return False


def trigger_emergency_backup(reason="Unexpected Error"):
    global _emergency_sent
    if _emergency_sent:
        return
    _emergency_sent = True
    try:
        latest_json, zip_path = create_local_backup(include_zip=True)
        now_s = datetime.now().strftime("%d-%m-%Y %I:%M %p")
        cap = (
            f"🚨 <b>EMERGENCY AUTO BACKUP</b>\n"
            f"⚠️ Reason: <code>{html.escape(str(reason)[:120])}</code>\n"
            f"📅 {now_s} | 👥 Users: <b>{len(bot1_config.get('users',{}))}</b>\n"
            f"💾 Data also saved on VPS in <code>backups/</code>."
        )
        alt_tok = (bot1_config.get("backup_bot_token") or "").strip()
        target_file = zip_path or latest_json
        for aid in bot1_config.get("admins", [PRIMARY_ADMIN_ID]):
            sent = False
            if alt_tok:
                sent = bool(_send_file_via_bot_api(alt_tok, aid, target_file, cap))
            if not sent:
                _send_file_via_bot_api(BOT_TOKEN, aid, target_file, cap)
    except Exception as e:
        print(f"Emergency backup error: {e}")


def realtime_backup_worker():
    global _db_dirty
    last_tg_sync = 0.0
    last_snapshot = time.time()
    time.sleep(5)
    while True:
        try:
            _backup_event.wait(timeout=60)
            _backup_event.clear()
            now_t = time.time()

            # প্রতি নির্ধারিত মিনিটে VPS-এ টাইমস্ট্যাম্প স্ন্যাপশট
            mins = max(5, int(bot1_config.get("auto_backup_mins", 30) or 30))
            if now_t - last_snapshot >= mins * 60:
                create_local_backup(include_zip=False, save_snapshot=True)
                last_snapshot = now_t
                _db_dirty = True

            # কোনো ডাটা বদলালেই রিয়েল-টাইম লাইভ টেলিগ্রাম সিঙ্ক (স্প্যাম ছাড়া)
            if _db_dirty and bot1_config.get("auto_backup_enabled", True) and bot1_config.get("realtime_sync_enabled", True):
                if now_t - last_tg_sync < 8:
                    time.sleep(8 - (now_t - last_tg_sync))
                _db_dirty = False
                last_tg_sync = time.time()
                latest_json = os.path.join(BACKUPS_DIR, "auto_backup_latest.json")
                if os.path.exists(latest_json):
                    now_s = datetime.now().strftime("%d-%m-%Y %I:%M:%S %p")
                    cap = (
                        f"⚡ <b>Live Real-Time DB Backup</b>\n"
                        f"🕒 Updated: <b>{now_s}</b>\n"
                        f"👥 Total Users: <b>{len(bot1_config.get('users',{}))}</b>"
                    )
                    alt_tok = (bot1_config.get("backup_bot_token") or "").strip()
                    for aid in bot1_config.get("admins", [PRIMARY_ADMIN_ID]):
                        ok = _upsert_live_backup_msg(BOT_TOKEN, aid, latest_json, cap)
                        if not ok and alt_tok:
                            _send_file_via_bot_api(alt_tok, aid, latest_json, "🚨 Main bot unreachable! Live DB Backup\n" + cap)
        except Exception as e:
            print(f"Backup loop error: {e}")
            time.sleep(5)


atexit.register(lambda: create_local_backup(include_zip=False, save_snapshot=True))

# ============================================================
# ইমোজি, স্টাইলড বাটন ও Safe Telegram Helpers
# ============================================================


def em(key):
    fallback = DEFAULT_CUSTOM_EMOJIS.get(key, "")
    cid = str(bot1_config.get("custom_emojis", {}).get(key, "")).strip()
    if cid.isdigit():
        return f'<tg-emoji emoji-id="{cid}">{fallback}</tg-emoji>'
    return fallback


def em_plain(key):
    return DEFAULT_CUSTOM_EMOJIS.get(key, "")


def btn_emoji_id(key):
    cid = str(bot1_config.get("custom_emojis", {}).get(key, "")).strip()
    return cid if cid.isdigit() else ""


def btn_style(color_key):
    if not bot1_config.get("colors_enabled", True):
        return ""
    s = bot1_config.get("btn_colors", {}).get(color_key, "")
    return s if s in ("primary", "success", "danger") else ""


class StyledKeyboardButton(KeyboardButton):
    def __init__(self, text, style="", icon_custom_emoji_id="", **kwargs):
        super().__init__(text=text, **kwargs)
        self._btn_style = style or ""
        self._icon_id = icon_custom_emoji_id or ""

    def to_dict(self):
        d = super().to_dict()
        if self._btn_style in ("primary", "success", "danger"):
            d["style"] = self._btn_style
        if self._icon_id and str(self._icon_id).isdigit():
            d["icon_custom_emoji_id"] = str(self._icon_id)
        return d


class StyledInlineKeyboardButton(InlineKeyboardButton):
    def __init__(self, text, style="", icon_custom_emoji_id="", **kwargs):
        super().__init__(text=text, **kwargs)
        self._btn_style = style or ""
        self._icon_id = icon_custom_emoji_id or ""

    def to_dict(self):
        d = super().to_dict()
        if self._btn_style in ("primary", "success", "danger"):
            d["style"] = self._btn_style
        if self._icon_id and str(self._icon_id).isdigit():
            d["icon_custom_emoji_id"] = str(self._icon_id)
        return d


def kb_btn(text, color_key="", emoji_key=""):
    return StyledKeyboardButton(
        text,
        style=btn_style(color_key) if color_key else "",
        icon_custom_emoji_id=btn_emoji_id(emoji_key) if emoji_key else "",
    )


def ibtn(text, callback_data=None, url=None, color_key="", emoji_key=""):
    kw = {}
    if callback_data is not None:
        kw["callback_data"] = callback_data
    if url is not None:
        kw["url"] = url
    return StyledInlineKeyboardButton(
        text,
        style=btn_style(color_key) if color_key else "",
        icon_custom_emoji_id=btn_emoji_id(emoji_key) if emoji_key else "",
        **kw,
    )


def back_ibtn(cb="nav:home", label=None):
    return ibtn(label or f"{em_plain('back')} Back", callback_data=cb, color_key="back", emoji_key="back")


def back_inline_markup(cb="nav:home", label=None):
    mk = InlineKeyboardMarkup(row_width=1)
    mk.add(back_ibtn(cb, label))
    return mk


def _strip_tg_emoji_html(s):
    if not isinstance(s, str):
        return s
    return re.sub(r'<tg-emoji[^>]*>(.*?)</tg-emoji>', r'\1', s)


def _strip_markup_styles(markup):
    if not markup:
        return markup
    for attr in ("keyboard", "inline_keyboard"):
        rows = getattr(markup, attr, None)
        if rows:
            for row in rows:
                for b in row:
                    if hasattr(b, "_btn_style"):
                        b._btn_style = ""
                    if hasattr(b, "_icon_id"):
                        b._icon_id = ""
    return markup


def tg_call(func, *args, is_progress_edit=False, **kwargs):
    for attempt in range(5):
        try:
            return func(*args, **kwargs)
        except telebot.apihelper.ApiTelegramException as e:
            msg_s = str(e).lower()
            if e.error_code == 401:
                trigger_emergency_backup("Telegram Bot Token Unauthorized/Banned (401)")
                raise
            if "message is not modified" in msg_s:
                return None
            if e.error_code == 429:
                if is_progress_edit:
                    return None
                m = re.search(r"retry after (\d+)", msg_s)
                wait = int(m.group(1)) + 1 if m else 5
                time.sleep(min(wait, 65))
                continue
            if e.error_code == 400 and attempt < 3:
                if any(w in msg_s for w in ("custom_emoji", "document_invalid", "emoji", "style", "can't parse entities")):
                    new_args = list(args)
                    for i, a in enumerate(new_args):
                        if isinstance(a, str) and "<tg-emoji" in a:
                            new_args[i] = _strip_tg_emoji_html(a)
                    args = tuple(new_args)
                    if "caption" in kwargs and isinstance(kwargs["caption"], str):
                        kwargs["caption"] = _strip_tg_emoji_html(kwargs["caption"])
                    if "text" in kwargs and isinstance(kwargs["text"], str):
                        kwargs["text"] = _strip_tg_emoji_html(kwargs["text"])
                    if "reply_markup" in kwargs:
                        _strip_markup_styles(kwargs["reply_markup"])
                    continue
            if is_progress_edit:
                return None
            raise
        except Exception as e:
            err_s = str(e).lower()
            if any(w in err_s for w in ("timed out", "timeout", "connection", "aborted", "reset", "broken pipe")):
                if is_progress_edit:
                    return None
                time.sleep(min(2 * (attempt + 1), 8))
                continue
            if is_progress_edit:
                return None
            raise
    return None


def send_doc_safe(chat_id, file_path, caption="", parse_mode="HTML", reply_markup=None, timeout=180):
    if not file_path or not os.path.exists(file_path):
        return None
    for attempt in range(5):
        try:
            with open(file_path, "rb") as f:
                return tg_call(
                    bot.send_document,
                    chat_id,
                    f,
                    caption=caption,
                    parse_mode=parse_mode,
                    reply_markup=reply_markup,
                    timeout=timeout,
                )
        except Exception as e:
            err_s = str(e).lower()
            if any(w in err_s for w in ("timed out", "timeout", "connection", "aborted", "reset", "broken pipe")) and attempt < 4:
                time.sleep(2 * (attempt + 1))
                continue
            raise
    return None


def edit_or_send(chat_id, msg_id, text, reply_markup=None, parse_mode="HTML"):
    if msg_id:
        try:
            return tg_call(
                bot.edit_message_text,
                text,
                chat_id,
                msg_id,
                parse_mode=parse_mode,
                reply_markup=reply_markup,
                disable_web_page_preview=True,
            )
        except Exception:
            pass
    return tg_call(
        bot.send_message,
        chat_id,
        text,
        parse_mode=parse_mode,
        reply_markup=reply_markup,
        disable_web_page_preview=True,
    )


# ============================================================
# ইউজার, অ্যাডমিন, ব্যান ও ফোর্স-জয়েন হেল্পার
# ============================================================


def is_admin(uid):
    try:
        uid = int(uid)
    except Exception:
        return False
    return uid == PRIMARY_ADMIN_ID or uid in bot1_config.get("admins", [])


def is_banned(uid):
    if is_admin(uid):
        return False
    return int(uid) in bot1_config.get("banned_users", [])


def is_authorized(uid):
    if is_banned(uid):
        return False
    if is_admin(uid) or bot1_config.get("public_mode", True):
        return True
    return int(uid) in bot1_config.get("allowed_users", [])


def ensure_user(user_obj_or_id, chat_id=None):
    if hasattr(user_obj_or_id, "id"):
        uid = int(user_obj_or_id.id)
        uname = user_obj_or_id.username or ""
        fname = " ".join(filter(None, [getattr(user_obj_or_id, "first_name", ""), getattr(user_obj_or_id, "last_name", "")])).strip()
    else:
        uid = int(user_obj_or_id)
        uname = ""
        fname = ""

    users = bot1_config.setdefault("users", {})
    key = str(uid)
    now_s = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
    is_new_or_profile_change = False
    only_time_change = False
    if key not in users:
        users[key] = {
            "id": uid,
            "username": uname,
            "name": fname or f"User {uid}",
            "lang": "en",
            "lang_chosen": False,
            "joined": now_s,
            "last_active": now_s,
            "total_files": 0,
            "total_checked": 0,
            "total_live": 0,
            "total_dead": 0,
            "total_cp": 0,
            "daily": {},
            "file_history": [],
            "balance": 0.0,
            "referred_by": None,
            "ref_count": 0,
            "ref_credited": False,
        }
        is_new_or_profile_change = True
    else:
        u = users[key]
        if uname and u.get("username") != uname:
            u["username"] = uname
            is_new_or_profile_change = True
        if fname and u.get("name") != fname:
            u["name"] = fname
            is_new_or_profile_change = True
        if u.get("last_active", "")[:16] != now_s[:16]:
            u["last_active"] = now_s
            only_time_change = True

    if is_new_or_profile_change:
        save_cfg(bot1_config, trigger_sync=True)
    elif only_time_change:
        save_cfg(bot1_config, trigger_sync=False)
    return users[key]


def check_force_join(uid):
    if is_admin(uid) or not bot1_config.get("force_join", True):
        return True
    ch = (bot1_config.get("channel_username") or "").strip()
    if not ch:
        return True
    if not ch.startswith("@") and not ch.lstrip("-").isdigit():
        ch = "@" + ch
    try:
        member = bot.get_chat_member(ch, int(uid))
        return member.status in ("member", "administrator", "creator", "restricted")
    except Exception:
        return False


def credit_referral_if_eligible(uid):
    u = bot1_config.get("users", {}).get(str(uid))
    if not u or u.get("ref_credited") or not u.get("referred_by"):
        return
    if not bot1_config.get("modules", {}).get("referral", False):
        return
    ref_id = str(u["referred_by"])
    if ref_id == str(uid) or ref_id not in bot1_config["users"]:
        u["ref_credited"] = True
        save_cfg(bot1_config)
        return
    reward = float(bot1_config.get("referral_reward", 0.10) or 0.0)
    u["ref_credited"] = True
    ref_u = bot1_config["users"][ref_id]
    ref_u["ref_count"] = int(ref_u.get("ref_count", 0)) + 1
    ref_u["balance"] = round(float(ref_u.get("balance", 0.0)) + reward, 4)
    save_cfg(bot1_config)
    cur = bot1_config.get("currency", "$")
    try:
        tg_call(
            bot.send_message,
            int(ref_id),
            f"{em('check')} <b>New Verified Referral!</b>\n{em('user')} User ID: <code>{uid}</code>\n{em('money')} Reward: <b>+{cur}{reward:.2f}</b>",
            parse_mode="HTML",
        )
    except Exception:
        pass


# ============================================================
# ১২টি ভাষা ও ডায়নামিক টেক্সট
# ============================================================
LANGUAGES = {
    "en": ("flag_en", "English"),
    "bn": ("flag_bn", "বাংলা"),
    "hi": ("flag_hi", "हिन्दी"),
    "ur": ("flag_ur", "اردو"),
    "ru": ("flag_ru", "Русский"),
    "ar": ("flag_ar", "العربية"),
    "es": ("flag_es", "Español"),
    "pt": ("flag_pt", "Português"),
    "id": ("flag_id", "Indonesia"),
    "tr": ("flag_tr", "Türkçe"),
    "fr": ("flag_fr", "Français"),
    "zh": ("flag_zh", "中文"),
}

TEXTS = {
    "en": {
        "btn_check": "⚡ Check Cookies",
        "btn_excel": "📊 Excel Columns",
        "btn_report": "📊 My Report",
        "btn_proxy": "🌐 Proxy Settings",
        "btn_support": "💬 Support",
        "btn_lang": "🌍 Language",
        "btn_admin": "👑 Admin Panel",
        "btn_wallet": "💰 Wallet",
        "btn_referral": "👥 Referral",
        "btn_withdraw": "💸 Withdraw",
        "btn_tasks": "🎯 Tasks",
        "btn_shop": "🛒 Shop",
        "choose_lang": "{lang} <b>Choose your language:</b>",
        "lang_saved": "{check} Language updated: <b>{lang_name}</b>",
        "welcome": (
            "{crown} <b>{bot_name}</b>\n\n"
            "{user} <b>User:</b> {uname} (<code>{uid}</code>)\n"
            "{globe} <b>Proxy / Service:</b> {proxy_stat} ({workers} Workers)\n"
            "{chart} <b>Excel Setup:</b> <code>{excel_stat}</code>\n"
            "{lang} <b>Language:</b> {lang_name}\n\n"
            "Tap any button below to start:"
        ),
        "prompt_check": (
            "{bolt} <b>{bot_name} Active!</b>\n"
            "{globe} Service / Proxy: {proxy_stat} ({workers} Workers)\n\n"
            "👉 Send your <b>Excel (.xlsx), CSV (.csv), TXT file, or raw text</b>.\n"
            "{box} <b>Batch Processing: Up to {workers} records at once!</b>\n"
            "{chart} Current Excel Mapping: <code>{excel_stat}</code>"
        ),
        "banned": "{cross} <b>You are banned from using this bot.</b>",
        "access_denied": "{lock} <b>Access Denied!</b> Contact Admin.\n{id} Your ID: <code>{uid}</code>",
        "action_cancelled": "{thumb} Action cancelled.",
        "downloading": "{refresh} Downloading & reading file...",
        "no_accounts": "{cross} No valid Instagram cookies found!",
        "checking_progress": (
            "{bolt} <b>Checking with {workers} Workers... [{done}/{total}]</b>\n\n"
            "{live} 100% Live Cookies: <b>{live_n}</b>\n"
            "{dead} Dead: <b>{dead_n}</b>\n"
            "{cp} Checkpoint: <b>{cp_n}</b>"
        ),
        "check_report": (
            "{task} <b>{workers}-Worker Check Complete!</b>\n"
            "{user} {uname} (<code>{uid}</code>)\n"
            "{cal} <b>{date}</b> | {clock} <b>{time}</b>\n\n"
            "{box} Total Checked: <b>{total}</b>\n"
            "{live} <b>100% Live Cookies: {live_n}</b>\n"
            "{dead} <b>Dead: {dead_n}</b>\n"
            "{cp} <b>Checkpoint: {cp_n}</b>\n\n"
            "{folder} Your Excel (.xlsx) files are attached below:"
        ),
        "cap_live": "🟢 100% Live Cookies: {n} | 📅 {date} | ⏰ {time}",
        "cap_dead": "🔴 Dead: {n} | 📅 {date} | ⏰ {time}",
        "cap_cp": "🟠 Checkpoint: {n} | 📅 {date} | ⏰ {time}",
    },
    "bn": {
        "btn_check": "⚡ কুকি চেক",
        "btn_excel": "📊 Excel কলাম",
        "btn_report": "📊 আমার রিপোর্ট",
        "btn_proxy": "🌐 প্রক্সি সেটিংস",
        "btn_support": "💬 সাপোর্ট",
        "btn_lang": "🌍 ভাষা",
        "btn_admin": "👑 Admin প্যানেল",
        "btn_wallet": "💰 ওয়ালেট",
        "btn_referral": "👥 রেফারেল",
        "btn_withdraw": "💸 উইথড্র",
        "btn_tasks": "🎯 টাস্ক",
        "btn_shop": "🛒 প্রোডাক্ট শপ",
        "choose_lang": "{lang} <b>আপনার ভাষা বেছে নিন:</b>",
        "lang_saved": "{check} ভাষা সেভ হয়েছে: <b>{lang_name}</b>",
        "welcome": (
            "{crown} <b>{bot_name}</b>\n\n"
            "{user} <b>ইউজার:</b> {uname} (<code>{uid}</code>)\n"
            "{globe} <b>প্রক্সি / সার্ভিস:</b> {proxy_stat} ({workers} Workers)\n"
            "{chart} <b>Excel সেটআপ:</b> <code>{excel_stat}</code>\n"
            "{lang} <b>ভাষা:</b> {lang_name}\n\n"
            "নিচের বাটনগুলোতে ক্লিক করুন:"
        ),
        "prompt_check": (
            "{bolt} <b>{bot_name} চালু!</b>\n"
            "{globe} সার্ভিস / প্রক্সি: {proxy_stat} ({workers} Workers)\n\n"
            "👉 আপনার <b>Excel (.xlsx), CSV (.csv), TXT ফাইল বা টেক্সট</b> পাঠান।\n"
            "{box} <b>একসাথে {workers} টি পর্যন্ত প্রসেস হবে!</b>\n"
            "{chart} বর্তমান Excel ম্যাপিং: <code>{excel_stat}</code>"
        ),
        "banned": "{cross} <b>আপনাকে এই বট থেকে ব্যান করা হয়েছে।</b>",
        "access_denied": "{lock} <b>অনুমতি নেই!</b> অ্যাডমিনের সাথে যোগাযোগ করুন।\n{id} ID: <code>{uid}</code>",
        "action_cancelled": "{thumb} Action cancelled.",
        "downloading": "{refresh} ফাইল ডাউনলোড ও রিড হচ্ছে...",
        "no_accounts": "{cross} কোনো ভ্যালিড Instagram কুকি পাওয়া যায়নি!",
        "checking_progress": (
            "{bolt} <b>{workers} ওয়ার্কার দিয়ে চেক চলছে... [{done}/{total}]</b>\n\n"
            "{live} 100% Live Cookies: <b>{live_n}</b>\n"
            "{dead} Dead: <b>{dead_n}</b>\n"
            "{cp} Checkpoint: <b>{cp_n}</b>"
        ),
        "check_report": (
            "{task} <b>{workers}-ওয়ার্কার চেকিং সম্পূর্ণ!</b>\n"
            "{user} {uname} (<code>{uid}</code>)\n"
            "{cal} <b>{date}</b> | {clock} <b>{time}</b>\n\n"
            "{box} মোট চেক: <b>{total}</b>\n"
            "{live} <b>100% Live Cookies: {live_n}</b>\n"
            "{dead} <b>Dead: {dead_n}</b>\n"
            "{cp} <b>Checkpoint: {cp_n}</b>\n\n"
            "{folder} নিচে Excel (.xlsx) ফাইলগুলো দেওয়া হলো:"
        ),
        "cap_live": "🟢 100% Live Cookies: {n} | 📅 {date} | ⏰ {time}",
        "cap_dead": "🔴 Dead: {n} | 📅 {date} | ⏰ {time}",
        "cap_cp": "🟠 Checkpoint: {n} | 📅 {date} | ⏰ {time}",
    },
}

_EXTRA_LANGS = {
    "hi": {"btn_check": "⚡ कुकी चेक", "btn_excel": "📊 Excel कॉलम", "btn_report": "📊 मेरी रिपोर्ट", "btn_proxy": "🌐 प्रॉक्सी", "btn_support": "💬 सहायता", "btn_lang": "🌍 भाषा", "btn_admin": "👑 Admin पैनल"},
    "ur": {"btn_check": "⚡ کوکی چیک", "btn_excel": "📊 Excel کالم", "btn_report": "📊 میری رپورٹ", "btn_proxy": "🌐 پراکسی", "btn_support": "💬 سپورٹ", "btn_lang": "🌍 زبان", "btn_admin": "👑 Admin پینل"},
    "ru": {"btn_check": "⚡ Чекер", "btn_excel": "📊 Excel", "btn_report": "📊 Отчёт", "btn_proxy": "🌐 Прокси", "btn_support": "💬 Поддержка", "btn_lang": "🌍 Язык", "btn_admin": "👑 Админ"},
    "ar": {"btn_check": "⚡ فحص الكوكيز", "btn_excel": "📊 أعمدة Excel", "btn_report": "📊 تقريري", "btn_proxy": "🌐 البروكسي", "btn_support": "💬 الدعم", "btn_lang": "🌍 اللغة", "btn_admin": "👑 الأدمن"},
    "es": {"btn_check": "⚡ Verificar", "btn_excel": "📊 Excel", "btn_report": "📊 Mi Reporte", "btn_proxy": "🌐 Proxy", "btn_support": "💬 Soporte", "btn_lang": "🌍 Idioma", "btn_admin": "👑 Admin"},
    "pt": {"btn_check": "⚡ Checar", "btn_excel": "📊 Excel", "btn_report": "📊 Meu Relatório", "btn_proxy": "🌐 Proxy", "btn_support": "💬 Suporte", "btn_lang": "🌍 Idioma", "btn_admin": "👑 Admin"},
    "id": {"btn_check": "⚡ Cek Cookie", "btn_excel": "📊 Excel", "btn_report": "📊 Laporan Saya", "btn_proxy": "🌐 Proxy", "btn_support": "💬 Bantuan", "btn_lang": "🌍 Bahasa", "btn_admin": "👑 Admin"},
    "tr": {"btn_check": "⚡ Kontrol Et", "btn_excel": "📊 Excel", "btn_report": "📊 Raporum", "btn_proxy": "🌐 Proxy", "btn_support": "💬 Destek", "btn_lang": "🌍 Dil", "btn_admin": "👑 Admin"},
    "fr": {"btn_check": "⚡ Vérifier", "btn_excel": "📊 Excel", "btn_report": "📊 Mon Rapport", "btn_proxy": "🌐 Proxy", "btn_support": "💬 Support", "btn_lang": "🌍 Langue", "btn_admin": "👑 Admin"},
    "zh": {"btn_check": "⚡ 检测", "btn_excel": "📊 Excel 列", "btn_report": "📊 我的报告", "btn_proxy": "🌐 代理设置", "btn_support": "💬 客服支持", "btn_lang": "🌍 语言", "btn_admin": "👑 管理面板"},
}
for _lc, _ov in _EXTRA_LANGS.items():
    _m = dict(TEXTS["en"])
    _m.update(_ov)
    TEXTS[_lc] = _m


def get_lang(uid):
    u = bot1_config.get("users", {}).get(str(uid), {})
    return u.get("lang", "en")


def lang_display(code, for_button=False):
    fkey, name = LANGUAGES.get(code, ("flag_en", "English"))
    return f"{em_plain(fkey)} {name}" if for_button else f"{em(fkey)} {name}"


def t(_target_uid, _text_key, **kw):
    lang = get_lang(_target_uid)
    raw = TEXTS.get(lang, TEXTS["en"]).get(_text_key, TEXTS["en"].get(_text_key, _text_key))
    params = {k: em(k) for k in DEFAULT_CUSTOM_EMOJIS}
    params["bot_name"] = html.escape(bot1_config.get("bot_name", "Bot"))
    params["workers"] = int(bot1_config.get("workers", 100))
    params["uid"] = _target_uid
    params.update(kw)
    try:
        return raw.format(**params)
    except Exception:
        return raw


def user_tag_html(uid):
    u = bot1_config.get("users", {}).get(str(uid), {})
    name = html.escape(u.get("name") or f"User {uid}")
    un = u.get("username", "")
    return f"{name} (@{html.escape(un)})" if un else name


def get_excel_cfg(uid):
    return bot1_config.get("excel_settings", {}).get(
        str(uid), {"sheet": "ALL", "u": "A", "p": "B", "2fa": "C", "c": "D"}
    )


def format_excel_cfg(cfg):
    return f"Sheet:{cfg.get('sheet','ALL')} | U:{cfg.get('u','A')} P:{cfg.get('p','B')} 2FA:{cfg.get('2fa','C')} C:{cfg.get('c','D')}"


def get_reply_keyboard(uid):
    kb = ReplyKeyboardMarkup(resize_keyboard=True, row_width=2)
    kb.add(
        kb_btn(t(uid, "btn_check"), "check", "bolt"),
        kb_btn(t(uid, "btn_excel"), "excel", "chart"),
    )
    row2 = [kb_btn(t(uid, "btn_report"), "report", "chart")]
    if is_admin(uid) or bot1_config.get("user_proxy_btn_visible", True):
        row2.append(kb_btn(t(uid, "btn_proxy"), "proxy", "globe"))
    kb.add(*row2)

    mods = bot1_config.get("modules", {})
    mod_btns = []
    if mods.get("wallet"):
        mod_btns.append(kb_btn(t(uid, "btn_wallet"), "wallet", "money"))
    if mods.get("referral"):
        mod_btns.append(kb_btn(t(uid, "btn_referral"), "referral", "users"))
    if mods.get("withdraw"):
        mod_btns.append(kb_btn(t(uid, "btn_withdraw"), "withdraw", "withdraw"))
    if mods.get("tasks"):
        mod_btns.append(kb_btn(t(uid, "btn_tasks"), "tasks", "task"))
    if mods.get("shop"):
        mod_btns.append(kb_btn(t(uid, "btn_shop"), "shop", "shop"))
    for i in range(0, len(mod_btns), 2):
        kb.add(*mod_btns[i : i + 2])

    kb.add(
        kb_btn(t(uid, "btn_support"), "support", "chat"),
        kb_btn(t(uid, "btn_lang"), "lang", "lang"),
    )
    if is_admin(uid):
        kb.add(kb_btn(t(uid, "btn_admin"), "admin", "crown"))
    return kb


_ACTION_BTN_KEYS = {
    "btn_check": "check",
    "btn_excel": "excel",
    "btn_report": "report",
    "btn_proxy": "proxy",
    "btn_support": "support",
    "btn_lang": "lang",
    "btn_admin": "admin",
    "btn_wallet": "wallet",
    "btn_referral": "referral",
    "btn_withdraw": "withdraw",
    "btn_tasks": "tasks",
    "btn_shop": "shop",
}


def resolve_button_action(text):
    clean = (text or "").strip()
    if not clean:
        return None
    for ld in TEXTS.values():
        for bkey, act in _ACTION_BTN_KEYS.items():
            if ld.get(bkey) == clean:
                return act
    return None


# ============================================================
# ফোর্স-জয়েন (ক্লিন ও কাস্টমাইজেবল)
# ============================================================


def send_force_join_msg(chat_id, msg_id=None):
    ch_url = (bot1_config.get("channel_url") or "https://t.me/EasyIncomeJobs").strip()
    tmpl = bot1_config.get("force_join_text") or "{lock} Join Our Channel to Use {bot_name}"
    params = {k: em(k) for k in DEFAULT_CUSTOM_EMOJIS}
    params["bot_name"] = html.escape(bot1_config.get("bot_name", "Bot"))
    try:
        txt = tmpl.format(**params)
    except Exception:
        txt = tmpl

    mk = InlineKeyboardMarkup(row_width=1)
    mk.add(
        ibtn(f"{em_plain('megaphone')} Join Channel", url=ch_url, color_key="join", emoji_key="megaphone"),
        ibtn(f"{em_plain('check')} Verify", callback_data="fj:verify", color_key="verify", emoji_key="check"),
    )
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


# ============================================================
# প্রক্সি সিস্টেম (Global + User Personal Proxy)
# ============================================================


def build_proxy_dict(raw_proxy, style="exact"):
    base = (raw_proxy or "").strip()
    if not base:
        return None
    if base.startswith(("http://", "https://", "socks5://", "socks5h://")):
        m = re.search(r":(\d+)(?:$|/)", base)
        if not m or not (1 <= int(m.group(1)) <= 65535):
            return None
        return {"http": base, "https": base}
    if "@" in base:
        creds, hp = base.rsplit("@", 1)
        if ":" not in hp or ":" not in creds:
            return None
        host, port = hp.split(":", 1)
        if not host.strip() or not port.isdigit() or not (1 <= int(port) <= 65535):
            return None
        u, p = creds.split(":", 1)
        url = f"http://{quote(u, safe='-._~')}:{quote(p, safe='-._~')}@{host.strip()}:{port}"
        return {"http": url, "https": url}
    parts = base.split(":")
    if len(parts) == 4:
        host, port, user, pwd = [x.strip() for x in parts]
        if not host or "." not in host or not port.isdigit() or not (1 <= int(port) <= 65535) or not user or not pwd:
            return None
        rand_sess = "".join(random.choices(string.ascii_lowercase + string.digits, k=8))
        if style == "region_us":
            uc = re.sub(r"-session-[a-zA-Z0-9]+", "", user)
            if "-region-" not in uc:
                uc = f"{uc}-region-us"
            user = f"{uc}-session-{rand_sess}"
        elif "-session-" in user:
            user = re.sub(r"-session-[a-zA-Z0-9]+", f"-session-{rand_sess}", user)
        url = f"http://{quote(user, safe='-._~')}:{quote(pwd, safe='-._~')}@{host}:{port}"
        return {"http": url, "https": url}
    if len(parts) == 2:
        host, port = parts[0].strip(), parts[1].strip()
        if not host or "." not in host or not port.isdigit() or not (1 <= int(port) <= 65535):
            return None
        url = f"http://{host}:{port}"
        return {"http": url, "https": url}
    return None


def test_proxy_connection(raw_proxy):
    styles = ["exact"]
    if len(raw_proxy.strip().split(":")) == 4 and "-region-" not in raw_proxy:
        styles.append("region_us")
    reason = "Invalid Proxy Format! Use IP:PORT:USER:PASS or IP:PORT"
    for st in styles:
        proxies = build_proxy_dict(raw_proxy, style=st)
        if not proxies:
            return False, "exact", reason
        sess = requests.Session()
        try:
            res = sess.get("https://www.instagram.com/robots.txt", proxies=proxies, timeout=10, verify=False)
            if res.status_code in (200, 301, 302):
                exit_ip = "Connected (Instagram OK)"
                try:
                    ir = sess.get("https://api.ipify.org?format=json", proxies=proxies, timeout=5, verify=False)
                    if ir.status_code == 200:
                        exit_ip = ir.json().get("ip", exit_ip)
                except Exception:
                    pass
                return True, st, exit_ip
            reason = f"Instagram HTTP {res.status_code}"
        except requests.exceptions.ProxyError as e:
            reason = "Wrong Username/Password (407)" if ("407" in str(e) or "Authentication" in str(e)) else "Dead / Connection Failed"
        except requests.exceptions.ConnectTimeout:
            reason = "Proxy Connect Timeout"
        except requests.exceptions.ReadTimeout:
            reason = "Proxy Read Timeout"
        except Exception as e:
            reason = str(e)[:60]
        finally:
            sess.close()
    return False, "exact", reason


def is_global_proxy_active():
    return bool(bot1_config.get("proxy_enabled", False) and bot1_config.get("proxy", "").strip())


def get_user_proxy_cfg(uid):
    return bot1_config.get("user_proxies", {}).get(str(uid), {"mode": "default", "proxy": "", "style": "exact"})


def get_effective_proxy_dict(uid):
    if not is_admin(uid) and bot1_config.get("user_can_set_proxy", True):
        up = get_user_proxy_cfg(uid)
        mode = up.get("mode", "default")
        if mode == "off":
            return None
        if mode == "custom" and up.get("proxy", "").strip():
            return build_proxy_dict(up["proxy"], style=up.get("style", "exact"))
    if is_global_proxy_active():
        return build_proxy_dict(bot1_config["proxy"], style=bot1_config.get("proxy_style", "exact"))
    return None


def proxy_status_label(uid):
    if not is_admin(uid) and bot1_config.get("user_can_set_proxy", True):
        up = get_user_proxy_cfg(uid)
        mode = up.get("mode", "default")
        if mode == "off":
            return f"{em('dead')} Local IP"
        if mode == "custom" and up.get("proxy", "").strip():
            return f"{em('live')} ON (Your Proxy)"
    if is_global_proxy_active():
        return f"{em('live')} ON"
    return f"{em('dead')} Local IP"


def get_fast_local_session():
    sess = getattr(thread_local, "fast_sess", None)
    if sess is None:
        sess = requests.Session()
        ad = HTTPAdapter(pool_connections=16, pool_maxsize=16)
        sess.mount("https://", ad)
        sess.mount("http://", ad)
        thread_local.fast_sess = sess
    sess.cookies.clear()
    return sess


# ============================================================
# এক্সেল, CSV, TXT, JSON পার্সার ও ফাস্ট এক্সেল রাইটার
# ============================================================


def col_to_idx(col_str):
    s = (col_str or "").strip().upper()
    if not s or s in ("-", "NONE", "0"):
        return None
    if s.isdigit():
        return max(0, int(s) - 1)
    idx = 0
    for ch in s:
        if "A" <= ch <= "Z":
            idx = idx * 26 + (ord(ch) - ord("A") + 1)
    return idx - 1 if idx > 0 else None


def json_cookies_to_raw_string(json_text):
    try:
        data = json.loads(json_text)
        if isinstance(data, list):
            pairs = [
                f"{it['name']}={it['value']}"
                for it in data
                if isinstance(it, dict) and "name" in it and "value" in it
            ]
            if pairs:
                return "; ".join(pairs)
        elif isinstance(data, dict) and "sessionid" in data:
            return "; ".join(f"{k}={v}" for k, v in data.items())
    except Exception:
        pass
    return None


def extract_account(raw_line, preset_u="", preset_p="", preset_2fa=""):
    line = " ".join(str(raw_line or "").strip().split())
    if not line:
        return None
    if line.startswith("[") or line.startswith("{"):
        conv = json_cookies_to_raw_string(line)
        if conv:
            line = conv

    u = preset_u.strip()
    p = preset_p.strip() or "pass"
    two_fa = re.sub(r"[^A-Za-z2-7]", "", preset_2fa.strip().upper())
    if not (14 <= len(two_fa) <= 64):
        two_fa = ""

    if not preset_u:
        if "||" in line:
            front, _ = line.split("||", 1)
            sep = ":" if ":" in front else ("|" if "|" in front else None)
            if sep:
                fp = front.split(sep)
                if len(fp) >= 1:
                    u = fp[0].strip()
                if len(fp) >= 2 and fp[1].strip():
                    p = fp[1].strip()
                if len(fp) >= 3:
                    c2 = re.sub(r"[^A-Za-z2-7]", "", fp[2].strip().upper())
                    if 14 <= len(c2) <= 64:
                        two_fa = c2
        else:
            parts = line.split("|")
            if len(parts) >= 1 and not any(x in parts[0] for x in ["sessionid=", "android-", "instagram", "mid="]):
                u = parts[0].strip()
            if len(parts) >= 2 and parts[1].strip() and not any(x in parts[1] for x in ["sessionid=", "android-", "instagram", "mid="]):
                p = parts[1].strip()
            if len(parts) >= 3:
                c2 = re.sub(r"[^A-Za-z2-7]", "", parts[2].strip().upper())
                if 14 <= len(c2) <= 64 and not any(x in parts[2].lower() for x in ["sessionid=", "android-", "mid=", "authorization="]):
                    two_fa = c2

    raw_sessionid = ""
    sm = re.search(r'sessionid\s*=\s*"?([^"\s;|]+)"?', line)
    if sm:
        raw_sessionid = sm.group(1).strip().strip('"').strip("'")
    else:
        bm = re.search(r"Bearer\s+IGT[|:]2[|:]([a-zA-Z0-9_\-=]+)", line)
        if bm:
            try:
                dec = base64.b64decode(bm.group(1) + "==").decode("utf-8", errors="ignore")
                sb = re.search(r'"sessionid"\s*:\s*"([^"]+)"', dec)
                if sb:
                    raw_sessionid = sb.group(1).strip()
            except Exception:
                pass
    if not raw_sessionid:
        return None

    uid_m = re.search(r"(?:ds_user_id|IG-U-DS-USER-ID)=([^\s;|]+)", line, re.IGNORECASE)
    ds_user_id = uid_m.group(1).strip() if uid_m else (re.match(r"^(\d+)", raw_sessionid).group(1) if re.match(r"^(\d+)", raw_sessionid) else "")
    if not u or u == "user":
        u = f"user_{ds_user_id}" if ds_user_id else f"user_{random.randint(1000,9999)}"

    def _m(pat, default=""):
        mm = re.search(pat, line, re.IGNORECASE)
        return mm.group(1).strip() if mm else default

    mid = _m(r"(?:mid|X-MID)=([^\s;|]+)")
    csrf = _m(r"csrftoken=([^\s;|]+)", "".join(random.choices(string.ascii_letters + string.digits, k=32)))
    ig_did = _m(r"ig_did=([^\s;|]+)", "BC1D7414-6A88-404F-95B6-69E739395ED4")
    datr = _m(r"datr=([^\s;|]+)", "".join(random.choices(string.ascii_letters + string.digits + "_-", k=24)))
    rur = _m(r"(?:rur|IG-U-RUR)=([^\s;|]+)").replace("\\054", "%2C").replace(",", "%2C").strip('"')

    ck_parts = [f"sessionid={raw_sessionid}", f"ds_user_id={ds_user_id}", f"mid={mid}", f"ig_did={ig_did}", f"datr={datr}", f"csrftoken={csrf}"]
    if rur:
        ck_parts.append(f"rur={rur}")

    return {
        "username": u,
        "password": p,
        "two_fa": two_fa,
        "cookies": "; ".join(ck_parts),
        "sessionid": raw_sessionid,
        "csrftoken": csrf,
        "ds_user_id": ds_user_id,
        "mid": mid,
        "ig_did": ig_did,
        "datr": datr,
        "rur": rur,
    }


def _parse_row_list(cols, u_idx, p_idx, t_idx, c_idx):
    if not any(cols):
        return None
    get_c = lambda i: cols[i] if (i is not None and 0 <= i < len(cols)) else ""
    vu, vp, v2, vc = get_c(u_idx), get_c(p_idx), get_c(t_idx), get_c(c_idx)
    if vu.lower() in ("username", "user", "account", "id") and ("cookie" in vc.lower() or "pass" in vp.lower()):
        return None
    if vc and (any(k in vc for k in ("sessionid", "Bearer IGT", "mid=")) or vc.startswith("[")):
        acc = extract_account(vc, preset_u=vu, preset_p=vp, preset_2fa=v2)
        if acc:
            return acc
    joined = "|".join([c for c in cols if c])
    if any(k in joined for k in ("sessionid=", "Bearer IGT", "mid=")):
        return extract_account(joined)
    return None


def parse_input_file_or_text(raw_text):
    accounts = []
    stripped = (raw_text or "").strip()
    if not stripped:
        return accounts
    if stripped.startswith("["):
        conv = json_cookies_to_raw_string(stripped)
        if conv:
            acc = extract_account(conv)
            if acc:
                return [acc]
    for line in stripped.splitlines():
        line = line.strip()
        if line and any(k in line for k in ("sessionid", "Bearer IGT", "mid=")):
            acc = extract_account(line)
            if acc:
                accounts.append(acc)
    return accounts


def parse_csv_accounts(raw_text, uid):
    accounts = []
    cfg = get_excel_cfg(uid)
    u_idx = col_to_idx(cfg.get("u", "A"))
    p_idx = col_to_idx(cfg.get("p", "B"))
    t_idx = col_to_idx(cfg.get("2fa", "C"))
    c_idx = col_to_idx(cfg.get("c", "D"))
    try:
        reader = csv.reader(io.StringIO(raw_text))
        for row in reader:
            cols = [str(c).strip() if c is not None else "" for c in row]
            acc = _parse_row_list(cols, u_idx, p_idx, t_idx, c_idx)
            if acc:
                accounts.append(acc)
    except Exception as e:
        print(f"CSV parse error: {e}")
    return accounts or parse_input_file_or_text(raw_text)


def parse_excel_accounts(file_path, uid):
    accounts = []
    cfg = get_excel_cfg(uid)
    u_idx = col_to_idx(cfg.get("u", "A"))
    p_idx = col_to_idx(cfg.get("p", "B"))
    t_idx = col_to_idx(cfg.get("2fa", "C"))
    c_idx = col_to_idx(cfg.get("c", "D"))
    sheet_sel = str(cfg.get("sheet", "ALL")).strip()
    try:
        wb = openpyxl.load_workbook(file_path, data_only=True, read_only=True)
        if sheet_sel.upper() == "ALL":
            sheets = wb.worksheets
        elif sheet_sel.isdigit():
            idx = int(sheet_sel) - 1
            sheets = [wb.worksheets[idx]] if 0 <= idx < len(wb.worksheets) else wb.worksheets
        elif sheet_sel in wb.sheetnames:
            sheets = [wb[sheet_sel]]
        else:
            sheets = wb.worksheets
        for sh in sheets:
            for row in sh.iter_rows(values_only=True):
                if not row:
                    continue
                cols = [str(c).strip() if c is not None else "" for c in row]
                acc = _parse_row_list(cols, u_idx, p_idx, t_idx, c_idx)
                if acc:
                    accounts.append(acc)
        wb.close()
    except Exception as e:
        print(f"Excel parse error: {e}")
    return accounts


def write_fast_excel(file_path, title, headers, rows, header_bg="1E3A8A"):
    wb = Workbook(write_only=True)
    ws = wb.create_sheet(title=title[:31])
    ws.views.sheetView[0].showGridLines = True
    for i in range(1, len(headers) + 1):
        ws.column_dimensions[get_column_letter(i)].width = 24
    h_font = Font(name="Segoe UI", size=11, bold=True, color="FFFFFF")
    h_fill = PatternFill(start_color=header_bg, end_color=header_bg, fill_type="solid")
    h_align = Alignment(horizontal="center", vertical="center")
    h_cells = []
    for h in headers:
        c = WriteOnlyCell(ws, value=str(h))
        c.font = h_font
        c.fill = h_fill
        c.alignment = h_align
        h_cells.append(c)
    ws.append(h_cells)
    for r in rows:
        ws.append([str(x) if x is not None else "" for x in r])
    wb.save(file_path)
    wb.close()


# ============================================================
# টার্বো Instagram কুকি চেকার (ব্লেজিং স্পিড) + ফাইল হিস্ট্রি সেভ
# ============================================================


def verify_cookie_status_reliable(acc_data, uid):
    proxies = get_effective_proxy_dict(uid)
    headers = {
        "User-Agent": random.choice(USER_AGENTS_POOL),
        "Accept": "application/json, text/plain, */*",
        "X-CSRFToken": acc_data.get("csrftoken", ""),
        "X-IG-App-ID": "936619743392459",
        "X-Requested-With": "XMLHttpRequest",
        "Referer": "https://www.instagram.com/accounts/edit/",
        "Connection": "close" if proxies else "keep-alive",
    }
    for attempt in range(2):
        sess = requests.Session() if proxies else get_fast_local_session()
        try:
            sess.cookies.set("sessionid", acc_data["sessionid"], domain=".instagram.com")
            for ck in ("ds_user_id", "csrftoken", "mid", "ig_did", "datr"):
                if acc_data.get(ck):
                    sess.cookies.set(ck, acc_data[ck], domain=".instagram.com")
            res = sess.get(
                "https://www.instagram.com/api/v1/accounts/edit/web_form_data/",
                headers=headers,
                proxies=proxies,
                timeout=(6, 10),
                allow_redirects=False,
                verify=False,
            )
            txt = res.text.lower()
            if res.status_code in (301, 302):
                loc = res.headers.get("Location", "").lower()
                if "challenge" in loc or "checkpoint" in loc:
                    return "CHECKPOINT", "Checkpoint"
                if "login" in loc:
                    return "DEAD", "Dead"
            if "checkpoint_required" in txt or "challenge_required" in txt:
                return "CHECKPOINT", "Checkpoint"
            if "login_required" in txt or "user_has_logged_out" in txt or res.status_code in (401, 403):
                return "DEAD", "Dead"
            if res.status_code == 200:
                try:
                    data = res.json()
                    if data.get("status") == "ok" and "form_data" in data:
                        ru = data["form_data"].get("username", acc_data["username"])
                        return "LIVE", f"100% Live Cookies (@{ru})"
                except Exception:
                    pass
                return "LIVE", "100% Live Cookies"
            return "DEAD", "Dead"
        except (requests.exceptions.ProxyError, requests.exceptions.Timeout, requests.exceptions.ConnectionError):
            if attempt == 0:
                continue
            return "DEAD", "Dead"
        except Exception:
            return "DEAD", "Dead"
        finally:
            if proxies:
                sess.close()
    return "DEAD", "Dead"


def record_user_job(uid, src_name, total, live, dead, cp, job_id, paths):
    u = ensure_user(uid)
    today = datetime.now().strftime("%Y-%m-%d")
    now_t = datetime.now().strftime("%d-%m-%Y %I:%M %p")
    u["total_files"] = int(u.get("total_files", 0)) + 1
    u["total_checked"] = int(u.get("total_checked", 0)) + total
    u["total_live"] = int(u.get("total_live", 0)) + live
    u["total_dead"] = int(u.get("total_dead", 0)) + dead
    u["total_cp"] = int(u.get("total_cp", 0)) + cp

    d = u.setdefault("daily", {}).setdefault(today, {"files": 0, "checked": 0, "live": 0, "dead": 0, "cp": 0})
    d["files"] += 1
    d["checked"] += total
    d["live"] += live
    d["dead"] += dead
    d["cp"] += cp

    hist = u.setdefault("file_history", [])
    hist.insert(0, {
        "job_id": job_id,
        "name": src_name[:40],
        "dt": now_t,
        "total": total,
        "live": live,
        "dead": dead,
        "cp": cp,
        "files": paths,
    })
    if len(hist) > 40:
        for old in hist[40:]:
            old_dir = os.path.join(REPORTS_DIR, str(uid), old.get("job_id", ""))
            if os.path.isdir(old_dir):
                shutil.rmtree(old_dir, ignore_errors=True)
        u["file_history"] = hist[:40]
    save_cfg(bot1_config)


def process_cookie_checking_fast(accounts, chat_id, status_msg_id, src_name="Raw Text"):
    total = len(accounts)
    max_w = int(bot1_config.get("workers", 100))
    workers = min(max_w, max(1, total))

    live_rows, dead_rows, cp_rows = [], [], []
    checked = 0
    lock = threading.Lock()
    last_edit = 0.0

    def _run(acc):
        st, ds = verify_cookie_status_reliable(acc, chat_id)
        return acc, st, ds

    with ThreadPoolExecutor(max_workers=workers) as ex:
        futures = [ex.submit(_run, acc) for acc in accounts]
        for fut in as_completed(futures):
            acc, status, desc = fut.result()
            now_s = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
            row = [acc.get("username", "user"), acc.get("password", "pass"), acc.get("two_fa", ""), acc.get("cookies", ""), desc, now_s]
            with lock:
                checked += 1
                if status == "LIVE":
                    live_rows.append(row)
                elif status == "CHECKPOINT":
                    cp_rows.append(row)
                else:
                    dead_rows.append(row)

                now_t = time.time()
                if (now_t - last_edit >= 4.0) or (checked == total):
                    last_edit = now_t
                    tg_call(
                        bot.edit_message_text,
                        t(chat_id, "checking_progress", workers=workers, done=checked, total=total, live_n=len(live_rows), dead_n=len(dead_rows), cp_n=len(cp_rows)),
                        chat_id,
                        status_msg_id,
                        parse_mode="HTML",
                        is_progress_edit=True,
                    )

    try:
        now_dt = datetime.now()
        date_str = now_dt.strftime("%d-%m-%Y")
        time_file = now_dt.strftime("%I-%M%p")
        time_disp = now_dt.strftime("%I:%M:%S %p")
        job_id = f"{int(time.time())}_{random.randint(10,99)}"
        job_dir = os.path.join(REPORTS_DIR, str(chat_id), job_id)
        os.makedirs(job_dir, exist_ok=True)

        f_live = os.path.join(job_dir, f"100%_Live_Cookies_{len(live_rows)}_{date_str}_{time_file}.xlsx")
        f_dead = os.path.join(job_dir, f"Dead_{len(dead_rows)}_{date_str}_{time_file}.xlsx")
        f_cp = os.path.join(job_dir, f"Checkpoint_{len(cp_rows)}_{date_str}_{time_file}.xlsx")

        h_cols = ["Username", "Password", "2FA Key", "Clean Cookies", "Status / Details", "Checked At"]
        write_fast_excel(f_live, "100%_Live_Cookies", h_cols, live_rows, "065F46")
        write_fast_excel(f_dead, "Dead", h_cols, dead_rows, "991B1B")
        write_fast_excel(f_cp, "Checkpoint", h_cols, cp_rows, "C2410C")

        record_user_job(
            chat_id, src_name, total, len(live_rows), len(dead_rows), len(cp_rows),
            job_id, {"live": f_live, "dead": f_dead, "cp": f_cp},
        )

        tg_call(
            bot.send_message,
            chat_id,
            t(chat_id, "check_report", workers=workers, uname=user_tag_html(chat_id), date=date_str, time=time_disp, total=total, live_n=len(live_rows), dead_n=len(dead_rows), cp_n=len(cp_rows)),
            parse_mode="HTML",
            reply_markup=get_reply_keyboard(chat_id),
        )

        time.sleep(0.3)
        send_doc_safe(chat_id, f_live, caption=t(chat_id, "cap_live", n=len(live_rows), date=date_str, time=time_disp))
        if len(dead_rows) > 0:
            time.sleep(0.3)
            send_doc_safe(chat_id, f_dead, caption=t(chat_id, "cap_dead", n=len(dead_rows), date=date_str, time=time_disp))
        if len(cp_rows) > 0:
            time.sleep(0.3)
            send_doc_safe(chat_id, f_cp, caption=t(chat_id, "cap_cp", n=len(cp_rows), date=date_str, time=time_disp))

        try:
            bot.delete_message(chat_id, status_msg_id)
        except Exception:
            pass
    except Exception as err:
        tg_call(bot.send_message, chat_id, f"{em('cross')} Error: {html.escape(str(err))}", parse_mode="HTML")


# ============================================================
# মেনু, My Report (All Files + Download), Excel, Proxy, Support
# ============================================================


def send_main_menu(chat_id, show_langs=False):
    ensure_user(chat_id)
    txt = t(
        chat_id,
        "welcome",
        uname=user_tag_html(chat_id),
        proxy_stat=proxy_status_label(chat_id),
        excel_stat=format_excel_cfg(get_excel_cfg(chat_id)),
        lang_name=lang_display(get_lang(chat_id)),
    )
    tg_call(bot.send_message, chat_id, txt, parse_mode="HTML", reply_markup=get_reply_keyboard(chat_id))
    if show_langs:
        send_lang_menu(chat_id)


def send_lang_menu(chat_id, msg_id=None):
    mk = InlineKeyboardMarkup(row_width=3)
    btns = [
        ibtn(lang_display(code, for_button=True), callback_data=f"lang:{code}", color_key="lang", emoji_key=fk)
        for code, (fk, _) in LANGUAGES.items()
    ]
    mk.add(*btns)
    mk.add(back_ibtn("nav:home"))
    edit_or_send(chat_id, msg_id, t(chat_id, "choose_lang"), reply_markup=mk)


def send_excel_menu(chat_id, msg_id=None):
    cfg = get_excel_cfg(chat_id)
    mk = InlineKeyboardMarkup(row_width=1)
    mk.add(
        ibtn("A:User | B:Pass | C:2FA | D:Cookies", callback_data="xl:ALL|A|B|C|D", color_key="excel"),
        ibtn("A:User | B:Pass | C:Cookies (No 2FA)", callback_data="xl:ALL|A|B|-|C", color_key="excel"),
        ibtn("A:Cookies Only", callback_data="xl:ALL|-|-|-|A", color_key="excel"),
        ibtn("Custom Sheet & Columns", callback_data="xl:custom", color_key="yes"),
        back_ibtn("nav:home"),
    )
    txt = f"{em('chart')} <b>Excel / CSV Column Setup</b>\n\nCurrent: <code>{format_excel_cfg(cfg)}</code>"
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_my_report(chat_id, msg_id=None):
    u = ensure_user(chat_id)
    today = datetime.now().strftime("%Y-%m-%d")
    td = u.get("daily", {}).get(today, {"files": 0, "checked": 0, "live": 0, "dead": 0, "cp": 0})
    status = f"{em('crown')} Admin" if is_admin(chat_id) else f"{em('user')} User"

    daily_lines = []
    for dt_k in sorted(u.get("daily", {}).keys(), reverse=True)[:10]:
        dv = u["daily"][dt_k]
        daily_lines.append(
            f"• <b>{dt_k}</b> → {em('folder')}{dv['files']} | {em('cookie')}{dv['checked']} "
            f"({em('live')}{dv['live']} {em('dead')}{dv['dead']} {em('cp')}{dv['cp']})"
        )
    hist_txt = "\n".join(daily_lines) if daily_lines else "• No history yet."

    txt = (
        f"{em('chart')} <b>My Profile & Full Report</b>\n\n"
        f"{em('id')} <b>Profile ID:</b> <code>{chat_id}</code>\n"
        f"{em('user')} <b>Name:</b> {user_tag_html(chat_id)}\n"
        f"{em('lock')} <b>Status:</b> {status}\n"
        f"{em('cal')} <b>Joined:</b> {u.get('joined')}\n"
        f"{em('clock')} <b>Last Active:</b> {u.get('last_active')}\n\n"
        f"{em('cal')} <b>Today ({today}):</b>\n"
        f"• {em('folder')} Files: <b>{td['files']}</b> | {em('cookie')} Checked: <b>{td['checked']}</b>\n"
        f"• {em('live')} Live: <b>{td['live']}</b> | {em('dead')} Dead: <b>{td['dead']}</b> | {em('cp')} CP: <b>{td['cp']}</b>\n\n"
        f"{em('chart')} <b>All-Time Total Stats:</b>\n"
        f"• {em('folder')} Total Files / Jobs: <b>{u.get('total_files',0)}</b>\n"
        f"• {em('cookie')} Total IG Checked: <b>{u.get('total_checked',0)}</b>\n"
        f"• {em('live')} 100% Live Cookies: <b>{u.get('total_live',0)}</b>\n"
        f"• {em('dead')} Dead: <b>{u.get('total_dead',0)}</b>\n"
        f"• {em('cp')} Checkpoint: <b>{u.get('total_cp',0)}</b>\n\n"
        f"{em('scroll')} <b>Date-Wise History:</b>\n{hist_txt}"
    )
    mk = InlineKeyboardMarkup(row_width=2)
    mk.add(
        ibtn(f"{em_plain('refresh')} Refresh", callback_data="rpt:main", color_key="refresh", emoji_key="refresh"),
        ibtn(f"{em_plain('scroll')} My All Files ({len(u.get('file_history', []))})", callback_data="rpt:files:0", color_key="report", emoji_key="scroll"),
    )
    mk.add(back_ibtn("nav:home"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_my_files(chat_id, page=0, msg_id=None, target_uid=None):
    view_uid = target_uid if target_uid is not None else chat_id
    is_adm_view = target_uid is not None and is_admin(chat_id)
    u = ensure_user(view_uid)
    hist = u.get("file_history", [])
    per_page = 6
    total_pages = max(1, (len(hist) + per_page - 1) // per_page)
    page = max(0, min(page, total_pages - 1))
    slice_h = hist[page * per_page : (page + 1) * per_page]

    lines = [f"{em('scroll')} <b>All Checked Files — {user_tag_html(view_uid)}</b> (Total: {len(hist)})\n"]
    mk = InlineKeyboardMarkup(row_width=1)
    if not slice_h:
        lines.append("No files checked yet.")
    else:
        for i, job in enumerate(slice_h, start=page * per_page + 1):
            jname = html.escape(job.get("name", "File"))
            lines.append(
                f"<b>{i}. {jname}</b> ({job.get('dt','')})\n"
                f"   {em('cookie')}{job.get('total',0)} | {em('live')}{job.get('live',0)} | {em('dead')}{job.get('dead',0)} | {em('cp')}{job.get('cp',0)}"
            )
            cb = f"admj:{view_uid}:{job['job_id']}:v" if is_adm_view else f"rpt:job:{job['job_id']}"
            mk.add(ibtn(f"{i}. {job.get('name','File')[:24]} ({job.get('live',0)}L/{job.get('dead',0)}D/{job.get('cp',0)}C)", callback_data=cb, color_key="report"))

    nav = []
    prefix = f"admu:{view_uid}:files" if is_adm_view else "rpt:files"
    if page > 0:
        nav.append(ibtn("⬅️ Prev", callback_data=f"{prefix}:{page-1}", color_key="back"))
    if page < total_pages - 1:
        nav.append(ibtn("Next ➡️", callback_data=f"{prefix}:{page+1}", color_key="refresh"))
    if nav:
        mk.add(*nav)
    back_cb = f"admu:{view_uid}:view" if is_adm_view else "rpt:main"
    mk.add(back_ibtn(back_cb))
    edit_or_send(chat_id, msg_id, "\n".join(lines), reply_markup=mk)


def send_job_detail(chat_id, view_uid, job_id, msg_id=None, is_adm_view=False):
    u = ensure_user(view_uid)
    job = next((j for j in u.get("file_history", []) if j.get("job_id") == job_id), None)
    if not job:
        edit_or_send(chat_id, msg_id, f"{em('cross')} File record not found.", reply_markup=back_inline_markup("rpt:main"))
        return
    txt = (
        f"{em('folder')} <b>File Report Details</b>\n\n"
        f"{em('scroll')} <b>Name:</b> {html.escape(job.get('name',''))}\n"
        f"{em('cal')} <b>Checked:</b> {job.get('dt','')}\n"
        f"{em('box')} <b>Total:</b> <b>{job.get('total',0)}</b>\n"
        f"{em('live')} <b>100% Live Cookies:</b> <b>{job.get('live',0)}</b>\n"
        f"{em('dead')} <b>Dead:</b> <b>{job.get('dead',0)}</b>\n"
        f"{em('cp')} <b>Checkpoint:</b> <b>{job.get('cp',0)}</b>\n\n"
        f"Select a file below to download (.xlsx):"
    )
    mk = InlineKeyboardMarkup(row_width=1)
    p = f"admj:{view_uid}:{job_id}" if is_adm_view else f"rpt:dl:{job_id}"
    mk.add(
        ibtn(f"{em_plain('live')} Download Live ({job.get('live',0)})", callback_data=f"{p}:live", color_key="yes", emoji_key="live"),
        ibtn(f"{em_plain('dead')} Download Dead ({job.get('dead',0)})", callback_data=f"{p}:dead", color_key="no", emoji_key="dead"),
        ibtn(f"{em_plain('cp')} Download Checkpoint ({job.get('cp',0)})", callback_data=f"{p}:cp", color_key="report", emoji_key="cp"),
        ibtn(f"{em_plain('box')} Download All Files", callback_data=f"{p}:all", color_key="refresh", emoji_key="box"),
        back_ibtn(f"admu:{view_uid}:files:0" if is_adm_view else "rpt:files:0", f"{em_plain('back')} Back to Files"),
    )
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_job_files_download(chat_id, view_uid, job_id, kind):
    u = ensure_user(view_uid)
    job = next((j for j in u.get("file_history", []) if j.get("job_id") == job_id), None)
    if not job:
        tg_call(bot.send_message, chat_id, f"{em('cross')} File expired or removed.", parse_mode="HTML")
        return
    files = job.get("files", {})
    dt_s = job.get("dt", "")
    targets = ["live", "dead", "cp"] if kind == "all" else [kind]
    sent_any = False
    for k in targets:
        fp = files.get(k)
        if fp and os.path.exists(fp):
            lbl = {"live": "🟢 100% Live Cookies", "dead": "🔴 Dead", "cp": "🟠 Checkpoint"}[k]
            send_doc_safe(chat_id, fp, caption=f"{lbl}: {job.get(k,0)} | 📅 {dt_s}")
            sent_any = True
            time.sleep(0.3)
    if not sent_any:
        tg_call(bot.send_message, chat_id, f"{em('warn')} File no longer exists on server.", parse_mode="HTML")


def send_proxy_menu(chat_id, msg_id=None):
    is_adm = is_admin(chat_id)
    if is_adm:
        saved = bot1_config.get("proxy", "").strip()
        stat = f"{em('live')} Global Proxy ON" if is_global_proxy_active() else f"{em('dead')} Local IP"
        u_vis = "🟢 ON" if bot1_config.get("user_proxy_btn_visible", True) else "🔴 OFF"
        u_set = "🟢 ON" if bot1_config.get("user_can_set_proxy", True) else "🔴 OFF"
        txt = (
            f"{em('globe')} <b>Admin Global Proxy Manager</b>\n\n"
            f"Status: {stat}\n"
            f"Saved: <code>{html.escape(saved) if saved else 'None'}</code>\n"
            f"User Proxy Button: <b>{u_vis}</b> | Users Own Proxy: <b>{u_set}</b>"
        )
        mk = InlineKeyboardMarkup(row_width=2)
        mk.add(ibtn("➕ Set Global Proxy", callback_data="px:gset", color_key="yes"))
        mk.add(
            ibtn("🔴 Turn OFF" if is_global_proxy_active() else "🟢 Turn ON", callback_data="px:gtoggle", color_key="no" if is_global_proxy_active() else "yes"),
            ibtn("🗑️ Delete Global", callback_data="px:gdel", color_key="no"),
        )
        mk.add(
            ibtn(f"User Btn: {u_vis}", callback_data="px:uvis", color_key="proxy"),
            ibtn(f"User Own Proxy: {u_set}", callback_data="px:uset", color_key="proxy"),
        )
        mk.add(back_ibtn("adm:main", f"{em_plain('back')} Admin Panel"), back_ibtn("nav:home", "🏠 Main Menu"))
        edit_or_send(chat_id, msg_id, txt, reply_markup=mk)
    else:
        up = get_user_proxy_cfg(chat_id)
        can_set = bot1_config.get("user_can_set_proxy", True)
        saved_u = up.get("proxy", "").strip()
        g_stat = "Active" if is_global_proxy_active() else "Local IP"
        txt = (
            f"{em('globe')} <b>Your Proxy Settings</b>\n\n"
            f"Current Mode: {proxy_status_label(chat_id)}\n"
            f"Your Saved Proxy: <code>{html.escape(saved_u) if saved_u else 'None'}</code>\n"
            f"Bot Default Proxy: <b>{g_stat}</b>"
        )
        mk = InlineKeyboardMarkup(row_width=2)
        if can_set:
            mk.add(ibtn("➕ Set / Test My Proxy", callback_data="px:uset_in", color_key="yes"))
            mk.add(
                ibtn("🟢 Use My Proxy", callback_data="px:ucustom", color_key="yes"),
                ibtn("🔴 Local IP (OFF)", callback_data="px:uoff", color_key="no"),
            )
            mk.add(
                ibtn("🌐 Use Bot Default", callback_data="px:udef", color_key="proxy"),
                ibtn("🗑️ Delete My Proxy", callback_data="px:udel", color_key="no"),
            )
        else:
            mk.add(ibtn("🌐 Using Bot Default", callback_data="px:udef", color_key="proxy"))
        mk.add(back_ibtn("nav:home"))
        edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_support_menu(chat_id, msg_id=None):
    ch_url = bot1_config.get("channel_url") or "https://t.me/EasyIncomeJobs"
    gp_url = bot1_config.get("group_url") or "https://t.me/EasyIncomeJobsChat"
    txt = f"{em('chat')} <b>Support & Community</b>\n\nNeed help? Join our official links or message Admin Support directly:"
    mk = InlineKeyboardMarkup(row_width=1)
    mk.add(
        ibtn(f"{em_plain('megaphone')} Join our Channel", url=ch_url, color_key="join", emoji_key="megaphone"),
        ibtn(f"{em_plain('users')} Join Our Group", url=gp_url, color_key="support", emoji_key="users"),
        ibtn(f"{em_plain('sos')} Admin Support", callback_data="sup:ask", color_key="yes", emoji_key="sos"),
        back_ibtn("nav:home"),
    )
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


# ============================================================
# অপশনাল মডিউল (Wallet, Referral, Withdraw, Tasks, Shop - Default OFF)
# ============================================================


def send_wallet_menu(chat_id, msg_id=None):
    u = ensure_user(chat_id)
    cur = bot1_config.get("currency", "$")
    txt = (
        f"{em('money')} <b>My Wallet</b>\n\n"
        f"{em('id')} User ID: <code>{chat_id}</code>\n"
        f"{em('card')} Balance: <b>{cur}{float(u.get('balance', 0.0)):.2f}</b>\n"
        f"{em('users')} Referrals: <b>{u.get('ref_count', 0)}</b>"
    )
    mk = InlineKeyboardMarkup(row_width=2)
    if bot1_config.get("modules", {}).get("withdraw"):
        mk.add(ibtn(f"{em_plain('withdraw')} Withdraw", callback_data="wdr:menu", color_key="withdraw"))
    if bot1_config.get("modules", {}).get("shop"):
        mk.add(ibtn(f"{em_plain('shop')} Shop", callback_data="shp:menu", color_key="shop"))
    mk.add(back_ibtn("nav:home"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_referral_menu(chat_id, msg_id=None):
    u = ensure_user(chat_id)
    cur = bot1_config.get("currency", "$")
    rew = float(bot1_config.get("referral_reward", 0.10))
    me = bot.get_me()
    link = f"https://t.me/{me.username}?start={chat_id}"
    txt = (
        f"{em('users')} <b>Referral Program</b>\n\n"
        f"{html.escape(bot1_config.get('referral_note', ''))}\n\n"
        f"{em('money')} Reward per Verified Invite: <b>{cur}{rew:.2f}</b>\n"
        f"{em('check')} Your Total Referrals: <b>{u.get('ref_count', 0)}</b>\n"
        f"{em('link')} <b>Your Link:</b>\n<code>{link}</code>"
    )
    edit_or_send(chat_id, msg_id, txt, reply_markup=back_inline_markup("nav:home"))


def send_withdraw_menu(chat_id, msg_id=None):
    u = ensure_user(chat_id)
    cur = bot1_config.get("currency", "$")
    bal = float(u.get("balance", 0.0))
    min_w = float(bot1_config.get("min_withdraw", 1.0))
    txt = (
        f"{em('withdraw')} <b>Withdraw Balance</b>\n\n"
        f"{em('money')} Balance: <b>{cur}{bal:.2f}</b>\n"
        f"{em('warn')} Minimum Withdraw: <b>{cur}{min_w:.2f}</b>\n"
        f"{em('card')} Methods: <b>{html.escape(bot1_config.get('withdraw_methods', ''))}</b>"
    )
    mk = InlineKeyboardMarkup(row_width=1)
    mk.add(ibtn("💸 Request Withdraw", callback_data="wdr:req", color_key="withdraw"), back_ibtn("nav:home"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_tasks_menu(chat_id, msg_id=None):
    tasks = bot1_config.get("tasks_list", [])
    cur = bot1_config.get("currency", "$")
    txt = f"{em('task')} <b>Available Tasks ({len(tasks)})</b>\n\nSelect a task to view & submit proof:"
    mk = InlineKeyboardMarkup(row_width=1)
    for tsk in tasks:
        mk.add(ibtn(f"{tsk['title']} (+{cur}{tsk['reward']})", callback_data=f"tsk:view:{tsk['id']}", color_key="tasks"))
    if not tasks:
        txt += "\nNo tasks added yet."
    mk.add(back_ibtn("nav:home"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_shop_menu(chat_id, msg_id=None):
    prods = bot1_config.get("products", [])
    cur = bot1_config.get("currency", "$")
    txt = f"{em('shop')} <b>Product Shop ({len(prods)})</b>\n\nTap a product to buy:"
    mk = InlineKeyboardMarkup(row_width=1)
    for p in prods:
        stock_n = len(p.get("stock", []))
        mk.add(ibtn(f"{p['name']} — {cur}{p['price']} (Stock: {stock_n})", callback_data=f"shp:view:{p['id']}", color_key="shop"))
    if not prods:
        txt += "\nNo products available yet."
    mk.add(back_ibtn("nav:home"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


# ============================================================
# অ্যাডমিন প্যানেল + Live Real-Time Backup & Restore
# ============================================================


def send_admin_panel(chat_id, msg_id=None):
    if not is_admin(chat_id):
        return
    pub = bot1_config.get("public_mode", True)
    fj = bot1_config.get("force_join", True)
    rs = bot1_config.get("realtime_sync_enabled", True)
    txt = (
        f"{em('crown')} <b>Admin Control Panel — {html.escape(bot1_config.get('bot_name',''))}</b>\n\n"
        f"{em('users')} Total Users: <b>{len(bot1_config.get('users', {}))}</b> | "
        f"Banned: <b>{len(bot1_config.get('banned_users', []))}</b>\n"
        f"{em('bolt')} Workers: <b>{bot1_config.get('workers', 100)}</b> | "
        f"{em('globe')} Proxy: {proxy_status_label(chat_id)}\n"
        f"{em('lock')} Mode: <b>{'Public' if pub else 'Private'}</b> | "
        f"Force Join: <b>{'ON' if fj else 'OFF'}</b>\n"
        f"⚡ Live DB Backup: <b>{'🟢 ON (Real-Time)' if rs else '🔴 OFF'}</b>"
    )
    mk = InlineKeyboardMarkup(row_width=2)
    mk.add(
        ibtn(f"👥 Users ({len(bot1_config.get('users',{}))})", callback_data="adm:users:0", color_key="admin"),
        ibtn("📢 Broadcast All", callback_data="adm:broadcast", color_key="admin"),
    )
    mk.add(
        ibtn("🔒 Force Join & Links", callback_data="adm:fj", color_key="primary"),
        ibtn("🌐 Proxy Manager", callback_data="px:menu", color_key="proxy"),
    )
    mk.add(
        ibtn("🎨 Premium Emojis (A-Z)", callback_data="adm:emojis:0", color_key="primary"),
        ibtn("🌈 Button Colors (A-Z)", callback_data="adm:colors", color_key="primary"),
    )
    mk.add(
        ibtn("🧩 Feature Modules", callback_data="adm:mods", color_key="yes"),
        ibtn("⚙️ Settings & Workers", callback_data="adm:settings", color_key="primary"),
    )
    mk.add(
        ibtn("🛒 Shop / Tasks / WDR", callback_data="adm:biz", color_key="yes"),
        ibtn("💾 Live Backup & Restore", callback_data="adm:bkp", color_key="yes"),
    )
    mk.add(back_ibtn("nav:home", f"{em_plain('back')} Back to Main Menu"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_admin_backup_menu(chat_id, msg_id=None):
    ab = bot1_config.get("auto_backup_enabled", True)
    rs = bot1_config.get("realtime_sync_enabled", True)
    mins = int(bot1_config.get("auto_backup_mins", 30))
    alt = bool((bot1_config.get("backup_bot_token") or "").strip())
    txt = (
        f"💾 <b>Real-Time Auto Backup & Recovery</b>\n\n"
        f"• Disk Save (Every Millisecond): <b>🟢 ON (fsync + .bak)</b>\n"
        f"• Live Telegram DB Sync: <b>{'🟢 ON' if rs else '🔴 OFF'}</b>\n"
        f"• Telegram Auto Backup: <b>{'🟢 ON' if ab else '🔴 OFF'}</b>\n"
        f"• VPS Snapshot Interval: <b>Every {mins} Minutes</b>\n"
        f"• Emergency Backup Bot Token: <b>{'🟢 Set' if alt else '🔴 Not Set'}</b>\n\n"
        f"<i>Every user & action is saved instantly on VPS + synced live to your Telegram Admin chat without spamming.</i>"
    )
    mk = InlineKeyboardMarkup(row_width=2)
    mk.add(
        ibtn(f"Live Sync: {'🟢' if rs else '🔴'}", callback_data="bkp:rtog", color_key="yes" if rs else "no"),
        ibtn(f"Auto TG: {'🟢' if ab else '🔴'}", callback_data="bkp:tog", color_key="yes" if ab else "no"),
    )
    mk.add(
        ibtn("⏱️ Snapshot Mins", callback_data="bkp:mins", color_key="primary"),
        ibtn("🤖 Emergency Bot Token", callback_data="bkp:tok", color_key="primary"),
    )
    mk.add(
        ibtn("💾 Download DB JSON", callback_data="bkp:json", color_key="yes"),
        ibtn("📦 Full Backup ZIP", callback_data="bkp:zip", color_key="yes"),
    )
    mk.add(ibtn("📥 Restore DB (.json)", callback_data="bkp:restore", color_key="no"), back_ibtn("adm:main"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_admin_users_list(chat_id, page=0, msg_id=None):
    users = list(bot1_config.get("users", {}).values())
    users.sort(key=lambda x: x.get("total_checked", 0), reverse=True)
    per = 8
    pages = max(1, (len(users) + per - 1) // per)
    page = max(0, min(page, pages - 1))
    sl = users[page * per : (page + 1) * per]
    lines = [f"{em('users')} <b>All Bot Users (Total: {len(users)})</b> — Page {page+1}/{pages}\n"]
    mk = InlineKeyboardMarkup(row_width=1)
    for i, u in enumerate(sl, start=page * per + 1):
        uid = u["id"]
        role = em("crown") if is_admin(uid) else (em("cross") if is_banned(uid) else em("user"))
        lines.append(
            f"{i}. {role} {user_tag_html(uid)}\n"
            f"   {em('id')} <code>{uid}</code> | {em('folder')}{u.get('total_files',0)} | "
            f"{em('cookie')}{u.get('total_checked',0)} ({em('live')}{u.get('total_live',0)} {em('dead')}{u.get('total_dead',0)} {em('cp')}{u.get('total_cp',0)})"
        )
        mk.add(ibtn(f"{u.get('name','User')[:18]} | {uid} ({u.get('total_files',0)}f)", callback_data=f"admu:{uid}:view", color_key="admin"))
    nav = []
    if page > 0:
        nav.append(ibtn("⬅️ Prev", callback_data=f"adm:users:{page-1}", color_key="back"))
    if page < pages - 1:
        nav.append(ibtn("Next ➡️", callback_data=f"adm:users:{page+1}", color_key="refresh"))
    if nav:
        mk.add(*nav)
    mk.add(back_ibtn("adm:main", "⬅️ Back to Admin Panel"))
    edit_or_send(chat_id, msg_id, "\n".join(lines), reply_markup=mk)


def send_admin_user_detail(chat_id, target_uid, msg_id=None):
    u = ensure_user(target_uid)
    cur = bot1_config.get("currency", "$")
    txt = (
        f"{em('user')} <b>User Control — {user_tag_html(target_uid)}</b>\n\n"
        f"{em('id')} ID: <code>{target_uid}</code>\n"
        f"{em('lock')} Admin: <b>{is_admin(target_uid)}</b> | Banned: <b>{is_banned(target_uid)}</b>\n"
        f"{em('money')} Balance: <b>{cur}{float(u.get('balance',0)):.2f}</b> | Refs: <b>{u.get('ref_count',0)}</b>\n"
        f"{em('folder')} Files: <b>{u.get('total_files',0)}</b> | {em('cookie')} Checked: <b>{u.get('total_checked',0)}</b>\n"
        f"{em('live')} Live: <b>{u.get('total_live',0)}</b> | {em('dead')} Dead: <b>{u.get('total_dead',0)}</b> | {em('cp')} CP: <b>{u.get('total_cp',0)}</b>"
    )
    mk = InlineKeyboardMarkup(row_width=2)
    mk.add(
        ibtn(f"📜 Files ({len(u.get('file_history',[]))})", callback_data=f"admu:{target_uid}:files:0", color_key="report"),
        ibtn("✉️ Direct Message", callback_data=f"admu:{target_uid}:msg", color_key="primary"),
    )
    if target_uid != PRIMARY_ADMIN_ID:
        mk.add(
            ibtn("✅ Unban" if is_banned(target_uid) else "🚫 Ban", callback_data=f"admu:{target_uid}:ban", color_key="yes" if is_banned(target_uid) else "no"),
            ibtn("⬇️ Remove Admin" if is_admin(target_uid) else "👑 Make Admin", callback_data=f"admu:{target_uid}:adm", color_key="no" if is_admin(target_uid) else "yes"),
        )
    mk.add(
        ibtn("➕ Add Balance", callback_data=f"admu:{target_uid}:addbal", color_key="yes"),
        ibtn("➖ Sub Balance", callback_data=f"admu:{target_uid}:subbal", color_key="no"),
    )
    mk.add(back_ibtn("adm:users:0", "⬅️ Back to Users"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_admin_fj_menu(chat_id, msg_id=None):
    fj = bot1_config.get("force_join", True)
    txt = (
        f"{em('lock')} <b>Force Join & Links Control</b>\n\n"
        f"Force Join: <b>{'🟢 ON' if fj else '🔴 OFF'}</b>\n"
        f"Channel Username: <code>{html.escape(bot1_config.get('channel_username',''))}</code>\n"
        f"Channel URL: <code>{html.escape(bot1_config.get('channel_url',''))}</code>\n"
        f"Group URL: <code>{html.escape(bot1_config.get('group_url',''))}</code>\n"
        f"Join Text: <code>{html.escape(bot1_config.get('force_join_text',''))}</code>\n"
        f"Verified Text: <code>{html.escape(bot1_config.get('verified_text',''))}</code>"
    )
    mk = InlineKeyboardMarkup(row_width=2)
    mk.add(ibtn("Toggle Force Join", callback_data="adm:fj_tog", color_key="yes" if fj else "no"))
    mk.add(
        ibtn("Edit Bot Name", callback_data="adm:set:bot_name", color_key="primary"),
        ibtn("Edit Channel User", callback_data="adm:set:channel_username", color_key="primary"),
    )
    mk.add(
        ibtn("Edit Channel URL", callback_data="adm:set:channel_url", color_key="primary"),
        ibtn("Edit Group URL", callback_data="adm:set:group_url", color_key="primary"),
    )
    mk.add(
        ibtn("Edit Join Text", callback_data="adm:set:force_join_text", color_key="primary"),
        ibtn("Edit Verified Text", callback_data="adm:set:verified_text", color_key="primary"),
    )
    mk.add(back_ibtn("adm:main"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_admin_emojis_menu(chat_id, page=0, msg_id=None):
    keys = list(DEFAULT_CUSTOM_EMOJIS.keys())
    per = 12
    pages = max(1, (len(keys) + per - 1) // per)
    page = max(0, min(page, pages - 1))
    sl = keys[page * per : (page + 1) * per]
    ce = bot1_config.get("custom_emojis", {})
    txt = f"{em('art')} <b>Premium Custom Emojis (A-Z)</b> — Page {page+1}/{pages}\nTap any emoji key to set/clear its Telegram Custom Emoji ID:"
    mk = InlineKeyboardMarkup(row_width=3)
    mk.add(*[ibtn(f"{DEFAULT_CUSTOM_EMOJIS[k]} {k}" + ("*" if str(ce.get(k,"")).isdigit() else ""), callback_data=f"emo:set:{k}", color_key="primary") for k in sl])
    nav = []
    if page > 0:
        nav.append(ibtn("⬅️ Prev", callback_data=f"adm:emojis:{page-1}", color_key="back"))
    if page < pages - 1:
        nav.append(ibtn("Next ➡️", callback_data=f"adm:emojis:{page+1}", color_key="refresh"))
    if nav:
        mk.add(*nav)
    mk.add(ibtn("🗑️ Reset All Emojis", callback_data="emo:reset", color_key="no"), back_ibtn("adm:main"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_admin_colors_menu(chat_id, msg_id=None):
    on = bot1_config.get("colors_enabled", True)
    txt = f"🌈 <b>Button Colors (A-Z)</b>\nStatus: <b>{'🟢 ON' if on else '🔴 OFF'}</b>\nPick preset or customize any button:"
    mk = InlineKeyboardMarkup(row_width=2)
    mk.add(ibtn("Toggle Colors ON/OFF", callback_data="col:tog", color_key="yes" if on else "no"))
    mk.add(
        ibtn("🔵 All Blue", callback_data="col:all:primary", color_key="primary"),
        ibtn("🟢 All Green", callback_data="col:all:success", color_key="yes"),
    )
    mk.add(
        ibtn("🔴 All Red", callback_data="col:all:danger", color_key="no"),
        ibtn("🎨 Mix Preset", callback_data="col:mix", color_key="primary"),
    )
    mk.add(ibtn("⚪ Remove All Colors", callback_data="col:all:", color_key="back"))
    for k in DEFAULT_BTN_COLORS:
        cur_c = bot1_config.get("btn_colors", {}).get(k, "") or "default"
        mk.add(ibtn(f"Btn '{k}' → {cur_c}", callback_data=f"col:pick:{k}", color_key=k))
    mk.add(back_ibtn("adm:main"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_admin_modules_menu(chat_id, msg_id=None):
    m = bot1_config.get("modules", {})
    txt = "🧩 <b>Feature Modules (ON/OFF)</b>\nAll optional modules stay OFF until you enable them:"
    mk = InlineKeyboardMarkup(row_width=2)
    for k, label in [("wallet", "💰 Wallet"), ("referral", "👥 Referral"), ("withdraw", "💸 Withdraw"), ("tasks", "🎯 Tasks"), ("shop", "🛒 Shop")]:
        st = "🟢 ON" if m.get(k) else "🔴 OFF"
        mk.add(ibtn(f"{label}: {st}", callback_data=f"mod:tog:{k}", color_key="yes" if m.get(k) else "no"))
    mk.add(
        ibtn(f"Proxy Btn: {'🟢' if bot1_config.get('user_proxy_btn_visible',True) else '🔴'}", callback_data="px:uvis", color_key="proxy"),
        ibtn(f"User Proxy: {'🟢' if bot1_config.get('user_can_set_proxy',True) else '🔴'}", callback_data="px:uset", color_key="proxy"),
    )
    mk.add(back_ibtn("adm:main"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_admin_settings_menu(chat_id, msg_id=None):
    pub = bot1_config.get("public_mode", True)
    ping = bot1_config.get("startup_admin_ping", True)
    txt = (
        f"{em('gear')} <b>Settings & Workers</b>\n\n"
        f"Workers: <b>{bot1_config.get('workers',100)}</b>\n"
        f"Access Mode: <b>{'Public' if pub else 'Private'}</b>\n"
        f"Startup Admin Ping: <b>{'ON' if ping else 'OFF'}</b>\n"
        f"Currency: <b>{bot1_config.get('currency','$')}</b> | Ref Reward: <b>{bot1_config.get('referral_reward',0.1)}</b> | Min WDR: <b>{bot1_config.get('min_withdraw',1.0)}</b>"
    )
    mk = InlineKeyboardMarkup(row_width=2)
    mk.add(
        ibtn("⚡ Set Workers (1-500)", callback_data="adm:set:workers", color_key="primary"),
        ibtn("Toggle Public/Private", callback_data="adm:pub_tog", color_key="yes" if pub else "no"),
    )
    mk.add(
        ibtn(f"Startup Ping: {'🟢' if ping else '🔴'}", callback_data="adm:ping_tog", color_key="yes" if ping else "no"),
        ibtn("Add Approved User", callback_data="adm:add_allow", color_key="yes"),
    )
    mk.add(
        ibtn("Set Currency ($/৳)", callback_data="adm:set:currency", color_key="primary"),
        ibtn("Set Ref Reward", callback_data="adm:set:referral_reward", color_key="primary"),
    )
    mk.add(
        ibtn("Set Min Withdraw", callback_data="adm:set:min_withdraw", color_key="primary"),
        ibtn("Set WDR Methods", callback_data="adm:set:withdraw_methods", color_key="primary"),
    )
    mk.add(back_ibtn("adm:main"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


def send_admin_biz_menu(chat_id, msg_id=None):
    prods = bot1_config.get("products", [])
    tasks = bot1_config.get("tasks_list", [])
    wdrs = [w for w in bot1_config.get("withdraw_requests", []) if w.get("status") == "pending"]
    tsubs = [s for s in bot1_config.get("task_submissions", []) if s.get("status") == "pending"]
    txt = (
        f"{em('shop')} <b>Shop, Tasks & Withdrawals</b>\n\n"
        f"Products: <b>{len(prods)}</b> | Tasks: <b>{len(tasks)}</b>\n"
        f"Pending Withdrawals: <b>{len(wdrs)}</b> | Pending Task Proofs: <b>{len(tsubs)}</b>"
    )
    mk = InlineKeyboardMarkup(row_width=2)
    mk.add(
        ibtn("➕ Add Product", callback_data="biz:add_prod", color_key="yes"),
        ibtn("📦 Manage Products", callback_data="biz:prods", color_key="shop"),
    )
    mk.add(
        ibtn("➕ Add Task", callback_data="biz:add_task", color_key="yes"),
        ibtn("🎯 Manage Tasks", callback_data="biz:tasks", color_key="tasks"),
    )
    mk.add(
        ibtn(f"💸 Withdrawals ({len(wdrs)})", callback_data="biz:wdrs", color_key="withdraw"),
        ibtn(f"📋 Task Proofs ({len(tsubs)})", callback_data="biz:proofs", color_key="primary"),
    )
    mk.add(back_ibtn("adm:main"))
    edit_or_send(chat_id, msg_id, txt, reply_markup=mk)


# ============================================================
# মেইন অ্যাকশন ও মেসেজ হ্যান্ডলার
# ============================================================


def trigger_action(chat_id, act):
    user_state.pop(chat_id, None)
    if act == "check":
        user_state[chat_id] = "WAITING_CHECK"
        tg_call(
            bot.send_message,
            chat_id,
            t(chat_id, "prompt_check", proxy_stat=proxy_status_label(chat_id), excel_stat=format_excel_cfg(get_excel_cfg(chat_id))),
            parse_mode="HTML",
            reply_markup=back_inline_markup("nav:home"),
        )
    elif act == "excel":
        send_excel_menu(chat_id)
    elif act == "report":
        send_my_report(chat_id)
    elif act == "proxy":
        send_proxy_menu(chat_id)
    elif act == "support":
        send_support_menu(chat_id)
    elif act == "lang":
        send_lang_menu(chat_id)
    elif act == "admin":
        send_admin_panel(chat_id)
    elif act == "wallet" and bot1_config["modules"].get("wallet"):
        send_wallet_menu(chat_id)
    elif act == "referral" and bot1_config["modules"].get("referral"):
        send_referral_menu(chat_id)
    elif act == "withdraw" and bot1_config["modules"].get("withdraw"):
        send_withdraw_menu(chat_id)
    elif act == "tasks" and bot1_config["modules"].get("tasks"):
        send_tasks_menu(chat_id)
    elif act == "shop" and bot1_config["modules"].get("shop"):
        send_shop_menu(chat_id)


@bot.message_handler(func=lambda m: bool(m.text and m.text.strip().lower().startswith("/start")))
def handle_start(message):
    cid = message.chat.id
    user_state.pop(cid, None)
    u = ensure_user(message.from_user or cid, cid)
    if is_banned(cid):
        tg_call(bot.reply_to, message, t(cid, "banned"), parse_mode="HTML")
        return

    parts = message.text.strip().split(maxsplit=1)
    if len(parts) == 2 and parts[1].lstrip("-").isdigit() and not u.get("referred_by"):
        ref_id = int(parts[1])
        if ref_id != cid and str(ref_id) in bot1_config.get("users", {}):
            u["referred_by"] = ref_id
            save_cfg(bot1_config)

    if not check_force_join(cid):
        send_force_join_msg(cid)
        return
    credit_referral_if_eligible(cid)

    if not is_authorized(cid):
        tg_call(bot.reply_to, message, t(cid, "access_denied"), parse_mode="HTML")
        return

    first_time = not u.get("lang_chosen", False)
    send_main_menu(cid, show_langs=first_time)


@bot.message_handler(func=lambda m: bool(m.text and m.text.strip().lower() == "/cancel"))
def handle_cancel(message):
    cid = message.chat.id
    user_state.pop(cid, None)
    tg_call(bot.reply_to, message, t(cid, "action_cancelled"), parse_mode="HTML", reply_markup=get_reply_keyboard(cid))


@bot.callback_query_handler(func=lambda call: True)
def handle_callbacks(call):
    cid = call.message.chat.id
    mid = call.message.message_id
    data = call.data or ""
    ensure_user(call.from_user or cid, cid)
    try:
        bot.answer_callback_query(call.id)
    except Exception:
        pass

    if is_banned(cid):
        return

    if data == "fj:verify":
        if check_force_join(cid):
            credit_referral_if_eligible(cid)
            tmpl = bot1_config.get("verified_text") or "{check} Thanks! You can use the bot now."
            params = {k: em(k) for k in DEFAULT_CUSTOM_EMOJIS}
            params["bot_name"] = html.escape(bot1_config.get("bot_name", "Bot"))
            try:
                vtxt = tmpl.format(**params)
            except Exception:
                vtxt = tmpl
            edit_or_send(cid, mid, vtxt)
            if is_authorized(cid):
                u = ensure_user(cid)
                send_main_menu(cid, show_langs=not u.get("lang_chosen", False))
        else:
            try:
                bot.answer_callback_query(call.id, "Please join the channel first!", show_alert=True)
            except Exception:
                pass
        return

    if not check_force_join(cid):
        send_force_join_msg(cid)
        return
    if not is_authorized(cid):
        return

    if data.startswith("nav:"):
        target = data.split(":", 1)[1]
        user_state.pop(cid, None)
        if target == "home":
            try:
                bot.delete_message(cid, mid)
            except Exception:
                pass
            send_main_menu(cid, show_langs=False)
        elif target == "excel":
            send_excel_menu(cid, mid)
        elif target == "proxy":
            send_proxy_menu(cid, mid)
        elif target == "support":
            send_support_menu(cid, mid)
        return

    if data.startswith("lang:"):
        lc = data.split(":", 1)[1]
        if lc in LANGUAGES:
            u = ensure_user(cid)
            u["lang"] = lc
            u["lang_chosen"] = True
            save_cfg(bot1_config)
            edit_or_send(cid, mid, t(cid, "lang_saved", lang_name=lang_display(lc)))
            send_main_menu(cid, show_langs=False)
        return

    if data.startswith("xl:"):
        act = data.split(":", 1)[1]
        if act == "custom":
            user_state[cid] = "WAIT_XL_CUSTOM"
            tg_call(bot.send_message, cid, "Send format: <code>SHEET|USER|PASS|2FA|COOKIE</code>\nExample: <code>ALL|A|B|C|D</code> or <code>1|A|B|-|C</code>", parse_mode="HTML", reply_markup=back_inline_markup("nav:excel"))
        else:
            p = act.split("|")
            if len(p) == 5:
                cfg = {"sheet": p[0], "u": p[1], "p": p[2], "2fa": p[3], "c": p[4]}
                bot1_config.setdefault("excel_settings", {})[str(cid)] = cfg
                save_cfg(bot1_config)
                edit_or_send(cid, mid, f"{em('check')} Saved: <code>{format_excel_cfg(cfg)}</code>", reply_markup=back_inline_markup("nav:home"))
        return

    if data.startswith("rpt:"):
        p = data.split(":")
        if p[1] == "main":
            send_my_report(cid, mid)
        elif p[1] == "files":
            send_my_files(cid, int(p[2]), mid)
        elif p[1] == "job":
            send_job_detail(cid, cid, p[2], mid, is_adm_view=False)
        elif p[1] == "dl":
            send_job_files_download(cid, cid, p[2], p[3])
        return

    if data.startswith("px:"):
        act = data.split(":", 1)[1]
        if act == "menu":
            send_proxy_menu(cid, mid)
        elif act in ("gset", "gtoggle", "gdel", "uvis", "uset") and is_admin(cid):
            if act == "gset":
                user_state[cid] = "WAIT_GLOBAL_PROXY"
                tg_call(bot.send_message, cid, "Send Global Proxy (<code>IP:PORT:USER:PASS</code> or <code>IP:PORT</code>):", parse_mode="HTML", reply_markup=back_inline_markup("nav:proxy"))
            elif act == "gtoggle":
                if not bot1_config.get("proxy", "").strip():
                    tg_call(bot.send_message, cid, "No global proxy saved.", reply_markup=back_inline_markup("nav:proxy"))
                else:
                    bot1_config["proxy_enabled"] = not bot1_config.get("proxy_enabled", False)
                    save_cfg(bot1_config)
                    send_proxy_menu(cid, mid)
            elif act == "gdel":
                bot1_config["proxy"] = ""
                bot1_config["proxy_enabled"] = False
                save_cfg(bot1_config)
                send_proxy_menu(cid, mid)
            elif act == "uvis":
                bot1_config["user_proxy_btn_visible"] = not bot1_config.get("user_proxy_btn_visible", True)
                save_cfg(bot1_config)
                send_proxy_menu(cid, mid)
            elif act == "uset":
                bot1_config["user_can_set_proxy"] = not bot1_config.get("user_can_set_proxy", True)
                save_cfg(bot1_config)
                send_proxy_menu(cid, mid)
        elif act in ("uset_in", "ucustom", "uoff", "udef", "udel"):
            if act == "uset_in" and bot1_config.get("user_can_set_proxy", True):
                user_state[cid] = "WAIT_USER_PROXY"
                tg_call(bot.send_message, cid, "Send your Proxy to test & save (<code>IP:PORT:USER:PASS</code> or <code>IP:PORT</code>):", parse_mode="HTML", reply_markup=back_inline_markup("nav:proxy"))
            else:
                up = bot1_config.setdefault("user_proxies", {}).setdefault(str(cid), {"mode": "default", "proxy": "", "style": "exact"})
                if act == "ucustom":
                    if up.get("proxy"):
                        up["mode"] = "custom"
                elif act == "uoff":
                    up["mode"] = "off"
                elif act == "udef":
                    up["mode"] = "default"
                elif act == "udel":
                    up["proxy"] = ""
                    up["mode"] = "default"
                save_cfg(bot1_config)
                send_proxy_menu(cid, mid)
        return

    if data == "sup:ask":
        user_state[cid] = "WAIT_SUPPORT"
        tg_call(bot.send_message, cid, f"{em('sos')} Send your message, screenshot, or file for Admin Support:", parse_mode="HTML", reply_markup=back_inline_markup("nav:support"))
        return

    if data.startswith("sup:reply:") and is_admin(cid):
        tuid = int(data.split(":")[2])
        user_state[cid] = f"ADM_REPLY:{tuid}"
        tg_call(bot.send_message, cid, f"Send reply for user <code>{tuid}</code>:", parse_mode="HTML", reply_markup=back_inline_markup("adm:main"))
        return

    if data.startswith("wdr:") and bot1_config["modules"].get("withdraw"):
        if data == "wdr:menu":
            send_withdraw_menu(cid, mid)
        elif data == "wdr:req":
            user_state[cid] = "WAIT_WDR"
            tg_call(bot.send_message, cid, "Send withdraw request in format:\n<code>AMOUNT | METHOD | ACCOUNT_NUMBER</code>", parse_mode="HTML", reply_markup=back_inline_markup("wdr:menu"))
        return

    if data.startswith("tsk:") and bot1_config["modules"].get("tasks"):
        p = data.split(":")
        if p[1] == "view":
            tsk = next((x for x in bot1_config.get("tasks_list", []) if x["id"] == p[2]), None)
            if tsk:
                cur = bot1_config.get("currency", "$")
                mk = InlineKeyboardMarkup()
                mk.add(ibtn("📤 Submit Proof", callback_data=f"tsk:sub:{tsk['id']}", color_key="yes"))
                mk.add(back_ibtn("tsk:list"))
                edit_or_send(cid, mid, f"{em('task')} <b>{html.escape(tsk['title'])}</b>\nReward: <b>{cur}{tsk['reward']}</b>\n\n{html.escape(tsk['desc'])}", reply_markup=mk)
        elif p[1] == "list":
            send_tasks_menu(cid, mid)
        elif p[1] == "sub":
            user_state[cid] = f"WAIT_TSK_PROOF:{p[2]}"
            tg_call(bot.send_message, cid, "Send your task proof (text or screenshot):", reply_markup=back_inline_markup("tsk:list"))
        return

    if data.startswith("shp:") and bot1_config["modules"].get("shop"):
        p = data.split(":")
        if p[1] == "menu":
            send_shop_menu(cid, mid)
        elif p[1] == "view":
            pr = next((x for x in bot1_config.get("products", []) if x["id"] == p[2]), None)
            if pr:
                cur = bot1_config.get("currency", "$")
                mk = InlineKeyboardMarkup()
                mk.add(ibtn(f"🛒 Buy Now ({cur}{pr['price']})", callback_data=f"shp:buy:{pr['id']}", color_key="yes"))
                mk.add(back_ibtn("shp:menu"))
                edit_or_send(cid, mid, f"{em('shop')} <b>{html.escape(pr['name'])}</b>\nPrice: <b>{cur}{pr['price']}</b>\nStock: <b>{len(pr.get('stock',[]))}</b>\n\n{html.escape(pr.get('desc',''))}", reply_markup=mk)
        elif p[1] == "buy":
            pr = next((x for x in bot1_config.get("products", []) if x["id"] == p[2]), None)
            u = ensure_user(cid)
            cur = bot1_config.get("currency", "$")
            if not pr or not pr.get("stock"):
                tg_call(bot.send_message, cid, f"{em('cross')} Out of stock!", parse_mode="HTML", reply_markup=back_inline_markup("shp:menu"))
                return
            price = float(pr["price"])
            if float(u.get("balance", 0.0)) < price:
                tg_call(bot.send_message, cid, f"{em('warn')} Insufficient balance! Need {cur}{price:.2f}.", parse_mode="HTML", reply_markup=back_inline_markup("shp:menu"))
                return
            item = pr["stock"].pop(0)
            u["balance"] = round(float(u["balance"]) - price, 4)
            bot1_config.setdefault("orders", []).append({"uid": cid, "prod": pr["name"], "price": price, "dt": datetime.now().strftime("%Y-%m-%d %H:%M")})
            save_cfg(bot1_config)
            tg_call(bot.send_message, cid, f"{em('check')} <b>Purchase Successful!</b>\n📦 <b>{html.escape(pr['name'])}</b>\n\n<code>{html.escape(item)}</code>", parse_mode="HTML", reply_markup=back_inline_markup("shp:menu"))
            send_shop_menu(cid, mid)
        return

    if not is_admin(cid):
        return

    if data.startswith("adm:"):
        p = data.split(":")
        act = p[1]
        if act == "main":
            send_admin_panel(cid, mid)
        elif act == "users":
            send_admin_users_list(cid, int(p[2]), mid)
        elif act == "broadcast":
            user_state[cid] = "ADM_BROADCAST"
            tg_call(bot.send_message, cid, "📢 Send broadcast message for ALL users:", reply_markup=back_inline_markup("adm:main"))
        elif act == "fj":
            send_admin_fj_menu(cid, mid)
        elif act == "fj_tog":
            bot1_config["force_join"] = not bot1_config.get("force_join", True)
            save_cfg(bot1_config)
            send_admin_fj_menu(cid, mid)
        elif act == "pub_tog":
            bot1_config["public_mode"] = not bot1_config.get("public_mode", True)
            save_cfg(bot1_config)
            send_admin_settings_menu(cid, mid)
        elif act == "ping_tog":
            bot1_config["startup_admin_ping"] = not bot1_config.get("startup_admin_ping", True)
            save_cfg(bot1_config)
            send_admin_settings_menu(cid, mid)
        elif act == "add_allow":
            user_state[cid] = "ADM_ADD_ALLOW"
            tg_call(bot.send_message, cid, "Send numeric User ID to approve:", reply_markup=back_inline_markup("adm:settings"))
        elif act == "set":
            user_state[cid] = f"ADM_CFG:{p[2]}"
            tg_call(bot.send_message, cid, f"Send new value for <b>{p[2]}</b>:", parse_mode="HTML", reply_markup=back_inline_markup("adm:main"))
        elif act == "emojis":
            send_admin_emojis_menu(cid, int(p[2]), mid)
        elif act == "colors":
            send_admin_colors_menu(cid, mid)
        elif act == "mods":
            send_admin_modules_menu(cid, mid)
        elif act == "settings":
            send_admin_settings_menu(cid, mid)
        elif act == "biz":
            send_admin_biz_menu(cid, mid)
        elif act == "bkp":
            send_admin_backup_menu(cid, mid)
        return

    if data.startswith("bkp:"):
        act = data.split(":", 1)[1]
        if act == "rtog":
            bot1_config["realtime_sync_enabled"] = not bot1_config.get("realtime_sync_enabled", True)
            save_cfg(bot1_config)
            send_admin_backup_menu(cid, mid)
        elif act == "tog":
            bot1_config["auto_backup_enabled"] = not bot1_config.get("auto_backup_enabled", True)
            save_cfg(bot1_config)
            send_admin_backup_menu(cid, mid)
        elif act == "mins":
            user_state[cid] = "ADM_CFG:auto_backup_mins"
            tg_call(bot.send_message, cid, "Send VPS snapshot interval in minutes (e.g., <code>15</code>, <code>30</code>, <code>60</code>):", parse_mode="HTML", reply_markup=back_inline_markup("adm:bkp"))
        elif act == "tok":
            user_state[cid] = "ADM_CFG:backup_bot_token"
            tg_call(bot.send_message, cid, "Send secondary <b>Emergency Backup Bot Token</b> (or <code>clear</code>):", parse_mode="HTML", reply_markup=back_inline_markup("adm:bkp"))
        elif act == "restore":
            user_state[cid] = "ADM_RESTORE_DB"
            tg_call(bot.send_message, cid, "📥 Send your <b>.json</b> backup file to restore all users, stats & settings:", parse_mode="HTML", reply_markup=back_inline_markup("adm:bkp"))
        elif act == "json":
            latest_json, _ = create_local_backup(include_zip=False, save_snapshot=False)
            now_s = datetime.now().strftime("%d-%m-%Y_%I-%M%p")
            send_doc_safe(cid, latest_json, caption=f"💾 Database Backup | 📅 {now_s}")
        elif act == "zip":
            _, zip_path = create_local_backup(include_zip=True, save_snapshot=False)
            now_s = datetime.now().strftime("%d-%m-%Y_%I-%M%p")
            if zip_path:
                send_doc_safe(cid, zip_path, caption=f"📦 Full Backup ZIP (DB + Reports) | 📅 {now_s}")
        return

    if data.startswith("admu:"):
        p = data.split(":")
        tuid = int(p[1])
        act = p[2]
        if act == "view":
            send_admin_user_detail(cid, tuid, mid)
        elif act == "files":
            send_my_files(cid, int(p[3]), mid, target_uid=tuid)
        elif act == "msg":
            user_state[cid] = f"ADM_REPLY:{tuid}"
            tg_call(bot.send_message, cid, f"Send direct message for <code>{tuid}</code>:", parse_mode="HTML", reply_markup=back_inline_markup(f"admu:{tuid}:view"))
        elif act == "ban" and tuid != PRIMARY_ADMIN_ID:
            bl = bot1_config.setdefault("banned_users", [])
            if tuid in bl:
                bl.remove(tuid)
            else:
                bl.append(tuid)
            save_cfg(bot1_config)
            send_admin_user_detail(cid, tuid, mid)
        elif act == "adm" and tuid != PRIMARY_ADMIN_ID:
            al = bot1_config.setdefault("admins", [PRIMARY_ADMIN_ID])
            if tuid in al:
                al.remove(tuid)
            else:
                al.append(tuid)
            save_cfg(bot1_config)
            send_admin_user_detail(cid, tuid, mid)
        elif act in ("addbal", "subbal"):
            user_state[cid] = f"ADM_BAL:{tuid}:{act}"
            tg_call(bot.send_message, cid, f"Send amount to {'add' if act=='addbal' else 'subtract'} for <code>{tuid}</code>:", parse_mode="HTML", reply_markup=back_inline_markup(f"admu:{tuid}:view"))
        return

    if data.startswith("admj:"):
        p = data.split(":")
        tuid, jid, act = int(p[1]), p[2], p[3]
        if act == "v":
            send_job_detail(cid, tuid, jid, mid, is_adm_view=True)
        else:
            send_job_files_download(cid, tuid, jid, act)
        return

    if data.startswith("emo:"):
        p = data.split(":")
        if p[1] == "reset":
            bot1_config["custom_emojis"] = {}
            save_cfg(bot1_config)
            send_admin_emojis_menu(cid, 0, mid)
        elif p[1] == "set":
            user_state[cid] = f"ADM_EMO:{p[2]}"
            tg_call(bot.send_message, cid, f"Send Telegram Custom Emoji (or numeric Custom Emoji ID) for <b>{p[2]}</b> (or send <code>clear</code>):", parse_mode="HTML", reply_markup=back_inline_markup("adm:emojis:0"))
        return

    if data.startswith("col:"):
        p = data.split(":")
        if p[1] == "tog":
            bot1_config["colors_enabled"] = not bot1_config.get("colors_enabled", True)
            save_cfg(bot1_config)
            send_admin_colors_menu(cid, mid)
        elif p[1] == "all":
            st = p[2]
            for k in DEFAULT_BTN_COLORS:
                bot1_config["btn_colors"][k] = st
            save_cfg(bot1_config)
            send_admin_colors_menu(cid, mid)
        elif p[1] == "mix":
            bot1_config["btn_colors"] = dict(DEFAULT_BTN_COLORS)
            save_cfg(bot1_config)
            send_admin_colors_menu(cid, mid)
        elif p[1] == "pick":
            k = p[2]
            mk = InlineKeyboardMarkup(row_width=2)
            mk.add(
                StyledInlineKeyboardButton("🔵 Blue", style="primary", callback_data=f"col:set:{k}:primary"),
                StyledInlineKeyboardButton("🟢 Green", style="success", callback_data=f"col:set:{k}:success"),
                StyledInlineKeyboardButton("🔴 Red", style="danger", callback_data=f"col:set:{k}:danger"),
                ibtn("⚪ Default", callback_data=f"col:set:{k}:"),
            )
            mk.add(back_ibtn("adm:colors"))
            edit_or_send(cid, mid, f"Choose color for button <b>{k}</b>:", reply_markup=mk)
        elif p[1] == "set":
            bot1_config.setdefault("btn_colors", {})[p[2]] = p[3]
            save_cfg(bot1_config)
            send_admin_colors_menu(cid, mid)
        return

    if data.startswith("mod:tog:"):
        k = data.split(":")[2]
        bot1_config["modules"][k] = not bot1_config["modules"].get(k, False)
        save_cfg(bot1_config)
        send_admin_modules_menu(cid, mid)
        return

    if data.startswith("biz:"):
        p = data.split(":")
        act = p[1]
        if act == "add_prod":
            user_state[cid] = "ADM_ADD_PROD"
            tg_call(bot.send_message, cid, "Send product in format:\n<code>Name | Price | Description</code>", parse_mode="HTML", reply_markup=back_inline_markup("adm:biz"))
        elif act == "prods":
            mk = InlineKeyboardMarkup(row_width=1)
            for pr in bot1_config.get("products", []):
                mk.add(ibtn(f"{pr['name']} (Stock:{len(pr.get('stock',[]))})", callback_data=f"biz:pview:{pr['id']}", color_key="shop"))
            mk.add(back_ibtn("adm:biz"))
            edit_or_send(cid, mid, "📦 <b>Manage Products</b>", reply_markup=mk)
        elif act == "pview":
            pr = next((x for x in bot1_config.get("products", []) if x["id"] == p[2]), None)
            if pr:
                mk = InlineKeyboardMarkup(row_width=2)
                mk.add(
                    ibtn("📥 Input Stock", callback_data=f"biz:pin:{pr['id']}", color_key="yes"),
                    ibtn("📤 Output Stock", callback_data=f"biz:pout:{pr['id']}", color_key="primary"),
                )
                mk.add(ibtn("🗑️ Delete Product", callback_data=f"biz:pdel:{pr['id']}", color_key="no"))
                mk.add(back_ibtn("biz:prods"))
                edit_or_send(cid, mid, f"📦 <b>{html.escape(pr['name'])}</b>\nPrice: {pr['price']}\nStock: {len(pr.get('stock',[]))}", reply_markup=mk)
        elif act == "pin":
            user_state[cid] = f"ADM_PROD_IN:{p[2]}"
            tg_call(bot.send_message, cid, "Send stock lines (or upload `.txt`/`.csv`/`.xlsx` file):", reply_markup=back_inline_markup(f"biz:pview:{p[2]}"))
        elif act == "pout":
            pr = next((x for x in bot1_config.get("products", []) if x["id"] == p[2]), None)
            if pr and pr.get("stock"):
                fp = f"stock_{pr['id']}.txt"
                with open(fp, "w", encoding="utf-8") as f:
                    f.write("\n".join(pr["stock"]))
                send_doc_safe(cid, fp, caption=f"📤 Stock for {pr['name']} ({len(pr['stock'])})")
                os.remove(fp)
            else:
                tg_call(bot.send_message, cid, "Stock is empty.", reply_markup=back_inline_markup("biz:prods"))
        elif act == "pdel":
            bot1_config["products"] = [x for x in bot1_config.get("products", []) if x["id"] != p[2]]
            save_cfg(bot1_config)
            send_admin_biz_menu(cid, mid)
        elif act == "add_task":
            user_state[cid] = "ADM_ADD_TASK"
            tg_call(bot.send_message, cid, "Send task in format:\n<code>Title | Reward | Description</code>", parse_mode="HTML", reply_markup=back_inline_markup("adm:biz"))
        elif act == "tasks":
            mk = InlineKeyboardMarkup(row_width=1)
            for tk in bot1_config.get("tasks_list", []):
                mk.add(ibtn(f"🗑️ Del: {tk['title']}", callback_data=f"biz:tdel:{tk['id']}", color_key="no"))
            mk.add(back_ibtn("adm:biz"))
            edit_or_send(cid, mid, "🎯 <b>Manage Tasks</b>", reply_markup=mk)
        elif act == "tdel":
            bot1_config["tasks_list"] = [x for x in bot1_config.get("tasks_list", []) if x["id"] != p[2]]
            save_cfg(bot1_config)
            send_admin_biz_menu(cid, mid)
        elif act == "wdrs":
            pend = [w for w in bot1_config.get("withdraw_requests", []) if w.get("status") == "pending"]
            if not pend:
                edit_or_send(cid, mid, "No pending withdrawals.", reply_markup=back_inline_markup("adm:biz"))
                return
            for w in pend[:10]:
                mk = InlineKeyboardMarkup()
                mk.add(
                    ibtn("✅ Approve", callback_data=f"biz:wok:{w['id']}", color_key="yes"),
                    ibtn("❌ Reject & Refund", callback_data=f"biz:wno:{w['id']}", color_key="no"),
                )
                mk.add(back_ibtn("adm:biz"))
                tg_call(bot.send_message, cid, f"💸 WDR #{w['id']}\nUser: <code>{w['uid']}</code>\nAmount: {w['amount']}\nMethod: {html.escape(w['method'])}\nAcc: {html.escape(w['acc'])}", parse_mode="HTML", reply_markup=mk)
        elif act in ("wok", "wno"):
            w = next((x for x in bot1_config.get("withdraw_requests", []) if x["id"] == p[2] and x["status"] == "pending"), None)
            if w:
                if act == "wok":
                    w["status"] = "approved"
                    tg_call(bot.send_message, w["uid"], f"{em('check')} Withdraw #{w['id']} ({w['amount']}) Approved!", parse_mode="HTML")
                else:
                    w["status"] = "rejected"
                    u = ensure_user(w["uid"])
                    u["balance"] = round(float(u.get("balance", 0)) + float(w["amount"]), 4)
                    tg_call(bot.send_message, w["uid"], f"{em('cross')} Withdraw #{w['id']} Rejected & Refunded.", parse_mode="HTML")
                save_cfg(bot1_config)
                edit_or_send(cid, mid, f"Updated Withdraw #{w['id']} → {w['status']}", reply_markup=back_inline_markup("adm:biz"))
        elif act == "proofs":
            pend = [s for s in bot1_config.get("task_submissions", []) if s.get("status") == "pending"]
            if not pend:
                edit_or_send(cid, mid, "No pending task proofs.", reply_markup=back_inline_markup("adm:biz"))
                return
            for s in pend[:10]:
                mk = InlineKeyboardMarkup()
                mk.add(
                    ibtn("✅ Approve & Pay", callback_data=f"biz:pok:{s['id']}", color_key="yes"),
                    ibtn("❌ Reject", callback_data=f"biz:pno:{s['id']}", color_key="no"),
                )
                mk.add(back_ibtn("adm:biz"))
                tg_call(bot.send_message, cid, f"🎯 Proof #{s['id']}\nUser: <code>{s['uid']}</code> | Reward: {s['reward']}\nProof: {html.escape(s.get('text','[Media]'))}", parse_mode="HTML", reply_markup=mk)
        elif act in ("pok", "pno"):
            s = next((x for x in bot1_config.get("task_submissions", []) if x["id"] == p[2] and x["status"] == "pending"), None)
            if s:
                if act == "pok":
                    s["status"] = "approved"
                    u = ensure_user(s["uid"])
                    u["balance"] = round(float(u.get("balance", 0)) + float(s["reward"]), 4)
                    tg_call(bot.send_message, s["uid"], f"{em('check')} Task Proof Approved! +{s['reward']} added.", parse_mode="HTML")
                else:
                    s["status"] = "rejected"
                    tg_call(bot.send_message, s["uid"], f"{em('cross')} Task Proof Rejected.", parse_mode="HTML")
                save_cfg(bot1_config)
                edit_or_send(cid, mid, f"Updated Proof #{s['id']} → {s['status']}", reply_markup=back_inline_markup("adm:biz"))
        return


def _forward_support_to_admins(message, prefix_label="Support"):
    cid = message.chat.id
    mk = InlineKeyboardMarkup()
    mk.add(ibtn(f"💬 Reply to {cid}", callback_data=f"sup:reply:{cid}", color_key="yes"))
    hdr = f"{em('sos')} <b>{prefix_label}</b>\n{em('user')} {user_tag_html(cid)} | <code>{cid}</code>"
    for aid in bot1_config.get("admins", [PRIMARY_ADMIN_ID]):
        try:
            tg_call(bot.send_message, aid, hdr, parse_mode="HTML", reply_markup=mk)
            bot.copy_message(aid, cid, message.message_id)
        except Exception:
            pass


@bot.message_handler(content_types=["document"])
def handle_documents(message):
    global bot1_config
    cid = message.chat.id
    ensure_user(message.from_user or cid, cid)
    if is_banned(cid):
        return
    if not check_force_join(cid):
        send_force_join_msg(cid)
        return
    if not is_authorized(cid):
        return

    mode = user_state.get(cid)
    if mode is None:
        tg_call(bot.reply_to, message, t(cid, "action_cancelled"), parse_mode="HTML", reply_markup=get_reply_keyboard(cid))
        return

    if mode == "ADM_RESTORE_DB" and is_admin(cid):
        user_state.pop(cid, None)
        try:
            fi = bot.get_file(message.document.file_id)
            raw_b = bot.download_file(fi.file_path)
            loaded = json.loads(raw_b.decode("utf-8"))
            bot1_config = _migrate_cfg(loaded)
            save_cfg(bot1_config)
            tg_call(bot.reply_to, message, f"{em('check')} Database Restored! Total Users: <b>{len(bot1_config.get('users',{}))}</b>", parse_mode="HTML", reply_markup=get_reply_keyboard(cid))
        except Exception as e:
            tg_call(bot.reply_to, message, f"{em('cross')} Invalid Backup JSON: {html.escape(str(e))}", parse_mode="HTML")
        return

    if mode == "WAIT_SUPPORT":
        user_state.pop(cid, None)
        _forward_support_to_admins(message, "New Support Ticket")
        tg_call(bot.reply_to, message, f"{em('check')} Sent to Admin Support!", parse_mode="HTML")
        return

    if mode.startswith("WAIT_TSK_PROOF:"):
        tid = mode.split(":", 1)[1]
        user_state.pop(cid, None)
        tsk = next((x for x in bot1_config.get("tasks_list", []) if x["id"] == tid), None)
        if tsk:
            sid = str(random.randint(10000, 99999))
            bot1_config.setdefault("task_submissions", []).append({"id": sid, "uid": cid, "tid": tid, "reward": tsk["reward"], "text": "[File Proof]", "status": "pending"})
            save_cfg(bot1_config)
            _forward_support_to_admins(message, f"Task Proof #{sid} ({tsk['title']})")
            tg_call(bot.reply_to, message, f"{em('check')} Proof submitted!", parse_mode="HTML")
        return

    if mode.startswith("ADM_PROD_IN:") and is_admin(cid):
        pid = mode.split(":", 1)[1]
        user_state.pop(cid, None)
        pr = next((x for x in bot1_config.get("products", []) if x["id"] == pid), None)
        if not pr:
            return
        fi = bot.get_file(message.document.file_id)
        data_b = bot.download_file(fi.file_path)
        fname = (message.document.file_name or "").lower()
        items = []
        if fname.endswith(".xlsx"):
            tmp = f"prod_{cid}_{int(time.time())}.xlsx"
            try:
                with open(tmp, "wb") as f:
                    f.write(data_b)
                wb = openpyxl.load_workbook(tmp, read_only=True, data_only=True)
                for sh in wb.worksheets:
                    for r in sh.iter_rows(values_only=True):
                        row_s = " | ".join(str(x).strip() for x in r if x is not None).strip()
                        if row_s:
                            items.append(row_s)
                wb.close()
            finally:
                if os.path.exists(tmp):
                    os.remove(tmp)
        else:
            items = [ln.strip() for ln in data_b.decode("utf-8", errors="ignore").splitlines() if ln.strip()]
        pr.setdefault("stock", []).extend(items)
        save_cfg(bot1_config)
        tg_call(bot.reply_to, message, f"{em('check')} Added <b>{len(items)}</b> items to {html.escape(pr['name'])}!", parse_mode="HTML")
        return

    if mode != "WAITING_CHECK":
        user_state.pop(cid, None)
        tg_call(bot.reply_to, message, t(cid, "action_cancelled"), parse_mode="HTML")
        return

    user_state.pop(cid, None)
    msg = tg_call(bot.reply_to, message, t(cid, "downloading"), parse_mode="HTML")
    tmp_xlsx = None
    try:
        orig_name = message.document.file_name or "file.txt"
        lower_name = orig_name.lower()
        fi = bot.get_file(message.document.file_id)
        raw_bytes = bot.download_file(fi.file_path)

        if lower_name.endswith(".xlsx"):
            tmp_xlsx = f"temp_{cid}_{int(time.time())}.xlsx"
            with open(tmp_xlsx, "wb") as f:
                f.write(raw_bytes)
            accounts = parse_excel_accounts(tmp_xlsx, cid)
        elif lower_name.endswith(".csv"):
            accounts = parse_csv_accounts(raw_bytes.decode("utf-8", errors="ignore"), cid)
        else:
            accounts = parse_input_file_or_text(raw_bytes.decode("utf-8", errors="ignore"))

        if not accounts:
            tg_call(bot.edit_message_text, t(cid, "no_accounts"), cid, msg.message_id, parse_mode="HTML", reply_markup=back_inline_markup("nav:home"))
            return
        threading.Thread(target=process_cookie_checking_fast, args=(accounts, cid, msg.message_id, orig_name), daemon=True).start()
    except Exception as e:
        tg_call(bot.send_message, cid, f"{em('cross')} Error: {html.escape(str(e))}", parse_mode="HTML")
    finally:
        if tmp_xlsx and os.path.exists(tmp_xlsx):
            try:
                os.remove(tmp_xlsx)
            except Exception:
                pass


@bot.message_handler(content_types=["photo", "video", "audio", "voice", "sticker"])
def handle_other_media(message):
    cid = message.chat.id
    ensure_user(message.from_user or cid, cid)
    if is_banned(cid) or not check_force_join(cid) or not is_authorized(cid):
        return
    mode = user_state.get(cid)
    if mode == "WAIT_SUPPORT":
        user_state.pop(cid, None)
        _forward_support_to_admins(message, "New Support Ticket")
        tg_call(bot.reply_to, message, f"{em('check')} Sent to Admin Support!", parse_mode="HTML")
        return
    if mode and mode.startswith("WAIT_TSK_PROOF:"):
        tid = mode.split(":", 1)[1]
        user_state.pop(cid, None)
        tsk = next((x for x in bot1_config.get("tasks_list", []) if x["id"] == tid), None)
        if tsk:
            sid = str(random.randint(10000, 99999))
            bot1_config.setdefault("task_submissions", []).append({"id": sid, "uid": cid, "tid": tid, "reward": tsk["reward"], "text": "[Media Proof]", "status": "pending"})
            save_cfg(bot1_config)
            _forward_support_to_admins(message, f"Task Proof #{sid}")
            tg_call(bot.reply_to, message, f"{em('check')} Proof submitted!", parse_mode="HTML")
        return
    if mode and mode.startswith("ADM_REPLY:") and is_admin(cid):
        tuid = int(mode.split(":", 1)[1])
        user_state.pop(cid, None)
        bot.copy_message(tuid, cid, message.message_id)
        tg_call(bot.reply_to, message, f"{em('check')} Sent to <code>{tuid}</code>!", parse_mode="HTML")
        return
    tg_call(bot.reply_to, message, t(cid, "action_cancelled"), parse_mode="HTML")


@bot.message_handler(content_types=["text"])
def handle_text(message):
    cid = message.chat.id
    ensure_user(message.from_user or cid, cid)
    raw = (message.text or "").strip()
    if raw.startswith("/"):
        return
    if is_banned(cid):
        tg_call(bot.reply_to, message, t(cid, "banned"), parse_mode="HTML")
        return
    if not check_force_join(cid):
        send_force_join_msg(cid)
        return
    if not is_authorized(cid):
        tg_call(bot.reply_to, message, t(cid, "access_denied"), parse_mode="HTML")
        return

    act = resolve_button_action(raw)
    if act:
        trigger_action(cid, act)
        return

    mode = user_state.get(cid)
    if mode is None:
        tg_call(bot.reply_to, message, t(cid, "action_cancelled"), parse_mode="HTML", reply_markup=get_reply_keyboard(cid))
        return

    if raw.lower() == "cancel":
        user_state.pop(cid, None)
        tg_call(bot.reply_to, message, t(cid, "action_cancelled"), parse_mode="HTML", reply_markup=get_reply_keyboard(cid))
        return

    user_state.pop(cid, None)

    if mode == "WAIT_XL_CUSTOM":
        p = [x.strip().upper() for x in raw.split("|")]
        if len(p) == 5 and p[4]:
            cfg = {"sheet": p[0], "u": p[1], "p": p[2], "2fa": p[3], "c": p[4]}
            bot1_config.setdefault("excel_settings", {})[str(cid)] = cfg
            save_cfg(bot1_config)
            tg_call(bot.reply_to, message, f"{em('check')} Saved: <code>{format_excel_cfg(cfg)}</code>", parse_mode="HTML")
        else:
            user_state[cid] = "WAIT_XL_CUSTOM"
            tg_call(bot.reply_to, message, f"{em('cross')} Invalid format! Example: <code>ALL|A|B|C|D</code>", parse_mode="HTML", reply_markup=back_inline_markup("nav:excel"))
        return

    if mode == "WAIT_GLOBAL_PROXY" and is_admin(cid):
        w = tg_call(bot.reply_to, message, "⏳ Testing proxy...")
        ok, st, info = test_proxy_connection(raw)
        if ok:
            bot1_config["proxy"] = raw
            bot1_config["proxy_enabled"] = True
            bot1_config["proxy_style"] = st
            save_cfg(bot1_config)
            edit_or_send(cid, w.message_id, f"{em('check')} Global Proxy ON! Exit: <code>{html.escape(str(info))}</code>")
            send_proxy_menu(cid)
        else:
            user_state[cid] = "WAIT_GLOBAL_PROXY"
            edit_or_send(cid, w.message_id, f"{em('cross')} Failed: <code>{html.escape(str(info))}</code>\nSend a valid proxy:", reply_markup=back_inline_markup("nav:proxy"))
        return

    if mode == "WAIT_USER_PROXY":
        w = tg_call(bot.reply_to, message, "⏳ Testing your proxy...")
        ok, st, info = test_proxy_connection(raw)
        if ok:
            bot1_config.setdefault("user_proxies", {})[str(cid)] = {"mode": "custom", "proxy": raw, "style": st}
            save_cfg(bot1_config)
            edit_or_send(cid, w.message_id, f"{em('check')} Your Proxy ON! Exit: <code>{html.escape(str(info))}</code>")
            send_proxy_menu(cid)
        else:
            user_state[cid] = "WAIT_USER_PROXY"
            edit_or_send(cid, w.message_id, f"{em('cross')} Failed: <code>{html.escape(str(info))}</code>\nSend a valid proxy:", reply_markup=back_inline_markup("nav:proxy"))
        return

    if mode == "WAIT_SUPPORT":
        _forward_support_to_admins(message, "New Support Ticket")
        tg_call(bot.reply_to, message, f"{em('check')} Your message was sent to Admin Support!", parse_mode="HTML")
        return

    if mode == "WAIT_WDR":
        p = [x.strip() for x in raw.split("|")]
        if len(p) >= 3:
            try:
                amt = float(p[0])
                u = ensure_user(cid)
                min_w = float(bot1_config.get("min_withdraw", 1.0))
                if amt < min_w or amt > float(u.get("balance", 0.0)):
                    tg_call(bot.reply_to, message, f"{em('warn')} Invalid amount (Min: {min_w}, Balance: {u.get('balance',0)}).", parse_mode="HTML")
                    return
                u["balance"] = round(float(u["balance"]) - amt, 4)
                wid = str(random.randint(10000, 99999))
                bot1_config.setdefault("withdraw_requests", []).append({"id": wid, "uid": cid, "amount": amt, "method": p[1], "acc": p[2], "status": "pending"})
                save_cfg(bot1_config)
                tg_call(bot.reply_to, message, f"{em('check')} Withdraw request #{wid} submitted!", parse_mode="HTML")
            except Exception:
                tg_call(bot.reply_to, message, f"{em('cross')} Invalid amount!", parse_mode="HTML")
        else:
            tg_call(bot.reply_to, message, "Use: <code>AMOUNT | METHOD | ACCOUNT</code>", parse_mode="HTML")
        return

    if mode.startswith("WAIT_TSK_PROOF:"):
        tid = mode.split(":", 1)[1]
        tsk = next((x for x in bot1_config.get("tasks_list", []) if x["id"] == tid), None)
        if tsk:
            sid = str(random.randint(10000, 99999))
            bot1_config.setdefault("task_submissions", []).append({"id": sid, "uid": cid, "tid": tid, "reward": tsk["reward"], "text": raw, "status": "pending"})
            save_cfg(bot1_config)
            _forward_support_to_admins(message, f"Task Proof #{sid} ({tsk['title']})")
            tg_call(bot.reply_to, message, f"{em('check')} Proof submitted!", parse_mode="HTML")
        return

    if is_admin(cid):
        if mode.startswith("ADM_REPLY:"):
            tuid = int(mode.split(":", 1)[1])
            tg_call(bot.send_message, tuid, f"{em('crown')} <b>Admin Support Reply:</b>\n\n{html.escape(raw)}", parse_mode="HTML")
            tg_call(bot.reply_to, message, f"{em('check')} Reply sent to <code>{tuid}</code>!", parse_mode="HTML")
            return
        if mode == "ADM_BROADCAST":
            ok_cnt = 0
            for k in list(bot1_config.get("users", {}).keys()):
                try:
                    bot.send_message(int(k), f"{em('megaphone')} <b>Announcement:</b>\n\n{html.escape(raw)}", parse_mode="HTML")
                    ok_cnt += 1
                    time.sleep(0.05)
                except Exception:
                    pass
            tg_call(bot.reply_to, message, f"{em('check')} Broadcast sent to <b>{ok_cnt}</b> users!", parse_mode="HTML")
            return
        if mode == "ADM_ADD_ALLOW":
            if raw.lstrip("-").isdigit():
                al = bot1_config.setdefault("allowed_users", [])
                uid_i = int(raw)
                if uid_i not in al:
                    al.append(uid_i)
                    save_cfg(bot1_config)
                tg_call(bot.reply_to, message, f"{em('check')} Approved <code>{uid_i}</code>!", parse_mode="HTML")
            return
        if mode.startswith("ADM_BAL:"):
            _, tuid_s, act = mode.split(":")
            try:
                amt = abs(float(raw))
                u = ensure_user(int(tuid_s))
                u["balance"] = round(float(u.get("balance", 0)) + (amt if act == "addbal" else -amt), 4)
                if u["balance"] < 0:
                    u["balance"] = 0.0
                save_cfg(bot1_config)
                tg_call(bot.reply_to, message, f"{em('check')} New balance: <b>{u['balance']}</b>", parse_mode="HTML")
            except Exception:
                tg_call(bot.reply_to, message, "❌ Invalid number!")
            return
        if mode.startswith("ADM_CFG:"):
            key = mode.split(":", 1)[1]
            if key == "workers":
                if raw.isdigit():
                    bot1_config["workers"] = max(1, min(500, int(raw)))
            elif key == "auto_backup_mins":
                if raw.isdigit():
                    bot1_config["auto_backup_mins"] = max(5, min(1440, int(raw)))
            elif key == "backup_bot_token":
                bot1_config["backup_bot_token"] = "" if raw.lower() == "clear" else raw
            elif key in ("referral_reward", "min_withdraw"):
                try:
                    bot1_config[key] = float(raw)
                except Exception:
                    pass
            else:
                bot1_config[key] = raw
            save_cfg(bot1_config)
            tg_call(bot.reply_to, message, f"{em('check')} Updated <b>{key}</b>!", parse_mode="HTML")
            return
        if mode.startswith("ADM_EMO:"):
            ekey = mode.split(":", 1)[1]
            ce = bot1_config.setdefault("custom_emojis", {})
            if raw.lower() == "clear":
                ce.pop(ekey, None)
            else:
                ce_id = None
                if message.entities:
                    for ent in message.entities:
                        if ent.type == "custom_emoji" and getattr(ent, "custom_emoji_id", None):
                            ce_id = str(ent.custom_emoji_id)
                            break
                if not ce_id and raw.isdigit():
                    ce_id = raw
                if ce_id:
                    ce[ekey] = ce_id
                else:
                    DEFAULT_CUSTOM_EMOJIS[ekey] = raw[:4]
                    ce.pop(ekey, None)
            save_cfg(bot1_config)
            tg_call(bot.reply_to, message, f"{em('check')} Updated emoji <b>{ekey}</b> → {em(ekey)}", parse_mode="HTML")
            return
        if mode == "ADM_ADD_PROD":
            p = [x.strip() for x in raw.split("|")]
            if len(p) >= 2:
                pid = str(random.randint(1000, 9999))
                bot1_config.setdefault("products", []).append({"id": pid, "name": p[0], "price": float(p[1]), "desc": p[2] if len(p) > 2 else "", "stock": []})
                save_cfg(bot1_config)
                tg_call(bot.reply_to, message, f"{em('check')} Product <b>{html.escape(p[0])}</b> added!", parse_mode="HTML")
            return
        if mode.startswith("ADM_PROD_IN:"):
            pid = mode.split(":", 1)[1]
            pr = next((x for x in bot1_config.get("products", []) if x["id"] == pid), None)
            if pr:
                items = [ln.strip() for ln in raw.splitlines() if ln.strip()]
                pr.setdefault("stock", []).extend(items)
                save_cfg(bot1_config)
                tg_call(bot.reply_to, message, f"{em('check')} Added <b>{len(items)}</b> items!", parse_mode="HTML")
            return
        if mode == "ADM_ADD_TASK":
            p = [x.strip() for x in raw.split("|")]
            if len(p) >= 2:
                tid = str(random.randint(1000, 9999))
                bot1_config.setdefault("tasks_list", []).append({"id": tid, "title": p[0], "reward": float(p[1]), "desc": p[2] if len(p) > 2 else ""})
                save_cfg(bot1_config)
                tg_call(bot.reply_to, message, f"{em('check')} Task <b>{html.escape(p[0])}</b> added!", parse_mode="HTML")
            return

    if mode == "WAITING_CHECK":
        accounts = parse_input_file_or_text(raw)
        if not accounts:
            tg_call(bot.reply_to, message, t(cid, "no_accounts"), parse_mode="HTML", reply_markup=back_inline_markup("nav:home"))
            return
        msg = tg_call(bot.reply_to, message, "⏳ Starting...", parse_mode="HTML")
        threading.Thread(target=process_cookie_checking_fast, args=(accounts, cid, msg.message_id, "Raw Text"), daemon=True).start()
        return

    tg_call(bot.reply_to, message, t(cid, "action_cancelled"), parse_mode="HTML", reply_markup=get_reply_keyboard(cid))


def notify_admins_on_startup():
    if not bot1_config.get("startup_admin_ping", True):
        return
    for aid in bot1_config.get("admins", [PRIMARY_ADMIN_ID]):
        try:
            tg_call(bot.send_message, aid, f"{em('refresh')} Update Now Bot /start", parse_mode="HTML")
        except Exception:
            pass


if __name__ == "__main__":
    print(f"Bot Started ({bot1_config.get('workers',100)} Workers)...")
    create_local_backup(include_zip=False, save_snapshot=True)
    _db_dirty = True
    _backup_event.set()
    threading.Thread(target=realtime_backup_worker, daemon=True).start()
    notify_admins_on_startup()
    while True:
        try:
            bot.infinity_polling(skip_pending=True, timeout=60, long_polling_timeout=60)
        except KeyboardInterrupt:
            create_local_backup(include_zip=False, save_snapshot=True)
            print("Bot stopped.")
            break
        except Exception as e:
            err_str = str(e)
            print(f"Polling error: {err_str} - Saving emergency backup...")
            if "401" in err_str or "unauthorized" in err_str.lower() or "forbidden" in err_str.lower():
                trigger_emergency_backup(err_str)
            else:
                create_local_backup(include_zip=False, save_snapshot=True)
            time.sleep(5)