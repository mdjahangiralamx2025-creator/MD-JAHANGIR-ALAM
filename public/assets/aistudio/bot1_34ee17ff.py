import os
import json
import re
import shutil
import time
import zipfile
import html
import random
import string
import base64
import threading
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime
import requests
from requests.adapters import HTTPAdapter
import urllib3
import telebot
from telebot.types import (
    ReplyKeyboardMarkup,
    KeyboardButton,
    InlineKeyboardMarkup,
    InlineKeyboardButton,
)

urllib3.disable_warnings(urllib3.exceptions.InsecureRequestWarning)

try:
    import openpyxl
    from openpyxl import Workbook
    from openpyxl.styles import Font, PatternFill, Alignment
except ImportError:
    os.system("pip install openpyxl")
    import openpyxl
    from openpyxl import Workbook
    from openpyxl.styles import Font, PatternFill, Alignment

# ============================================================
# কনফিগারেশন
# ============================================================
BOT_TOKEN = "8840935468:AAGobLtTPCrrX1xTVAbygUlXc2mn977jXVc"
MAX_WORKERS = 100  # একসাথে ১০০টি কুকি চেক করবে

bot = telebot.TeleBot(BOT_TOKEN.strip())
CONFIG_FILE = "bot1_config.json"
config_lock = threading.Lock()


def load_cfg():
    if os.path.exists(CONFIG_FILE):
        try:
            with open(CONFIG_FILE, "r", encoding="utf-8") as f:
                data = json.load(f)
                data.setdefault("proxy", "")
                data.setdefault("proxy_enabled", bool(data.get("proxy", "").strip()))
                data.setdefault("proxy_style", "exact")
                data.setdefault("admin_id", None)
                data.setdefault("public_mode", False)
                data.setdefault("allowed_users", [])
                data.setdefault("known_users", [])
                data.setdefault("user_languages", {})
                data.setdefault("excel_settings", {})
                return data
        except Exception:
            pass
    return {
        "proxy": "",
        "proxy_enabled": False,
        "proxy_style": "exact",
        "admin_id": None,
        "public_mode": False,
        "allowed_users": [],
        "known_users": [],
        "user_languages": {},
        "excel_settings": {},
    }


def save_cfg(cfg):
    with config_lock:
        with open(CONFIG_FILE, "w", encoding="utf-8") as f:
            json.dump(cfg, f, indent=2, ensure_ascii=False)


bot1_config = load_cfg()
user_state = {}
pending_only_cookies = {}
thread_local = threading.local()

USER_AGENTS_POOL = [
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36",
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
]

# ============================================================
# Telegram Flood-Safe কল হেল্পার
# ============================================================


def tg_call(func, *args, is_progress_edit=False, **kwargs):
    for _ in range(5):
        try:
            return func(*args, **kwargs)
        except telebot.apihelper.ApiTelegramException as e:
            msg_str = str(e).lower()
            if "message is not modified" in msg_str:
                return None
            if e.error_code == 429:
                if is_progress_edit:
                    return None
                retry_after = 5
                m = re.search(r"retry after (\d+)", msg_str)
                if m:
                    retry_after = int(m.group(1)) + 1
                time.sleep(min(retry_after, 65))
                continue
            raise
    return None


# ============================================================
# অ্যাডমিন ও ইউজার পারমিশন হেল্পার
# ============================================================


def is_admin(chat_id):
    return bot1_config.get("admin_id") == chat_id


def is_authorized(chat_id):
    if is_admin(chat_id):
        return True
    if bot1_config.get("public_mode", False):
        return True
    return chat_id in bot1_config.get("allowed_users", [])


def track_user(chat_id):
    known = bot1_config.setdefault("known_users", [])
    if chat_id not in known:
        known.append(chat_id)
        save_cfg(bot1_config)


# ============================================================
# মাল্টি-ল্যাঙ্গুয়েজ (প্রথমে English + সব ভাষা)
# ============================================================

LANGUAGES = {
    "en": "🇺🇸 English",
    "bn": "🇧🇩 বাংলা",
    "hi": "🇮🇳 हिन्दी",
    "ur": "🇵🇰 اردو",
    "ru": "🇷🇺 Русский",
    "ar": "🇸🇦 العربية",
    "es": "🇪🇸 Español",
    "pt": "🇧🇷 Português",
    "id": "🇮🇩 Indonesia",
    "tr": "🇹🇷 Türkçe",
    "fr": "🇫🇷 Français",
    "zh": "🇨🇳 中文",
}

TEXTS = {
    "en": {
        "choose_lang": "🌐 <b>Choose your language anytime:</b>",
        "lang_saved": "✅ Language updated: <b>{lang}</b>",
        "welcome": (
            "👑 <b>{workers}-Worker Turbo Checker & LZT Bot</b>\n\n"
            "🌐 <b>Proxy:</b> {proxy_stat}\n"
            "📊 <b>Excel Setup:</b> <code>{excel_stat}</code>\n"
            "🗣️ <b>Language:</b> {lang_name}\n"
            "🆔 <b>Your ID:</b> <code>{uid}</code>\n\n"
            "👇 Tap any button below to start:"
        ),
        "access_denied": "🚫 <b>Access Denied!</b>\nOnly the Admin can grant access.\n🆔 Your ID: <code>{uid}</code>",
        "admin_only_action": "🔒 <b>Admin Only!</b> Only the bot Admin can change this.",
        "proxy_on": "🟢 ON",
        "proxy_off": "🔴 OFF (Local IP)",
        "btn_check": "⚡ Check Cookies (100x)",
        "btn_lzt": "📦 LZT JSON Zip",
        "btn_only": "🍪 Only Cookies",
        "btn_proxy": "🌐 Proxy Settings",
        "btn_excel": "📊 Excel Columns",
        "btn_lang": "🗣️ Language",
        "btn_admin": "👑 Admin Panel",
        "prompt_check": (
            "⚡ <b>{workers}-Worker Turbo Checker Active!</b>\n"
            "🌐 Proxy: {proxy_stat}\n\n"
            "👉 Send your <b>Excel (.xlsx), TXT file, or raw text</b>.\n"
            "📊 Current Excel Mapping: <code>{excel_stat}</code>"
        ),
        "prompt_lzt": (
            "📦 <b>LZT JSON Zip Mode Active!</b>\n\n"
            "👉 Send your <b>Excel (.xlsx), TXT file, or raw text</b>.\n"
            "📁 You will receive the <b>.zip</b> & combo file directly."
        ),
        "prompt_only": (
            "🍪 <b>Only Cookies Mode Active!</b>\n\n"
            "👉 Send raw cookies only (Text, <code>.txt</code>, <code>.json</code>, or <code>.xlsx</code>)."
        ),
        "only_choose_action": "🍪 Found <b>{count}</b> cookies!\n👇 Choose an action:",
        "only_act_check": "⚡ Check Cookies (100x)",
        "only_act_lzt": "📦 Make LZT JSON Zip",
        "only_expired": "⚠️ Session expired. Please send cookies again.",
        "proxy_menu": (
            "🌐 <b>Proxy Manager</b>\n\n"
            "📡 <b>Status:</b> {status}\n"
            "🔗 <b>Saved Proxy:</b> <code>{saved}</code>\n\n"
            "👇 Choose an option:"
        ),
        "proxy_none": "None",
        "px_btn_set": "➕ Set / Change Proxy",
        "px_btn_on": "🟢 Turn Proxy ON",
        "px_btn_off": "🔴 Turn Proxy OFF",
        "px_btn_del": "🗑️ Delete Proxy",
        "prompt_proxy": (
            "🌐 <b>Send your Proxy to test & save:</b>\n"
            "• <code>IP:PORT:USER:PASS</code>\n"
            "• <code>IP:PORT</code>\n"
            "• <code>USER:PASS@IP:PORT</code>"
        ),
        "proxy_testing": "⏳ Testing proxy connection & auth...",
        "proxy_saved": "✅ <b>Valid Proxy Verified & Turned ON!</b>\n\n🌍 Exit Info: <code>{ip}</code>\n🔗 <code>{proxy}</code>",
        "proxy_wrong": "❌ <b>Wrong Proxy / Not Working!</b>\n⚠️ Reason: <code>{reason}</code>\n\n👉 Please enter a valid working proxy:",
        "proxy_toggled_on": "🟢 Proxy Turned <b>ON</b>!",
        "proxy_toggled_off": "🔴 Proxy Turned <b>OFF</b>! (Running on Local IP)",
        "proxy_no_saved": "⚠️ No saved proxy found! Click <b>➕ Set / Change Proxy</b> first.",
        "proxy_deleted": "🗑️ Proxy Deleted! (Running on Local IP)",
        "excel_menu": (
            "📊 <b>Excel Sheet & Column Setup</b>\n\n"
            "Current Setup: <code>{excel_stat}</code>\n\n"
            "👇 Choose a preset or click <b>Custom Setup</b>:"
        ),
        "excel_preset_1": "📋 A:User | B:Pass | C:2FA | D:Cookies",
        "excel_preset_2": "📋 A:User | B:Pass | C:Cookies (No 2FA)",
        "excel_preset_3": "🍪 A:Cookies Only",
        "excel_custom_btn": "✏️ Custom Sheet & Columns",
        "excel_custom_prompt": (
            "✏️ <b>Send Custom Excel Mapping in this format:</b>\n"
            "<code>SHEET|USER_COL|PASS_COL|2FA_COL|COOKIE_COL</code>\n\n"
            "📌 Examples:\n"
            "• <code>ALL|A|B|C|D</code>\n"
            "• <code>1|A|B|-|C</code>\n"
            "• <code>2|-|-|-|A</code>\n\n"
            "<i>Use <code>-</code> if a column is empty.</i>"
        ),
        "excel_saved": "✅ Excel Setup Saved: <code>{excel_stat}</code>",
        "excel_invalid": "❌ Invalid format! Example: <code>ALL|A|B|C|D</code> or <code>1|A|B|-|C</code>",
        "downloading": "⏳ Downloading and reading file...",
        "processing": "⏳ Starting process...",
        "no_accounts": "❌ No valid accounts or cookies found!",
        "checking_progress": (
            "⚡ <b>Checking with {workers} Workers... [{done}/{total}]</b>\n\n"
            "🟢 100% Live Cookies: <b>{live}</b>\n"
            "🔴 Dead: <b>{dead}</b>\n"
            "🟠 Checkpoint: <b>{cp}</b>"
        ),
        "check_report": (
            "🎯 <b>{workers}-Worker Check Complete!</b>\n"
            "📅 Date: <b>{date}</b> | ⏰ Time: <b>{time}</b>\n\n"
            "📦 Total Checked: <b>{total}</b>\n\n"
            "🟢 <b>100% Live Cookies: {live}</b>\n"
            "🔴 <b>Dead: {dead}</b>\n"
            "🟠 <b>Checkpoint: {cp}</b>\n\n"
            "📁 Your Excel (.xlsx) files are attached below:"
        ),
        "cap_live": "🟢 100% Live Cookies: {n} | 📅 {date} | ⏰ {time}",
        "cap_dead": "🔴 Dead: {n} | 📅 {date} | ⏰ {time}",
        "cap_cp": "🟠 Checkpoint: {n} | 📅 {date} | ⏰ {time}",
        "lzt_caption": (
            "🎉 <b>LZT JSON Cookies Zip Ready!</b>\n\n"
            "📦 Total Accounts: <b>{total}</b>\n"
            "📁 Format: <b>Official JSON (.json)</b>\n"
            "🔤 Sorted: <b>A to Z</b>"
        ),
        "lzt_combos_cap": "📋 <b>A-Z Combos Text File</b>\n(Includes <code>user:pass:2FA</code> if present)",
        "error_prefix": "❌ Error: {err}",
    },
    "bn": {
        "choose_lang": "🌐 <b>যেকোনো সময় ভাষা পরিবর্তন করুন:</b>",
        "lang_saved": "✅ ভাষা সেভ হয়েছে: <b>{lang}</b>",
        "welcome": (
            "👑 <b>{workers}-ওয়ার্কার টার্বো চেকার ও LZT বট</b>\n\n"
            "🌐 <b>প্রক্সি:</b> {proxy_stat}\n"
            "📊 <b>Excel সেটআপ:</b> <code>{excel_stat}</code>\n"
            "🗣️ <b>ভাষা:</b> {lang_name}\n"
            "🆔 <b>আপনার ID:</b> <code>{uid}</code>\n\n"
            "👇 নিচের বাটনগুলোতে ক্লিক করুন:"
        ),
        "access_denied": "🚫 <b>অনুমতি নেই!</b>\nশুধুমাত্র অ্যাডমিন অনুমোদিত ইউজাররা এই বট চালাতে পারবেন।\n🆔 আপনার ID: <code>{uid}</code>",
        "admin_only_action": "🔒 <b>শুধুমাত্র Admin!</b> এটি শুধুমাত্র বটের Admin পরিবর্তন করতে পারবেন।",
        "proxy_on": "🟢 চালু (ON)",
        "proxy_off": "🔴 বন্ধ (OFF - লোকাল আইপি)",
        "btn_check": "⚡ কুঁকি চেক (100x)",
        "btn_lzt": "📦 LZT JSON জিপ",
        "btn_only": "🍪 শুধু কুকি মোড",
        "btn_proxy": "🌐 প্রক্সি সেটিংস",
        "btn_excel": "📊 Excel কলাম সেটআপ",
        "btn_lang": "🗣️ ভাষা পরিবর্তন",
        "btn_admin": "👑 Admin প্যানেল",
        "prompt_check": (
            "⚡ <b>{workers}-ওয়ার্কার টার্বো চেকার চালু!</b>\n"
            "🌐 প্রক্সি: {proxy_stat}\n\n"
            "👉 আপনার <b>Excel (.xlsx), TXT ফাইল বা টেক্সট</b> পাঠান।\n"
            "📊 বর্তমান Excel সেটআপ: <code>{excel_stat}</code>"
        ),
        "prompt_lzt": (
            "📦 <b>LZT JSON জিপ মোড চালু!</b>\n\n"
            "👉 আপনার <b>Excel (.xlsx), TXT ফাইল বা টেক্সট</b> পাঠান।\n"
            "📁 সরাসরি <b>.zip</b> ও কম্বো ফাইল পাবেন।"
        ),
        "prompt_only": (
            "🍪 <b>শুধু কুকি (Only Cookies) মোড চালু!</b>\n\n"
            "👉 ইউজারনেম/পাসওয়ার্ড ছাড়াই শুধু কুকি পাঠান (টেক্সট, <code>.txt</code>, <code>.json</code> বা <code>.xlsx</code>)।"
        ),
        "only_choose_action": "🍪 মোট <b>{count} টি</b> কুকি পাওয়া গেছে!\n👇 কী করতে চান বেছে নিন:",
        "only_act_check": "⚡ কুঁকি চেক (100x)",
        "only_act_lzt": "📦 LZT JSON জিপ বানান",
        "only_expired": "⚠️ সময় শেষ হয়ে গেছে। আবার কুকি পাঠান।",
        "proxy_menu": (
            "🌐 <b>প্রক্সি ম্যানেজার</b>\n\n"
            "📡 <b>অবস্থা:</b> {status}\n"
            "🔗 <b>সেভ করা প্রক্সি:</b> <code>{saved}</code>\n\n"
            "👇 নিচের বাটন থেকে অপশন বেছে নিন:"
        ),
        "proxy_none": "নেই",
        "px_btn_set": "➕ প্রক্সি সেট / পরিবর্তন",
        "px_btn_on": "🟢 প্রক্সি ON করুন",
        "px_btn_off": "🔴 প্রক্সি OFF করুন",
        "px_btn_del": "🗑️ প্রক্সি ডিলিট করুন",
        "prompt_proxy": (
            "🌐 <b>আপনার সঠিক প্রক্সি পাঠান (টেস্ট করে সেভ হবে):</b>\n"
            "• <code>IP:PORT:USER:PASS</code>\n"
            "• <code>IP:PORT</code>\n"
            "• <code>USER:PASS@IP:PORT</code>"
        ),
        "proxy_testing": "⏳ প্রক্সি কানেকশন ও ইউজার/পাসওয়ার্ড চেক করা হচ্ছে...",
        "proxy_saved": "✅ <b>১০০% সঠিক প্রক্সি সেভ ও চালু (ON) হয়েছে!</b>\n\n🌍 প্রক্সি IP: <code>{ip}</code>\n🔗 <code>{proxy}</code>",
        "proxy_wrong": "❌ <b>ভুল প্রক্সি / প্রক্সি কাজ করছে না!</b>\n⚠️ কারণ: <code>{reason}</code>\n\n👉 অনুগ্রহ করে আবার সঠিক প্রক্সি দিন:",
        "proxy_toggled_on": "🟢 প্রক্সি <b>ON</b> করা হয়েছে!",
        "proxy_toggled_off": "🔴 প্রক্সি <b>OFF</b> করা হয়েছে! (এখন লোকাল আইপিতে কাজ করবে)",
        "proxy_no_saved": "⚠️ কোনো প্রক্সি সেভ করা নেই! আগে <b>➕ প্রক্সি সেট</b> বাটনে গিয়ে প্রক্সি দিন।",
        "proxy_deleted": "🗑️ প্রক্সি ডিলিট করা হয়েছে! (এখন লোকাল আইপিতে কাজ করবে)",
        "excel_menu": (
            "📊 <b>Excel Sheet এবং কলাম সেটআপ</b>\n\n"
            "বর্তমান সেটআপ: <code>{excel_stat}</code>\n\n"
            "👇 রেডিমেড অপশন বেছে নিন অথবা <b>Custom Setup</b> দিন:"
        ),
        "excel_preset_1": "📋 A:User | B:Pass | C:2FA | D:Cookies",
        "excel_preset_2": "📋 A:User | B:Pass | C:Cookies (2FA ছাড়া)",
        "excel_preset_3": "🍪 A:শুধু Cookies",
        "excel_custom_btn": "✏️ কাস্টম Sheet ও Column সেট",
        "excel_custom_prompt": (
            "✏️ <b>আপনার Excel Sheet ও Column ফরম্যাট লিখে পাঠান:</b>\n"
            "<code>SHEET|USER_COL|PASS_COL|2FA_COL|COOKIE_COL</code>\n\n"
            "📌 উদাহরণ:\n"
            "• <code>ALL|A|B|C|D</code>\n"
            "• <code>1|A|B|-|C</code>\n"
            "• <code>2|-|-|-|A</code>\n\n"
            "<i>যে কলাম থাকবে না সেখানে <code>-</code> লিখুন।</i>"
        ),
        "excel_saved": "✅ Excel সেটআপ সেভ হয়েছে: <code>{excel_stat}</code>",
        "excel_invalid": "❌ ভুল ফরম্যাট! উদাহরণ: <code>ALL|A|B|C|D</code> অথবা <code>1|A|B|-|C</code>",
        "downloading": "⏳ ফাইল ডাউনলোড ও প্রসেস হচ্ছে...",
        "processing": "⏳ প্রসেসিং শুরু হচ্ছে...",
        "no_accounts": "❌ কোনো ভ্যালিড অ্যাকাউন্ট বা কুকি পাওয়া যায়নি!",
        "checking_progress": (
            "⚡ <b>{workers} ওয়ার্কার দিয়ে চেকিং চলছে... [{done}/{total}]</b>\n\n"
            "🟢 100% Live Cookies: <b>{live}</b> টি\n"
            "🔴 Dead: <b>{dead}</b> টি\n"
            "🟠 Checkpoint: <b>{cp}</b> টি"
        ),
        "check_report": (
            "🎯 <b>{workers}-ওয়ার্কার চেকিং সম্পূর্ণ!</b>\n"
            "📅 তারিখ: <b>{date}</b> | ⏰ সময়: <b>{time}</b>\n\n"
            "📦 মোট চেক করা হয়েছে: <b>{total} টি</b>\n\n"
            "🟢 <b>100% Live Cookies: {live} টি</b>\n"
            "🔴 <b>Dead: {dead} টি</b>\n"
            "🟠 <b>Checkpoint: {cp} টি</b>\n\n"
            "📁 নিচে তারিখ, সময় ও সংখ্যা সহ <b>Excel (.xlsx) ফাইলগুলো</b> দেওয়া হলো:"
        ),
        "cap_live": "🟢 100% Live Cookies: {n} টি | 📅 {date} | ⏰ {time}",
        "cap_dead": "🔴 Dead: {n} টি | 📅 {date} | ⏰ {time}",
        "cap_cp": "🟠 Checkpoint: {n} টি | 📅 {date} | ⏰ {time}",
        "lzt_caption": (
            "🎉 <b>LZT JSON Cookies জিপ রেডি!</b>\n\n"
            "📦 মোট অ্যাকাউন্ট: <b>{total} টি</b>\n"
            "📁 ফরম্যাট: <b>Official JSON Cookie (.json)</b>\n"
            "🔤 সাজানো: <b>A থেকে Z ক্রমানুসারে</b>"
        ),
        "lzt_combos_cap": "📋 <b>সম্পূর্ণ A-Z টেক্সট ফাইল</b>\n(2FA থাকলে <code>user:pass:2FA</code> যুক্ত আছে)",
        "error_prefix": "❌ এরর: {err}",
    },
}

EXTRA_LANG_OVERRIDES = {
    "hi": {"lang_saved": "✅ भाषा सेव हुई: <b>{lang}</b>", "btn_check": "⚡ कुकी चेक (100x)", "btn_lzt": "📦 LZT JSON ज़िप", "btn_only": "🍪 केवल कुकी", "btn_proxy": "🌐 प्रॉक्सी सेटिंग्स", "btn_excel": "📊 Excel कॉलम", "btn_lang": "🗣️ भाषा", "btn_admin": "👑 Admin पैनल"},
    "ur": {"lang_saved": "✅ زبان محفوظ ہوگئی: <b>{lang}</b>", "btn_check": "⚡ کوکیز چیک (100x)", "btn_lzt": "📦 LZT JSON زپ", "btn_only": "🍪 صرف کوکیز", "btn_proxy": "🌐 پراکسی سیٹنگز", "btn_excel": "📊 Excel کالم", "btn_lang": "🗣️ زبان", "btn_admin": "👑 Admin پینل"},
    "ru": {"lang_saved": "✅ Язык сохранён: <b>{lang}</b>", "btn_check": "⚡ Чекер (100x)", "btn_lzt": "📦 LZT JSON архив", "btn_only": "🍪 Только куки", "btn_proxy": "🌐 Прокси", "btn_excel": "📊 Колонки Excel", "btn_lang": "🗣️ Язык", "btn_admin": "👑 Админ панель"},
    "ar": {"lang_saved": "✅ تم حفظ اللغة: <b>{lang}</b>", "btn_check": "⚡ فحص الكوكيز (100x)", "btn_lzt": "📦 ملف LZT JSON", "btn_only": "🍪 كوكيز فقط", "btn_proxy": "🌐 إعدادات البروكسي", "btn_excel": "📊 أعمدة Excel", "btn_lang": "🗣️ اللغة", "btn_admin": "👑 لوحة الأدمن"},
    "es": {"lang_saved": "✅ Idioma guardado: <b>{lang}</b>", "btn_check": "⚡ Verificar (100x)", "btn_lzt": "📦 Zip LZT JSON", "btn_only": "🍪 Solo Cookies", "btn_proxy": "🌐 Proxy", "btn_excel": "📊 Columnas Excel", "btn_lang": "🗣️ Idioma", "btn_admin": "👑 Panel Admin"},
    "pt": {"lang_saved": "✅ Idioma salvo: <b>{lang}</b>", "btn_check": "⚡ Checar (100x)", "btn_lzt": "📦 Zip LZT JSON", "btn_only": "🍪 Apenas Cookies", "btn_proxy": "🌐 Proxy", "btn_excel": "📊 Colunas Excel", "btn_lang": "🗣️ Idioma", "btn_admin": "👑 Painel Admin"},
    "id": {"lang_saved": "✅ Bahasa disimpan: <b>{lang}</b>", "btn_check": "⚡ Cek Cookie (100x)", "btn_lzt": "📦 Zip LZT JSON", "btn_only": "🍪 Hanya Cookie", "btn_proxy": "🌐 Proxy", "btn_excel": "📊 Kolom Excel", "btn_lang": "🗣️ Bahasa", "btn_admin": "👑 Panel Admin"},
    "tr": {"lang_saved": "✅ Dil kaydedildi: <b>{lang}</b>", "btn_check": "⚡ Kontrol (100x)", "btn_lzt": "📦 LZT JSON Zip", "btn_only": "🍪 Sadece Çerez", "btn_proxy": "🌐 Proxy", "btn_excel": "📊 Excel Sütunları", "btn_lang": "🗣️ Dil", "btn_admin": "👑 Admin Paneli"},
    "fr": {"lang_saved": "✅ Langue enregistrée : <b>{lang}</b>", "btn_check": "⚡ Vérifier (100x)", "btn_lzt": "📦 Zip LZT JSON", "btn_only": "🍪 Cookies Uniquement", "btn_proxy": "🌐 Proxy", "btn_excel": "📊 Colonnes Excel", "btn_lang": "🗣️ Langue", "btn_admin": "👑 Panneau Admin"},
    "zh": {"lang_saved": "✅ 语言已保存：<b>{lang}</b>", "btn_check": "⚡ 检测 (100x)", "btn_lzt": "📦 LZT JSON 压缩包", "btn_only": "🍪 仅 Cookie", "btn_proxy": "🌐 代理设置", "btn_excel": "📊 Excel 列设置", "btn_lang": "🗣️ 语言", "btn_admin": "👑 管理面板"},
}

for _code, _ovr in EXTRA_LANG_OVERRIDES.items():
    merged = dict(TEXTS["en"])
    merged.update(_ovr)
    TEXTS[_code] = merged


def get_lang(chat_id):
    return bot1_config.get("user_languages", {}).get(str(chat_id), "en")


def t(chat_id, key, **kwargs):
    lang = get_lang(chat_id)
    lang_dict = TEXTS.get(lang, TEXTS["en"])
    text = lang_dict.get(key, TEXTS["en"].get(key, key))
    return text.format(**kwargs) if kwargs else text


def is_proxy_active():
    return bool(bot1_config.get("proxy_enabled", False) and bot1_config.get("proxy", "").strip())


def get_excel_cfg(chat_id):
    cfg = bot1_config.get("excel_settings", {}).get(str(chat_id))
    if not cfg:
        return {"sheet": "ALL", "u": "A", "p": "B", "2fa": "C", "c": "D"}
    return cfg


def format_excel_cfg(cfg):
    return f"Sheet:{cfg.get('sheet','ALL')} | U:{cfg.get('u','A')} P:{cfg.get('p','B')} 2FA:{cfg.get('2fa','C')} C:{cfg.get('c','D')}"


def build_lang_keyboard():
    markup = InlineKeyboardMarkup(row_width=3)
    buttons = [InlineKeyboardButton(label, callback_data=f"set_lang:{code}") for code, label in LANGUAGES.items()]
    markup.add(*buttons)
    return markup


def get_reply_keyboard(chat_id):
    kb = ReplyKeyboardMarkup(resize_keyboard=True, row_width=2)
    kb.add(KeyboardButton(t(chat_id, "btn_check")), KeyboardButton(t(chat_id, "btn_lzt")))
    kb.add(KeyboardButton(t(chat_id, "btn_only")), KeyboardButton(t(chat_id, "btn_excel")))
    if is_admin(chat_id):
        kb.add(KeyboardButton(t(chat_id, "btn_proxy")), KeyboardButton(t(chat_id, "btn_admin")))
        kb.add(KeyboardButton(t(chat_id, "btn_lang")))
    else:
        kb.add(KeyboardButton(t(chat_id, "btn_lang")))
    return kb


def get_inline_keyboard(chat_id):
    markup = InlineKeyboardMarkup(row_width=2)
    markup.add(
        InlineKeyboardButton(t(chat_id, "btn_check"), callback_data="menu:check"),
        InlineKeyboardButton(t(chat_id, "btn_lzt"), callback_data="menu:lzt"),
        InlineKeyboardButton(t(chat_id, "btn_only"), callback_data="menu:only"),
        InlineKeyboardButton(t(chat_id, "btn_excel"), callback_data="menu:excel"),
    )
    if is_admin(chat_id):
        markup.add(
            InlineKeyboardButton(t(chat_id, "btn_proxy"), callback_data="menu:proxy"),
            InlineKeyboardButton(t(chat_id, "btn_admin"), callback_data="menu:admin"),
        )
    markup.add(InlineKeyboardButton(t(chat_id, "btn_lang"), callback_data="menu:lang"))
    return markup


BUTTON_ACTION_MAP = {}
for _ld in TEXTS.values():
    BUTTON_ACTION_MAP[_ld["btn_check"]] = "check"
    BUTTON_ACTION_MAP[_ld["btn_lzt"]] = "lzt"
    BUTTON_ACTION_MAP[_ld["btn_only"]] = "only"
    BUTTON_ACTION_MAP[_ld["btn_proxy"]] = "proxy"
    BUTTON_ACTION_MAP[_ld["btn_excel"]] = "excel"
    BUTTON_ACTION_MAP[_ld["btn_lang"]] = "lang"
    BUTTON_ACTION_MAP[_ld["btn_admin"]] = "admin"


# ============================================================
# নির্ভুল প্রক্সি ভ্যালিডেশন ও রোটেশন (ভুল প্রক্সি ধরবেই)
# ============================================================


def build_proxy_dict(raw_proxy, style="exact"):
    base_proxy = (raw_proxy or "").strip()
    if not base_proxy:
        return None

    if base_proxy.startswith(("http://", "https://", "socks5://", "socks5h://")):
        m = re.search(r":(\d+)(?:$|/)", base_proxy)
        if not m or not (1 <= int(m.group(1)) <= 65535):
            return None
        return {"http": base_proxy, "https": base_proxy}

    if "@" in base_proxy:
        creds, hostport = base_proxy.rsplit("@", 1)
        hp = hostport.split(":")
        if len(hp) != 2 or not hp[0].strip() or not hp[1].isdigit() or not (1 <= int(hp[1]) <= 65535):
            return None
        if ":" not in creds:
            return None
        url = f"http://{base_proxy}"
        return {"http": url, "https": url}

    parts = base_proxy.split(":")
    if len(parts) == 4:
        host, port, user, pwd = parts[0].strip(), parts[1].strip(), parts[2].strip(), parts[3].strip()
        if not host or "." not in host or not port.isdigit() or not (1 <= int(port) <= 65535) or not user or not pwd:
            return None
        rand_sess = "".join(random.choices(string.ascii_lowercase + string.digits, k=8))
        if style == "region_us":
            user_clean = re.sub(r"-session-[a-zA-Z0-9]+", "", user)
            if "-region-" not in user_clean:
                user_clean = f"{user_clean}-region-us"
            user = f"{user_clean}-session-{rand_sess}"
        elif "-session-" in user:
            user = re.sub(r"-session-[a-zA-Z0-9]+", f"-session-{rand_sess}", user)
        url = f"http://{user}:{pwd}@{host}:{port}"
        return {"http": url, "https": url}

    if len(parts) == 2:
        host, port = parts[0].strip(), parts[1].strip()
        if not host or "." not in host or not port.isdigit() or not (1 <= int(port) <= 65535):
            return None
        url = f"http://{host}:{port}"
        return {"http": url, "https": url}

    return None


def test_proxy_connection(raw_proxy):
    # ফরম্যাট ও রিয়েল কানেকশন টেস্ট (Instagram + IP চেক)
    styles_to_try = ["exact"]
    if len(raw_proxy.strip().split(":")) == 4 and "-region-" not in raw_proxy:
        styles_to_try.append("region_us")

    last_reason = "Invalid Proxy Format! Use IP:PORT:USER:PASS or IP:PORT"

    for style in styles_to_try:
        proxies = build_proxy_dict(raw_proxy, style=style)
        if not proxies:
            return False, "exact", last_reason

        try:
            # সরাসরি Instagram-এ কানেকশন টেস্ট (সবচেয়ে নির্ভরযোগ্য)
            res = requests.get(
                "https://www.instagram.com/robots.txt",
                proxies=proxies,
                timeout=10,
                verify=False,
            )
            if res.status_code in (200, 301, 302):
                exit_ip = "Connected (Instagram OK)"
                try:
                    ip_res = requests.get("https://api.ipify.org?format=json", proxies=proxies, timeout=5, verify=False)
                    if ip_res.status_code == 200:
                        exit_ip = ip_res.json().get("ip", exit_ip)
                except Exception:
                    pass
                return True, style, exit_ip
            last_reason = f"Instagram HTTP {res.status_code}"
        except requests.exceptions.ProxyError as e:
            err_s = str(e)
            if "407" in err_s or "Proxy Authentication" in err_s:
                last_reason = "Wrong Username or Password (407 Auth Failed)"
            else:
                last_reason = "Proxy Connection Failed / Dead Proxy"
        except requests.exceptions.ConnectTimeout:
            last_reason = "Proxy Timeout (Wrong IP/Port or Dead Proxy)"
        except requests.exceptions.ReadTimeout:
            last_reason = "Proxy Read Timeout (Too Slow / Dead)"
        except Exception as e:
            last_reason = str(e)[:50]

    return False, "exact", last_reason


def get_proxy_dict():
    if not bot1_config.get("proxy_enabled", False):
        return None
    raw = bot1_config.get("proxy", "").strip()
    if not raw:
        return None
    style = bot1_config.get("proxy_style", "exact")
    return build_proxy_dict(raw, style=style)


def get_worker_session():
    if not hasattr(thread_local, "session"):
        sess = requests.Session()
        adapter = HTTPAdapter(pool_connections=2, pool_maxsize=2, max_retries=1)
        sess.mount("https://", adapter)
        sess.mount("http://", adapter)
        thread_local.session = sess
    sess = thread_local.session
    sess.cookies.clear()
    sess.proxies.clear()
    return sess


# ============================================================
# এক্সেল স্টাইলার
# ============================================================


def style_sheet(ws, title, headers, rows, header_bg="1E3A8A"):
    ws.title = title
    ws.views.sheetView[0].showGridLines = True
    ws.append(headers)

    h_font = Font(name="Segoe UI", size=11, bold=True, color="FFFFFF")
    h_fill = PatternFill(start_color=header_bg, end_color=header_bg, fill_type="solid")

    for col in range(1, len(headers) + 1):
        cell = ws.cell(row=1, column=col)
        cell.font = h_font
        cell.fill = h_fill
        cell.alignment = Alignment(horizontal="center", vertical="center")
    ws.row_dimensions[1].height = 28

    for r_data in rows:
        ws.append([str(x) if x is not None else "" for x in r_data])

    for col in ws.columns:
        col_letter = col[0].column_letter
        ws.column_dimensions[col_letter].width = 22


# ============================================================
# পার্সার (Excel Sheet/Column Mapping + Only Cookies + JSON)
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
                f"{item['name']}={item['value']}"
                for item in data
                if isinstance(item, dict) and "name" in item and "value" in item
            ]
            if pairs:
                return "; ".join(pairs)
        elif isinstance(data, dict) and "sessionid" in data:
            return "; ".join(f"{k}={v}" for k, v in data.items())
    except Exception:
        pass
    return None


def extract_pure_cookies_and_credentials(raw_line, preset_u="", preset_p="", preset_2fa="", only_cookies_mode=False):
    line = " ".join(str(raw_line or "").strip().split())
    if not line:
        return None

    if line.startswith("[") or line.startswith("{"):
        converted = json_cookies_to_raw_string(line)
        if converted:
            line = converted

    u = preset_u.strip()
    p = preset_p.strip() or "pass"
    two_fa = re.sub(r"[^A-Za-z2-7]", "", preset_2fa.strip().upper())
    if not (14 <= len(two_fa) <= 64):
        two_fa = ""

    if not only_cookies_mode and not preset_u:
        if "||" in line:
            front, _ = line.split("||", 1)
            sep = ":" if ":" in front else ("|" if "|" in front else None)
            if sep:
                f_parts = front.split(sep)
                if len(f_parts) >= 1:
                    u = f_parts[0].strip()
                if len(f_parts) >= 2 and f_parts[1].strip():
                    p = f_parts[1].strip()
                if len(f_parts) >= 3:
                    cand_2fa = re.sub(r"[^A-Za-z2-7]", "", f_parts[2].strip().upper())
                    if 14 <= len(cand_2fa) <= 64:
                        two_fa = cand_2fa
        else:
            parts = line.split("|")
            if len(parts) >= 1 and not any(x in parts[0] for x in ["sessionid=", "android-", "instagram", "mid="]):
                u = parts[0].strip()
            if len(parts) >= 2 and parts[1].strip() and not any(x in parts[1] for x in ["sessionid=", "android-", "instagram", "mid="]):
                p = parts[1].strip()
            if len(parts) >= 3:
                cand_2fa = re.sub(r"[^A-Za-z2-7]", "", parts[2].strip().upper())
                if 14 <= len(cand_2fa) <= 64 and not any(x in parts[2].lower() for x in ["sessionid=", "android-", "instagram", "mid=", "authorization="]):
                    two_fa = cand_2fa

    raw_sessionid = ""
    sess_match = re.search(r'sessionid\s*=\s*"?([^"\s;|]+)"?', line)
    if not sess_match:
        b64_m = re.search(r"Bearer\s+IGT[|:]2[|:]([a-zA-Z0-9_\-=]+)", line)
        if b64_m:
            try:
                decoded = base64.b64decode(b64_m.group(1) + "==").decode("utf-8", errors="ignore")
                sess_in_b64 = re.search(r'"sessionid"\s*:\s*"([^"]+)"', decoded)
                if sess_in_b64:
                    raw_sessionid = sess_in_b64.group(1).strip()
            except Exception:
                pass
    else:
        raw_sessionid = sess_match.group(1).strip().strip('"').strip("'")

    if not raw_sessionid:
        bare_sess = re.match(r"^(\d+(?:%3A|:)[^\s;|]+)$", line)
        if bare_sess and (only_cookies_mode or preset_u):
            raw_sessionid = bare_sess.group(1)
        else:
            return None

    uid_m = re.search(r"(?:ds_user_id|IG-U-DS-USER-ID)=([^\s;|]+)", line, re.IGNORECASE)
    ds_user_id = (
        uid_m.group(1).strip()
        if uid_m
        else (re.match(r"^(\d+)", raw_sessionid).group(1) if re.match(r"^(\d+)", raw_sessionid) else "")
    )

    if not u or u == "user":
        u = f"user_{ds_user_id}" if ds_user_id else f"user_{random.randint(1000,9999)}"

    mid_m = re.search(r"(?:mid|X-MID)=([^\s;|]+)", line, re.IGNORECASE)
    mid = mid_m.group(1).strip() if mid_m else ""

    csrf_m = re.search(r"csrftoken=([^\s;|]+)", line)
    csrf = csrf_m.group(1).strip() if csrf_m else "".join(random.choices(string.ascii_letters + string.digits, k=32))

    did_m = re.search(r"ig_did=([^\s;|]+)", line)
    ig_did = did_m.group(1).strip() if did_m else "BC1D7414-6A88-404F-95B6-69E739395ED4"

    datr_m = re.search(r"datr=([^\s;|]+)", line)
    datr = datr_m.group(1).strip() if datr_m else "".join(random.choices(string.ascii_letters + string.digits + "_-", k=24))

    rur_m = re.search(r"(?:rur|IG-U-RUR)=([^\s;|]+)", line, re.IGNORECASE)
    rur = rur_m.group(1).strip().replace("\\054", "%2C").replace(",", "%2C").strip('"') if rur_m else ""

    cookie_parts = [
        f"sessionid={raw_sessionid}",
        f"ds_user_id={ds_user_id}",
        f"mid={mid}",
        f"ig_did={ig_did}",
        f"datr={datr}",
        f"csrftoken={csrf}",
    ]
    if rur:
        cookie_parts.append(f"rur={rur}")

    return {
        "username": u,
        "password": p,
        "two_fa": two_fa,
        "cookies": "; ".join(cookie_parts),
        "sessionid": raw_sessionid,
        "csrftoken": csrf,
        "ds_user_id": ds_user_id,
        "mid": mid,
        "ig_did": ig_did,
        "datr": datr,
        "rur": rur,
    }


def parse_input_file_or_text(raw_text, only_cookies_mode=False):
    accounts = []
    stripped = raw_text.strip()
    if not stripped:
        return accounts

    if stripped.startswith("["):
        converted = json_cookies_to_raw_string(stripped)
        if converted:
            acc = extract_pure_cookies_and_credentials(converted, only_cookies_mode=True)
            if acc:
                return [acc]

    for line in stripped.splitlines():
        line = line.strip()
        if not line:
            continue
        if "sessionid" in line or "Bearer IGT" in line or "mid=" in line or only_cookies_mode:
            acc = extract_pure_cookies_and_credentials(line, only_cookies_mode=only_cookies_mode)
            if acc:
                accounts.append(acc)
    return accounts


def parse_excel_accounts(file_path, chat_id, only_cookies_mode=False):
    accounts = []
    cfg = get_excel_cfg(chat_id)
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

        for sheet in sheets:
            for row in sheet.iter_rows(values_only=True):
                if not row:
                    continue
                cols = [str(c).strip() if c is not None else "" for c in row]
                if not any(cols):
                    continue

                def get_cell(i):
                    return cols[i] if (i is not None and 0 <= i < len(cols)) else ""

                val_u = get_cell(u_idx) if not only_cookies_mode else ""
                val_p = get_cell(p_idx) if not only_cookies_mode else ""
                val_2fa = get_cell(t_idx) if not only_cookies_mode else ""
                val_c = get_cell(c_idx)

                if val_u.lower() in ("username", "user", "account", "id") and (
                    "cookie" in val_c.lower() or "pass" in val_p.lower()
                ):
                    continue

                if val_c and (
                    "sessionid" in val_c
                    or "Bearer IGT" in val_c
                    or "mid=" in val_c
                    or val_c.startswith("[")
                    or only_cookies_mode
                ):
                    acc = extract_pure_cookies_and_credentials(
                        val_c,
                        preset_u=val_u,
                        preset_p=val_p,
                        preset_2fa=val_2fa,
                        only_cookies_mode=only_cookies_mode,
                    )
                    if acc:
                        accounts.append(acc)
                        continue

                non_empty = [c for c in cols if c]
                joined = "|".join(non_empty)
                if "sessionid=" in joined or "Bearer IGT" in joined or "mid=" in joined or only_cookies_mode:
                    acc = extract_pure_cookies_and_credentials(joined, only_cookies_mode=only_cookies_mode)
                    if acc:
                        accounts.append(acc)
        wb.close()
    except Exception as e:
        print(f"Excel parsing error: {e}")
    return accounts


# ============================================================
# LZT JSON জিপ (শুধু ZIP + TXT ফাইল)
# ============================================================


def parse_raw_cookies_to_json_list(cookie_str):
    cookie_list = []
    items = re.split(r";\s*", cookie_str.strip())
    for it in items:
        if "=" in it:
            k, v = it.split("=", 1)
            k_clean = k.strip()
            v_clean = v.strip().strip('"').strip("'")
            if k_clean:
                cookie_list.append(
                    {
                        "domain": ".instagram.com",
                        "name": k_clean,
                        "value": v_clean,
                        "path": "/",
                        "secure": True,
                        "httpOnly": k_clean.lower() in ["sessionid", "rur"],
                    }
                )
    return cookie_list


def process_lzt_json_zip(accounts, chat_id, status_msg_id):
    total = len(accounts)
    print(f"\n[📦 LZT জিপ প্রসেসিং শুরু]: {total} টি অ্যাকাউন্ট A-Z সাজানো হচ্ছে...")

    temp_dir = os.path.abspath(f"lzt_json_temp_{chat_id}_{int(time.time())}")
    zip_path = os.path.abspath(f"LZT_JSON_Cookies_A-Z_{chat_id}.zip")
    combos_txt_path = os.path.abspath(f"combos_A-Z_{chat_id}.txt")

    if os.path.exists(temp_dir):
        shutil.rmtree(temp_dir, ignore_errors=True)
    os.makedirs(temp_dir, exist_ok=True)

    try:
        accounts = sorted(accounts, key=lambda x: str(x.get("username", "")).lower())
        combos_plain = []
        used_names = set()

        for i, acc in enumerate(accounts, start=1):
            u = acc.get("username", f"user_{i}").strip()
            p = acc.get("password", "pass").strip()
            two_fa = acc.get("two_fa", "").strip()
            c = acc.get("cookies", "")

            combos_plain.append(f"{u}:{p}:{two_fa}" if two_fa else f"{u}:{p}")

            json_cookies = parse_raw_cookies_to_json_list(c)
            safe_u = re.sub(r'[\\/*?:"<>|]', "_", str(u)).strip() or f"user_{i}"
            safe_p = re.sub(r'[\\/*?:"<>|]', "_", str(p)).strip() or "pass"

            filename = f"{safe_u}----{safe_p}.json"
            if filename in used_names:
                filename = f"{safe_u}_{i}----{safe_p}.json"
            used_names.add(filename)

            with open(os.path.join(temp_dir, filename), "w", encoding="utf-8") as jf:
                json.dump(json_cookies, jf, indent=2)

        all_json_files = sorted(os.listdir(temp_dir))
        with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as zf:
            for file in all_json_files:
                zf.write(os.path.join(temp_dir, file), file)

        shutil.rmtree(temp_dir, ignore_errors=True)

        with open(combos_txt_path, "w", encoding="utf-8") as cf:
            cf.write("\n".join(combos_plain))

        with open(zip_path, "rb") as zf_send:
            tg_call(
                bot.send_document,
                chat_id,
                zf_send,
                caption=t(chat_id, "lzt_caption", total=total),
                parse_mode="HTML",
            )

        time.sleep(1.2)
        with open(combos_txt_path, "rb") as cf_send:
            tg_call(
                bot.send_document,
                chat_id,
                cf_send,
                caption=t(chat_id, "lzt_combos_cap"),
                parse_mode="HTML",
                reply_markup=get_inline_keyboard(chat_id),
            )

        if os.path.exists(zip_path):
            os.remove(zip_path)
        if os.path.exists(combos_txt_path):
            os.remove(combos_txt_path)

        try:
            bot.delete_message(chat_id, status_msg_id)
        except Exception:
            pass

        print("[✅ LZT জিপ ডেলিভারি সম্পন্ন!]\n")

    except Exception as e:
        shutil.rmtree(temp_dir, ignore_errors=True)
        tg_call(bot.send_message, chat_id, t(chat_id, "error_prefix", err=e))


# ============================================================
# ১০০টি প্যারালাল ওয়ার্কার দিয়ে টার্বো চেকার (Proxy সহ বা ছাড়া চলবে)
# ============================================================


def verify_cookie_status_reliable(acc_data):
    session = get_worker_session()
    proxies = get_proxy_dict()
    if proxies:
        session.proxies.update(proxies)

    session.cookies.set("sessionid", acc_data["sessionid"], domain=".instagram.com")
    if acc_data.get("ds_user_id"):
        session.cookies.set("ds_user_id", acc_data["ds_user_id"], domain=".instagram.com")
    if acc_data.get("csrftoken"):
        session.cookies.set("csrftoken", acc_data["csrftoken"], domain=".instagram.com")
    if acc_data.get("mid"):
        session.cookies.set("mid", acc_data["mid"], domain=".instagram.com")
    if acc_data.get("ig_did"):
        session.cookies.set("ig_did", acc_data["ig_did"], domain=".instagram.com")
    if acc_data.get("datr"):
        session.cookies.set("datr", acc_data["datr"], domain=".instagram.com")

    headers = {
        "User-Agent": random.choice(USER_AGENTS_POOL),
        "Accept": "application/json, text/plain, */*",
        "X-CSRFToken": acc_data.get("csrftoken", ""),
        "X-IG-App-ID": "936619743392459",
        "X-Requested-With": "XMLHttpRequest",
        "Referer": "https://www.instagram.com/accounts/edit/",
    }

    try:
        res = session.get(
            "https://www.instagram.com/api/v1/accounts/edit/web_form_data/",
            headers=headers,
            timeout=12,
            allow_redirects=False,
            verify=False,
        )
        res_text = res.text.lower()

        if res.status_code in [301, 302]:
            loc = res.headers.get("Location", "").lower()
            if "challenge" in loc or "checkpoint" in loc:
                return "CHECKPOINT", "Checkpoint"
            if "login" in loc:
                return "DEAD", "Dead"

        if "checkpoint_required" in res_text or "challenge_required" in res_text:
            return "CHECKPOINT", "Checkpoint"

        if "login_required" in res_text or "user_has_logged_out" in res_text or res.status_code in [401, 403]:
            return "DEAD", "Dead"

        if res.status_code == 200:
            try:
                data = res.json()
                if data.get("status") == "ok" and "form_data" in data:
                    real_u = data["form_data"].get("username", acc_data["username"])
                    return "LIVE", f"100% Live Cookies (@{real_u})"
            except Exception:
                pass
            return "LIVE", "100% Live Cookies"

        return "DEAD", "Dead"

    except Exception:
        return "DEAD", "Dead"


def process_cookie_checking_fast(accounts, chat_id, status_msg_id):
    total = len(accounts)
    workers = min(MAX_WORKERS, max(1, total))
    print(f"\n[⚡ {workers} Workers চালু]: {total} টি অ্যাকাউন্ট দ্রুত চেক হচ্ছে...")

    live_rows = []
    dead_rows = []
    checkpoint_rows = []
    checked_count = 0
    lock = threading.Lock()
    last_edit_time = 0.0

    def check_worker(acc):
        status, desc = verify_cookie_status_reliable(acc)
        return acc, status, desc

    with ThreadPoolExecutor(max_workers=workers) as executor:
        futures = [executor.submit(check_worker, acc) for acc in accounts]
        for future in as_completed(futures):
            acc, status, desc = future.result()
            now_time = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
            u = acc.get("username", "user")
            p = acc.get("password", "pass")
            tf = acc.get("two_fa", "")
            c = acc.get("cookies", "")

            row = [u, p, tf, c, desc, now_time]

            with lock:
                checked_count += 1
                if status == "LIVE":
                    live_rows.append(row)
                elif status == "CHECKPOINT":
                    checkpoint_rows.append(row)
                else:
                    dead_rows.append(row)

                if checked_count % 50 == 0 or checked_count == total:
                    print(
                        f"  [⚡ {workers} Workers]: {checked_count}/{total} | "
                        f"🟢 100% Live Cookies: {len(live_rows)} | 🔴 Dead: {len(dead_rows)} | 🟠 Checkpoint: {len(checkpoint_rows)}"
                    )

                curr_time = time.time()
                if (curr_time - last_edit_time >= 5.0) or (checked_count == total):
                    last_edit_time = curr_time
                    tg_call(
                        bot.edit_message_text,
                        t(
                            chat_id,
                            "checking_progress",
                            workers=workers,
                            done=checked_count,
                            total=total,
                            live=len(live_rows),
                            dead=len(dead_rows),
                            cp=len(checkpoint_rows),
                        ),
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

        file_live = f"100%_Live_Cookies_{len(live_rows)}_{date_str}_{time_file}.xlsx"
        file_dead = f"Dead_{len(dead_rows)}_{date_str}_{time_file}.xlsx"
        file_cp = f"Checkpoint_{len(checkpoint_rows)}_{date_str}_{time_file}.xlsx"

        h_cols = ["Username", "Password", "2FA Key", "Clean Cookies", "Status / Details", "Checked At"]

        wb1 = Workbook()
        style_sheet(wb1.active, "100%_Live_Cookies", h_cols, live_rows, header_bg="065F46")
        wb1.save(file_live)

        wb2 = Workbook()
        style_sheet(wb2.active, "Dead", h_cols, dead_rows, header_bg="991B1B")
        wb2.save(file_dead)

        wb3 = Workbook()
        style_sheet(wb3.active, "Checkpoint", h_cols, checkpoint_rows, header_bg="C2410C")
        wb3.save(file_cp)

        tg_call(
            bot.send_message,
            chat_id,
            t(
                chat_id,
                "check_report",
                workers=workers,
                date=date_str,
                time=time_disp,
                total=total,
                live=len(live_rows),
                dead=len(dead_rows),
                cp=len(checkpoint_rows),
            ),
            parse_mode="HTML",
            reply_markup=get_inline_keyboard(chat_id),
        )

        time.sleep(1.2)
        with open(file_live, "rb") as f1:
            tg_call(
                bot.send_document,
                chat_id,
                f1,
                caption=t(chat_id, "cap_live", n=len(live_rows), date=date_str, time=time_disp),
            )

        if len(dead_rows) > 0:
            time.sleep(1.2)
            with open(file_dead, "rb") as f2:
                tg_call(
                    bot.send_document,
                    chat_id,
                    f2,
                    caption=t(chat_id, "cap_dead", n=len(dead_rows), date=date_str, time=time_disp),
                )

        if len(checkpoint_rows) > 0:
            time.sleep(1.2)
            with open(file_cp, "rb") as f3:
                tg_call(
                    bot.send_document,
                    chat_id,
                    f3,
                    caption=t(chat_id, "cap_cp", n=len(checkpoint_rows), date=date_str, time=time_disp),
                )

        for fp in (file_live, file_dead, file_cp):
            if os.path.exists(fp):
                os.remove(fp)

        try:
            bot.delete_message(chat_id, status_msg_id)
        except Exception:
            pass
        print(f"[✅ সম্পূর্ণ {total}টি চেকিং সম্পন্ন!]\n")

    except Exception as err:
        tg_call(bot.send_message, chat_id, t(chat_id, "error_prefix", err=err))


# ============================================================
# মেনু, প্রক্সি ও অ্যাডমিন প্যানেল হ্যান্ডলার
# ============================================================


def send_main_menu(chat_id, show_all_langs=False):
    p_stat = t(chat_id, "proxy_on") if is_proxy_active() else t(chat_id, "proxy_off")
    lang_code = get_lang(chat_id)
    lang_name = LANGUAGES.get(lang_code, "🇺🇸 English")
    excel_stat = format_excel_cfg(get_excel_cfg(chat_id))

    text = t(
        chat_id,
        "welcome",
        workers=MAX_WORKERS,
        proxy_stat=p_stat,
        excel_stat=excel_stat,
        lang_name=lang_name,
        uid=chat_id,
    )
    tg_call(bot.send_message, chat_id, text, parse_mode="HTML", reply_markup=get_reply_keyboard(chat_id))
    tg_call(bot.send_message, chat_id, "✨", reply_markup=get_inline_keyboard(chat_id))
    if show_all_langs:
        tg_call(
            bot.send_message,
            chat_id,
            t(chat_id, "choose_lang"),
            parse_mode="HTML",
            reply_markup=build_lang_keyboard(),
        )


def send_proxy_menu(chat_id):
    if not is_admin(chat_id):
        tg_call(bot.send_message, chat_id, t(chat_id, "admin_only_action"), parse_mode="HTML")
        return

    saved = bot1_config.get("proxy", "").strip()
    status = t(chat_id, "proxy_on") if is_proxy_active() else t(chat_id, "proxy_off")
    saved_disp = html.escape(saved) if saved else t(chat_id, "proxy_none")

    markup = InlineKeyboardMarkup(row_width=2)
    markup.add(InlineKeyboardButton(t(chat_id, "px_btn_set"), callback_data="px:set"))
    if is_proxy_active():
        markup.add(
            InlineKeyboardButton(t(chat_id, "px_btn_off"), callback_data="px:off"),
            InlineKeyboardButton(t(chat_id, "px_btn_del"), callback_data="px:del"),
        )
    else:
        markup.add(
            InlineKeyboardButton(t(chat_id, "px_btn_on"), callback_data="px:on"),
            InlineKeyboardButton(t(chat_id, "px_btn_del"), callback_data="px:del"),
        )

    tg_call(
        bot.send_message,
        chat_id,
        t(chat_id, "proxy_menu", status=status, saved=saved_disp),
        parse_mode="HTML",
        reply_markup=markup,
    )


def send_admin_panel(chat_id):
    if not is_admin(chat_id):
        tg_call(bot.send_message, chat_id, t(chat_id, "admin_only_action"), parse_mode="HTML")
        return

    pub = bot1_config.get("public_mode", False)
    mode_txt = "🌍 Public (Everyone)" if pub else "🔒 Private (Admin + Approved Only)"
    toggle_btn_txt = "🔒 Switch to Private" if pub else "🌍 Switch to Public"

    allowed = bot1_config.get("allowed_users", [])
    known = bot1_config.get("known_users", [])
    p_stat = "🟢 ON" if is_proxy_active() else "🔴 OFF"

    text = (
        f"👑 <b>Admin Control Panel</b>\n\n"
        f"🆔 <b>Admin ID:</b> <code>{bot1_config.get('admin_id')}</code>\n"
        f"🔐 <b>Bot Access:</b> {mode_txt}\n"
        f"👥 <b>Approved Users:</b> <b>{len(allowed)}</b>\n"
        f"📊 <b>Total Bot Users:</b> <b>{len(known)}</b>\n"
        f"⚡ <b>Workers:</b> <b>{MAX_WORKERS}</b>\n"
        f"🌐 <b>Proxy:</b> {p_stat}"
    )

    markup = InlineKeyboardMarkup(row_width=2)
    markup.add(InlineKeyboardButton(toggle_btn_txt, callback_data="adm:toggle_public"))
    markup.add(
        InlineKeyboardButton("➕ Add User ID", callback_data="adm:add_user"),
        InlineKeyboardButton("➖ Remove User ID", callback_data="adm:rem_user"),
    )
    markup.add(
        InlineKeyboardButton("📋 Approved List", callback_data="adm:list_users"),
        InlineKeyboardButton("📢 Broadcast", callback_data="adm:broadcast"),
    )
    tg_call(bot.send_message, chat_id, text, parse_mode="HTML", reply_markup=markup)


def send_excel_menu(chat_id):
    cfg = get_excel_cfg(chat_id)
    markup = InlineKeyboardMarkup(row_width=1)
    markup.add(
        InlineKeyboardButton(t(chat_id, "excel_preset_1"), callback_data="xl_preset:ALL|A|B|C|D"),
        InlineKeyboardButton(t(chat_id, "excel_preset_2"), callback_data="xl_preset:ALL|A|B|-|C"),
        InlineKeyboardButton(t(chat_id, "excel_preset_3"), callback_data="xl_preset:ALL|-|-|-|A"),
        InlineKeyboardButton(t(chat_id, "excel_custom_btn"), callback_data="xl_custom"),
    )
    tg_call(
        bot.send_message,
        chat_id,
        t(chat_id, "excel_menu", excel_stat=format_excel_cfg(cfg)),
        parse_mode="HTML",
        reply_markup=markup,
    )


def trigger_action(chat_id, action):
    if action == "check":
        user_state[chat_id] = "WAITING_CHECK"
        p_stat = t(chat_id, "proxy_on") if is_proxy_active() else t(chat_id, "proxy_off")
        tg_call(
            bot.send_message,
            chat_id,
            t(chat_id, "prompt_check", workers=MAX_WORKERS, proxy_stat=p_stat, excel_stat=format_excel_cfg(get_excel_cfg(chat_id))),
            parse_mode="HTML",
            reply_markup=get_reply_keyboard(chat_id),
        )
    elif action == "lzt":
        user_state[chat_id] = "WAITING_LZT"
        tg_call(bot.send_message, chat_id, t(chat_id, "prompt_lzt"), parse_mode="HTML", reply_markup=get_reply_keyboard(chat_id))
    elif action == "only":
        user_state[chat_id] = "WAITING_ONLY_COOKIES"
        tg_call(bot.send_message, chat_id, t(chat_id, "prompt_only"), parse_mode="HTML", reply_markup=get_reply_keyboard(chat_id))
    elif action == "proxy":
        send_proxy_menu(chat_id)
    elif action == "excel":
        send_excel_menu(chat_id)
    elif action == "lang":
        tg_call(bot.send_message, chat_id, t(chat_id, "choose_lang"), parse_mode="HTML", reply_markup=build_lang_keyboard())
    elif action == "admin":
        send_admin_panel(chat_id)


def send_only_cookies_choice(chat_id, accounts):
    pending_only_cookies[chat_id] = accounts
    markup = InlineKeyboardMarkup(row_width=1)
    markup.add(
        InlineKeyboardButton(t(chat_id, "only_act_check"), callback_data="only_action:check"),
        InlineKeyboardButton(t(chat_id, "only_act_lzt"), callback_data="only_action:lzt"),
    )
    tg_call(
        bot.send_message,
        chat_id,
        t(chat_id, "only_choose_action", count=len(accounts)),
        parse_mode="HTML",
        reply_markup=markup,
    )


@bot.message_handler(commands=["start"])
def handle_start(message):
    chat_id = message.chat.id
    track_user(chat_id)

    # প্রথমবার স্টার্ট দেওয়া ইউজারকে অটোমেটিক Admin হিসেবে সেভ করবে
    if bot1_config.get("admin_id") is None:
        bot1_config["admin_id"] = chat_id
        save_cfg(bot1_config)

    if not is_authorized(chat_id):
        tg_call(bot.reply_to, message, t(chat_id, "access_denied", uid=chat_id), parse_mode="HTML")
        return

    if str(chat_id) not in bot1_config.get("user_languages", {}):
        bot1_config.setdefault("user_languages", {})[str(chat_id)] = "en"
        save_cfg(bot1_config)

    send_main_menu(chat_id, show_all_langs=True)


@bot.callback_query_handler(func=lambda call: True)
def handle_callbacks(call):
    chat_id = call.message.chat.id
    data = call.data or ""

    if not is_authorized(chat_id):
        try:
            bot.answer_callback_query(call.id, "Access Denied!", show_alert=True)
        except Exception:
            pass
        return

    if data.startswith("set_lang:"):
        lang_code = data.split(":", 1)[1]
        if lang_code in LANGUAGES:
            bot1_config.setdefault("user_languages", {})[str(chat_id)] = lang_code
            save_cfg(bot1_config)
            try:
                bot.answer_callback_query(call.id, LANGUAGES[lang_code])
            except Exception:
                pass
            tg_call(
                bot.edit_message_text,
                t(chat_id, "lang_saved", lang=LANGUAGES[lang_code]),
                chat_id,
                call.message.message_id,
                parse_mode="HTML",
            )
            send_main_menu(chat_id, show_all_langs=False)
        return

    if data.startswith("menu:"):
        try:
            bot.answer_callback_query(call.id)
        except Exception:
            pass
        trigger_action(chat_id, data.split(":", 1)[1])
        return

    if data.startswith("px:"):
        if not is_admin(chat_id):
            bot.answer_callback_query(call.id, "Admin Only!", show_alert=True)
            return
        px_act = data.split(":", 1)[1]
        try:
            bot.answer_callback_query(call.id)
        except Exception:
            pass
        if px_act == "set":
            user_state[chat_id] = "WAITING_PROXY"
            tg_call(bot.send_message, chat_id, t(chat_id, "prompt_proxy"), parse_mode="HTML")
        elif px_act == "on":
            if bot1_config.get("proxy", "").strip():
                wait_msg = tg_call(bot.send_message, chat_id, t(chat_id, "proxy_testing"))
                ok, style, info = test_proxy_connection(bot1_config["proxy"])
                if ok:
                    bot1_config["proxy_enabled"] = True
                    bot1_config["proxy_style"] = style
                    save_cfg(bot1_config)
                    tg_call(bot.edit_message_text, t(chat_id, "proxy_toggled_on") + f"\n🌍 <code>{html.escape(str(info))}</code>", chat_id, wait_msg.message_id, parse_mode="HTML")
                else:
                    tg_call(bot.edit_message_text, t(chat_id, "proxy_wrong", reason=html.escape(str(info))), chat_id, wait_msg.message_id, parse_mode="HTML")
            else:
                tg_call(bot.send_message, chat_id, t(chat_id, "proxy_no_saved"), parse_mode="HTML")
            send_proxy_menu(chat_id)
        elif px_act == "off":
            bot1_config["proxy_enabled"] = False
            save_cfg(bot1_config)
            tg_call(bot.send_message, chat_id, t(chat_id, "proxy_toggled_off"), parse_mode="HTML")
            send_proxy_menu(chat_id)
        elif px_act == "del":
            bot1_config["proxy"] = ""
            bot1_config["proxy_enabled"] = False
            save_cfg(bot1_config)
            tg_call(bot.send_message, chat_id, t(chat_id, "proxy_deleted"), parse_mode="HTML")
            send_proxy_menu(chat_id)
        return

    if data.startswith("adm:"):
        if not is_admin(chat_id):
            bot.answer_callback_query(call.id, "Admin Only!", show_alert=True)
            return
        act = data.split(":", 1)[1]
        try:
            bot.answer_callback_query(call.id)
        except Exception:
            pass
        if act == "toggle_public":
            bot1_config["public_mode"] = not bot1_config.get("public_mode", False)
            save_cfg(bot1_config)
            send_admin_panel(chat_id)
        elif act == "add_user":
            user_state[chat_id] = "WAITING_ADD_USER"
            tg_call(bot.send_message, chat_id, "➕ Send the numeric Telegram User ID to approve:")
        elif act == "rem_user":
            user_state[chat_id] = "WAITING_REM_USER"
            tg_call(bot.send_message, chat_id, "➖ Send the numeric Telegram User ID to remove:")
        elif act == "list_users":
            allowed = bot1_config.get("allowed_users", [])
            lst = "\n".join([f"• <code>{u}</code>" for u in allowed]) if allowed else "No approved users yet."
            tg_call(bot.send_message, chat_id, f"📋 <b>Approved Users:</b>\n{lst}", parse_mode="HTML")
        elif act == "broadcast":
            user_state[chat_id] = "WAITING_BROADCAST"
            tg_call(bot.send_message, chat_id, "📢 Send the message you want to broadcast to all bot users:")
        return

    if data.startswith("xl_preset:"):
        parts = data.split(":", 1)[1].split("|")
        if len(parts) == 5:
            new_cfg = {"sheet": parts[0], "u": parts[1], "p": parts[2], "2fa": parts[3], "c": parts[4]}
            bot1_config.setdefault("excel_settings", {})[str(chat_id)] = new_cfg
            save_cfg(bot1_config)
            try:
                bot.answer_callback_query(call.id, "Saved!")
            except Exception:
                pass
            tg_call(
                bot.edit_message_text,
                t(chat_id, "excel_saved", excel_stat=format_excel_cfg(new_cfg)),
                chat_id,
                call.message.message_id,
                parse_mode="HTML",
            )
        return

    if data == "xl_custom":
        try:
            bot.answer_callback_query(call.id)
        except Exception:
            pass
        user_state[chat_id] = "WAITING_EXCEL_CUSTOM"
        tg_call(bot.send_message, chat_id, t(chat_id, "excel_custom_prompt"), parse_mode="HTML")
        return

    if data.startswith("only_action:"):
        action = data.split(":", 1)[1]
        accounts = pending_only_cookies.pop(chat_id, None)
        try:
            bot.answer_callback_query(call.id)
        except Exception:
            pass
        if not accounts:
            tg_call(bot.send_message, chat_id, t(chat_id, "only_expired"))
            return
        status_msg = tg_call(bot.send_message, chat_id, t(chat_id, "processing"))
        if action == "check":
            threading.Thread(target=process_cookie_checking_fast, args=(accounts, chat_id, status_msg.message_id), daemon=True).start()
        else:
            threading.Thread(target=process_lzt_json_zip, args=(accounts, chat_id, status_msg.message_id), daemon=True).start()


@bot.message_handler(content_types=["document"])
def handle_incoming_documents(message):
    chat_id = message.chat.id
    if not is_authorized(chat_id):
        tg_call(bot.reply_to, message, t(chat_id, "access_denied", uid=chat_id), parse_mode="HTML")
        return

    mode = user_state.get(chat_id, "WAITING_LZT")
    user_state.pop(chat_id, None)
    only_mode = mode == "WAITING_ONLY_COOKIES"

    msg = tg_call(bot.reply_to, message, t(chat_id, "downloading"))
    try:
        file_name = (message.document.file_name or "").lower()
        file_info = bot.get_file(message.document.file_id)
        downloaded = bot.download_file(file_info.file_path)

        accounts = []
        if file_name.endswith(".xlsx"):
            temp_xlsx = f"temp_{chat_id}_{int(time.time())}.xlsx"
            with open(temp_xlsx, "wb") as f:
                f.write(downloaded)
            accounts = parse_excel_accounts(temp_xlsx, chat_id, only_cookies_mode=only_mode)
            if os.path.exists(temp_xlsx):
                os.remove(temp_xlsx)
        else:
            raw_text = downloaded.decode("utf-8", errors="ignore")
            accounts = parse_input_file_or_text(raw_text, only_cookies_mode=only_mode)

        if not accounts:
            tg_call(bot.edit_message_text, t(chat_id, "no_accounts"), chat_id, msg.message_id)
            return

        if only_mode:
            try:
                bot.delete_message(chat_id, msg.message_id)
            except Exception:
                pass
            send_only_cookies_choice(chat_id, accounts)
        elif mode == "WAITING_CHECK":
            threading.Thread(target=process_cookie_checking_fast, args=(accounts, chat_id, msg.message_id), daemon=True).start()
        else:
            threading.Thread(target=process_lzt_json_zip, args=(accounts, chat_id, msg.message_id), daemon=True).start()

    except Exception as err:
        tg_call(bot.send_message, chat_id, t(chat_id, "error_prefix", err=err))


@bot.message_handler(content_types=["text"])
def handle_incoming_text(message):
    chat_id = message.chat.id
    track_user(chat_id)
    raw = (message.text or "").strip()
    if raw.startswith("/"):
        return

    if not is_authorized(chat_id):
        tg_call(bot.reply_to, message, t(chat_id, "access_denied", uid=chat_id), parse_mode="HTML")
        return

    if raw in BUTTON_ACTION_MAP:
        trigger_action(chat_id, BUTTON_ACTION_MAP[raw])
        return

    mode = user_state.get(chat_id, "WAITING_LZT")
    user_state.pop(chat_id, None)

    if mode == "WAITING_ADD_USER" and is_admin(chat_id):
        if raw.lstrip("-").isdigit():
            uid = int(raw)
            allowed = bot1_config.setdefault("allowed_users", [])
            if uid not in allowed:
                allowed.append(uid)
                save_cfg(bot1_config)
            tg_call(bot.reply_to, message, f"✅ User <code>{uid}</code> approved!", parse_mode="HTML")
        else:
            tg_call(bot.reply_to, message, "❌ Invalid numeric User ID!")
        return

    if mode == "WAITING_REM_USER" and is_admin(chat_id):
        if raw.lstrip("-").isdigit():
            uid = int(raw)
            allowed = bot1_config.setdefault("allowed_users", [])
            if uid in allowed:
                allowed.remove(uid)
                save_cfg(bot1_config)
                tg_call(bot.reply_to, message, f"🗑️ User <code>{uid}</code> removed!", parse_mode="HTML")
            else:
                tg_call(bot.reply_to, message, "⚠️ User ID not found in approved list.")
        else:
            tg_call(bot.reply_to, message, "❌ Invalid numeric User ID!")
        return

    if mode == "WAITING_BROADCAST" and is_admin(chat_id):
        sent_ok = 0
        for uid in bot1_config.get("known_users", []):
            try:
                bot.send_message(uid, f"📢 <b>Announcement:</b>\n\n{html.escape(raw)}", parse_mode="HTML")
                sent_ok += 1
                time.sleep(0.1)
            except Exception:
                pass
        tg_call(bot.reply_to, message, f"✅ Broadcast sent to <b>{sent_ok}</b> users!", parse_mode="HTML")
        return

    if mode == "WAITING_EXCEL_CUSTOM":
        parts = [p.strip().upper() for p in raw.split("|")]
        if len(parts) == 5 and parts[4]:
            new_cfg = {
                "sheet": "ALL" if parts[0] == "ALL" else parts[0],
                "u": parts[1],
                "p": parts[2],
                "2fa": parts[3],
                "c": parts[4],
            }
            bot1_config.setdefault("excel_settings", {})[str(chat_id)] = new_cfg
            save_cfg(bot1_config)
            tg_call(bot.reply_to, message, t(chat_id, "excel_saved", excel_stat=format_excel_cfg(new_cfg)), parse_mode="HTML")
        else:
            user_state[chat_id] = "WAITING_EXCEL_CUSTOM"
            tg_call(bot.reply_to, message, t(chat_id, "excel_invalid"), parse_mode="HTML")
        return

    if mode == "WAITING_PROXY" and is_admin(chat_id):
        if raw.lower() == "off":
            bot1_config["proxy_enabled"] = False
            save_cfg(bot1_config)
            tg_call(bot.reply_to, message, t(chat_id, "proxy_toggled_off"), parse_mode="HTML", reply_markup=get_reply_keyboard(chat_id))
            send_proxy_menu(chat_id)
        else:
            wait_msg = tg_call(bot.reply_to, message, t(chat_id, "proxy_testing"))
            ok, style, info = test_proxy_connection(raw)
            if ok:
                bot1_config["proxy"] = raw
                bot1_config["proxy_enabled"] = True
                bot1_config["proxy_style"] = style
                save_cfg(bot1_config)
                tg_call(
                    bot.edit_message_text,
                    t(chat_id, "proxy_saved", ip=html.escape(str(info)), proxy=html.escape(raw)),
                    chat_id,
                    wait_msg.message_id,
                    parse_mode="HTML",
                )
                send_proxy_menu(chat_id)
            else:
                user_state[chat_id] = "WAITING_PROXY"
                tg_call(
                    bot.edit_message_text,
                    t(chat_id, "proxy_wrong", reason=html.escape(str(info))),
                    chat_id,
                    wait_msg.message_id,
                    parse_mode="HTML",
                )
        return

    only_mode = mode == "WAITING_ONLY_COOKIES"
    accounts = parse_input_file_or_text(raw, only_cookies_mode=only_mode)
    if not accounts:
        tg_call(bot.reply_to, message, t(chat_id, "no_accounts"))
        return

    if only_mode:
        send_only_cookies_choice(chat_id, accounts)
        return

    msg = tg_call(bot.reply_to, message, t(chat_id, "processing"))
    if mode == "WAITING_CHECK":
        threading.Thread(target=process_cookie_checking_fast, args=(accounts, chat_id, msg.message_id), daemon=True).start()
    else:
        threading.Thread(target=process_lzt_json_zip, args=(accounts, chat_id, msg.message_id), daemon=True).start()


if __name__ == "__main__":
    print(f"🤖 {MAX_WORKERS}-Workers Turbo Bot চালু হয়েছে...")
    bot.infinity_polling(skip_pending=True)