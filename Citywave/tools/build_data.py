#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Independent catalog builder for Citywave.

Fetches healthy radio stations directly from the public Radio Browser API
(https://www.radio-browser.info/) and compiles them into Citywave's compact
mmap-friendly asset bundle:
  - index.json   (summary metadata, countries, genres, languages, regions)
  - cities.json  (per-country city/region groupings)
  - catalog.bin  (fixed 16-byte little-endian records per station)
  - strings.bin  (UTF-8 null-terminated name\\0url\\0id\\0 pool)
"""
import argparse
import datetime
import gzip
import json
import math
import os
import struct
import sys
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from collections import Counter, defaultdict

API_MIRRORS = [
    "https://de1.api.radio-browser.info",
    "https://fr1.api.radio-browser.info",
    "https://at1.api.radio-browser.info",
    "https://nl1.api.radio-browser.info",
]
USER_AGENT = "Citywave-CatalogBuilder/2.0 (+https://github.com/momopub/Citywave)"

REGIONS = [
    ("eu", "欧洲"),
    ("am", "美洲"),
    ("as", "亚洲"),
    ("af", "非洲"),
    ("oc", "大洋洲"),
    ("na", "未标注"),
]
REGION_INDEX = {k: i for i, (k, _) in enumerate(REGIONS)}

HOT_COUNTRIES = ["CN", "US", "DE", "FR", "GB", "JP"]

# (Chinese name, English name, continent region key)
COUNTRY_INFO = {
    "CN": ("中国", "China", "as"),
    "US": ("美国", "United States", "am"),
    "GB": ("英国", "United Kingdom", "eu"),
    "DE": ("德国", "Germany", "eu"),
    "FR": ("法国", "France", "eu"),
    "JP": ("日本", "Japan", "as"),
    "KR": ("韩国", "South Korea", "as"),
    "CA": ("加拿大", "Canada", "am"),
    "AU": ("澳大利亚", "Australia", "oc"),
    "NZ": ("新西兰", "New Zealand", "oc"),
    "IT": ("意大利", "Italy", "eu"),
    "ES": ("西班牙", "Spain", "eu"),
    "NL": ("荷兰", "Netherlands", "eu"),
    "BE": ("比利时", "Belgium", "eu"),
    "CH": ("瑞士", "Switzerland", "eu"),
    "AT": ("奥地利", "Austria", "eu"),
    "SE": ("瑞典", "Sweden", "eu"),
    "NO": ("挪威", "Norway", "eu"),
    "DK": ("丹麦", "Denmark", "eu"),
    "FI": ("芬兰", "Finland", "eu"),
    "PL": ("波兰", "Poland", "eu"),
    "CZ": ("捷克", "Czechia", "eu"),
    "SK": ("斯洛伐克", "Slovakia", "eu"),
    "HU": ("匈牙利", "Hungary", "eu"),
    "RO": ("罗马尼亚", "Romania", "eu"),
    "BG": ("保加利亚", "Bulgaria", "eu"),
    "GR": ("希腊", "Greece", "eu"),
    "PT": ("葡萄牙", "Portugal", "eu"),
    "IE": ("爱尔兰", "Ireland", "eu"),
    "RU": ("俄罗斯", "Russia", "eu"),
    "UA": ("乌克兰", "Ukraine", "eu"),
    "BY": ("白俄罗斯", "Belarus", "eu"),
    "RS": ("塞尔维亚", "Serbia", "eu"),
    "HR": ("克罗地亚", "Croatia", "eu"),
    "SI": ("斯洛文尼亚", "Slovenia", "eu"),
    "BA": ("波黑", "Bosnia and Herzegovina", "eu"),
    "MK": ("北马其顿", "North Macedonia", "eu"),
    "AL": ("阿尔巴尼亚", "Albania", "eu"),
    "ME": ("黑山", "Montenegro", "eu"),
    "LT": ("立陶宛", "Lithuania", "eu"),
    "LV": ("拉脱维亚", "Latvia", "eu"),
    "EE": ("爱沙尼亚", "Estonia", "eu"),
    "IS": ("冰岛", "Iceland", "eu"),
    "LU": ("卢森堡", "Luxembourg", "eu"),
    "MT": ("马耳他", "Malta", "eu"),
    "CY": ("塞浦路斯", "Cyprus", "eu"),
    "MD": ("摩尔多瓦", "Moldova", "eu"),
    "AD": ("安道尔", "Andorra", "eu"),
    "MC": ("摩纳哥", "Monaco", "eu"),
    "LI": ("列支敦士登", "Liechtenstein", "eu"),
    "SM": ("圣马力诺", "San Marino", "eu"),
    "VA": ("梵蒂冈", "Vatican City", "eu"),
    "BR": ("巴西", "Brazil", "am"),
    "MX": ("墨西哥", "Mexico", "am"),
    "AR": ("阿根廷", "Argentina", "am"),
    "CO": ("哥伦比亚", "Colombia", "am"),
    "CL": ("智利", "Chile", "am"),
    "PE": ("秘鲁", "Peru", "am"),
    "VE": ("委内瑞拉", "Venezuela", "am"),
    "EC": ("厄瓜多尔", "Ecuador", "am"),
    "UY": ("乌拉圭", "Uruguay", "am"),
    "PY": ("巴拉圭", "Paraguay", "am"),
    "BO": ("玻利维亚", "Bolivia", "am"),
    "CR": ("哥斯达黎加", "Costa Rica", "am"),
    "PA": ("巴拿马", "Panama", "am"),
    "GT": ("危地马拉", "Guatemala", "am"),
    "HN": ("洪都拉斯", "Honduras", "am"),
    "SV": ("萨尔瓦多", "El Salvador", "am"),
    "NI": ("尼加拉瓜", "Nicaragua", "am"),
    "CU": ("古巴", "Cuba", "am"),
    "DO": ("多米尼加", "Dominican Republic", "am"),
    "PR": ("波多黎各", "Puerto Rico", "am"),
    "JM": ("牙买加", "Jamaica", "am"),
    "HT": ("海地", "Haiti", "am"),
    "TT": ("特立尼达", "Trinidad and Tobago", "am"),
    "BS": ("巴哈马", "Bahamas", "am"),
    "BB": ("巴巴多斯", "Barbados", "am"),
    "BZ": ("伯利兹", "Belize", "am"),
    "GY": ("圭亚那", "Guyana", "am"),
    "SR": ("苏里南", "Suriname", "am"),
    "TW": ("中国台湾", "Taiwan", "as"),
    "HK": ("中国香港", "Hong Kong", "as"),
    "MO": ("中国澳门", "Macau", "as"),
    "SG": ("新加坡", "Singapore", "as"),
    "MY": ("马来西亚", "Malaysia", "as"),
    "TH": ("泰国", "Thailand", "as"),
    "VN": ("越南", "Vietnam", "as"),
    "ID": ("印度尼西亚", "Indonesia", "as"),
    "PH": ("菲律宾", "Philippines", "as"),
    "IN": ("印度", "India", "as"),
    "PK": ("巴基斯坦", "Pakistan", "as"),
    "BD": ("孟加拉国", "Bangladesh", "as"),
    "LK": ("斯里兰卡", "Sri Lanka", "as"),
    "NP": ("尼泊尔", "Nepal", "as"),
    "MM": ("缅甸", "Myanmar", "as"),
    "KH": ("柬埔寨", "Cambodia", "as"),
    "LA": ("老挝", "Laos", "as"),
    "MN": ("蒙古", "Mongolia", "as"),
    "KZ": ("哈萨克斯坦", "Kazakhstan", "as"),
    "UZ": ("乌兹别克斯坦", "Uzbekistan", "as"),
    "KG": ("吉尔吉斯斯坦", "Kyrgyzstan", "as"),
    "TJ": ("塔吉克斯坦", "Tajikistan", "as"),
    "TM": ("土库曼斯坦", "Turkmenistan", "as"),
    "AF": ("阿富汗", "Afghanistan", "as"),
    "IR": ("伊朗", "Iran", "as"),
    "IQ": ("伊拉克", "Iraq", "as"),
    "TR": ("土耳其", "Turkey", "as"),
    "SA": ("沙特阿拉伯", "Saudi Arabia", "as"),
    "AE": ("阿联酋", "United Arab Emirates", "as"),
    "QA": ("卡塔尔", "Qatar", "as"),
    "KW": ("科威特", "Kuwait", "as"),
    "BH": ("巴林", "Bahrain", "as"),
    "OM": ("阿曼", "Oman", "as"),
    "YE": ("也门", "Yemen", "as"),
    "IL": ("以色列", "Israel", "as"),
    "PS": ("巴勒斯坦", "Palestine", "as"),
    "JO": ("约旦", "Jordan", "as"),
    "LB": ("黎巴嫩", "Lebanon", "as"),
    "SY": ("叙利亚", "Syria", "as"),
    "GE": ("格鲁吉亚", "Georgia", "as"),
    "AM": ("亚美尼亚", "Armenia", "as"),
    "AZ": ("阿塞拜疆", "Azerbaijan", "as"),
    "BN": ("文莱", "Brunei", "as"),
    "MV": ("马尔代夫", "Maldives", "as"),
    "BT": ("不丹", "Bhutan", "as"),
    "TL": ("东帝汶", "Timor-Leste", "as"),
    "ZA": ("南非", "South Africa", "af"),
    "EG": ("埃及", "Egypt", "af"),
    "MA": ("摩洛哥", "Morocco", "af"),
    "DZ": ("阿尔及利亚", "Algeria", "af"),
    "TN": ("突尼斯", "Tunisia", "af"),
    "LY": ("利比亚", "Libya", "af"),
    "NG": ("尼日利亚", "Nigeria", "af"),
    "KE": ("肯尼亚", "Kenya", "af"),
    "GH": ("加纳", "Ghana", "af"),
    "ET": ("埃塞俄比亚", "Ethiopia", "af"),
    "TZ": ("坦桑尼亚", "Tanzania", "af"),
    "UG": ("乌干达", "Uganda", "af"),
    "SN": ("塞内加尔", "Senegal", "af"),
    "CI": ("科特迪瓦", "Ivory Coast", "af"),
    "CM": ("喀麦隆", "Cameroon", "af"),
    "AO": ("安哥拉", "Angola", "af"),
    "MZ": ("莫桑比克", "Mozambique", "af"),
    "ZW": ("津巴布韦", "Zimbabwe", "af"),
    "ZM": ("赞比亚", "Zambia", "af"),
    "BW": ("博茨瓦纳", "Botswana", "af"),
    "NA": ("纳米比亚", "Namibia", "af"),
    "MU": ("毛里求斯", "Mauritius", "af"),
    "MG": ("马达加斯加", "Madagascar", "af"),
    "SD": ("苏丹", "Sudan", "af"),
    "RW": ("卢旺达", "Rwanda", "af"),
    "CD": ("刚果(金)", "DR Congo", "af"),
    "CG": ("刚果(布)", "Republic of the Congo", "af"),
    "ML": ("马里", "Mali", "af"),
    "BF": ("布基纳法索", "Burkina Faso", "af"),
    "NE": ("尼日尔", "Niger", "af"),
    "TG": ("多哥", "Togo", "af"),
    "BJ": ("贝宁", "Benin", "af"),
    "GA": ("加蓬", "Gabon", "af"),
    "SO": ("索马里", "Somalia", "af"),
    "FJ": ("斐济", "Fiji", "oc"),
    "PG": ("巴布亚新几内亚", "Papua New Guinea", "oc"),
    "NC": ("新喀里多尼亚", "New Caledonia", "oc"),
    "PF": ("法属波利尼西亚", "French Polynesia", "oc"),
    "GU": ("关岛", "Guam", "oc"),
    "WS": ("萨摩亚", "Samoa", "oc"),
    "TO": ("汤加", "Tonga", "oc"),
    "VU": ("瓦努阿图", "Vanuatu", "oc"),
    "SB": ("所罗门群岛", "Solomon Islands", "oc"),
}

# Genre taxonomy (zh, en, keywords matched against Radio Browser tags)
GENRE_RULES = [
    ("流行", "Pop", ("pop", "top 40", "top40", "hits", "chart", "adult contemporary", "dance pop", "k-pop", "kpop", "j-pop", "c-pop", "mandopop", "cantopop")),
    ("摇滚", "Rock", ("rock", "metal", "punk", "indie", "alternative", "grunge", "hard rock", "classic rock")),
    ("电子", "Electronic", ("electronic", "electro", "house", "techno", "trance", "edm", "dubstep", "drum and bass", "dnb", "ambient", "chillout", "chill", "lofi", "lo-fi", "synthwave", "dance", "club")),
    ("爵士蓝调", "Jazz & Blues", ("jazz", "blues", "soul", "funk", "swing", "bossa", "smooth jazz", "r&b", "rnb")),
    ("古典", "Classical", ("classical", "classic", "symphony", "opera", "baroque", "piano", "orchestra", "chamber")),
    ("新闻谈话", "News & Talk", ("news", "talk", "information", "public radio", "sports", "sport", "politics", "podcast", "business", "weather", "traffic")),
    ("嘻哈", "Hip-hop", ("hip hop", "hip-hop", "hiphop", "rap", "trap", "urban")),
    ("乡村民谣", "Country & Folk", ("country", "folk", "bluegrass", "americana", "acoustic", "singer-songwriter")),
    ("地方与世界", "Local & World", ("world", "latin", "salsa", "reggae", "reggaeton", "afrobeat", "bollywood", "celtic", "flamenco", "tango", "traditional", "schlager", "chanson", "regional", "folkloric", "desi", "arabic")),
    ("宗教", "Religious", ("christian", "gospel", "catholic", "islamic", "quran", "religious", "religion", "worship", "bible", "church", "spiritual")),
    ("综合", "Mixed", ()),
]

LANG_ZH = {
    "english": ("英语", "English"),
    "chinese": ("中文", "Chinese"),
    "mandarin": ("中文", "Chinese"),
    "cantonese": ("粤语", "Cantonese"),
    "spanish": ("西班牙语", "Spanish"),
    "french": ("法语", "French"),
    "german": ("德语", "German"),
    "italian": ("意大利语", "Italian"),
    "portuguese": ("葡萄牙语", "Portuguese"),
    "russian": ("俄语", "Russian"),
    "japanese": ("日语", "Japanese"),
    "korean": ("韩语", "Korean"),
    "arabic": ("阿拉伯语", "Arabic"),
    "hindi": ("印地语", "Hindi"),
    "dutch": ("荷兰语", "Dutch"),
    "polish": ("波兰语", "Polish"),
    "turkish": ("土耳其语", "Turkish"),
    "greek": ("希腊语", "Greek"),
    "swedish": ("瑞典语", "Swedish"),
    "norwegian": ("挪威语", "Norwegian"),
    "danish": ("丹麦语", "Danish"),
    "finnish": ("芬兰语", "Finnish"),
    "czech": ("捷克语", "Czech"),
    "slovak": ("斯洛伐克语", "Slovak"),
    "hungarian": ("匈牙利语", "Hungarian"),
    "romanian": ("罗马尼亚语", "Romanian"),
    "bulgarian": ("保加利亚语", "Bulgarian"),
    "ukrainian": ("乌克兰语", "Ukrainian"),
    "serbian": ("塞尔维亚语", "Serbian"),
    "croatian": ("克罗地亚语", "Croatian"),
    "indonesian": ("印尼语", "Indonesian"),
    "malay": ("马来语", "Malay"),
    "thai": ("泰语", "Thai"),
    "vietnamese": ("越南语", "Vietnamese"),
    "persian": ("波斯语", "Persian"),
    "hebrew": ("希伯来语", "Hebrew"),
    "catalan": ("加泰罗尼亚语", "Catalan"),
    "tagalog": ("他加禄语", "Tagalog"),
    "filipino": ("菲律宾语", "Filipino"),
    "tamil": ("泰米尔语", "Tamil"),
    "bengali": ("孟加拉语", "Bengali"),
    "urdu": ("乌尔都语", "Urdu"),
    "swahili": ("斯瓦希里语", "Swahili"),
    "afrikaans": ("南非荷兰语", "Afrikaans"),
    "icelandic": ("冰岛语", "Icelandic"),
    "lithuanian": ("立陶宛语", "Lithuanian"),
    "latvian": ("拉脱维亚语", "Latvian"),
    "estonian": ("爱沙尼亚语", "Estonian"),
    "slovenian": ("斯洛文尼亚语", "Slovenian"),
    "albanian": ("阿尔巴尼亚语", "Albanian"),
    "macedonian": ("马其顿语", "Macedonian"),
    "georgian": ("格鲁吉亚语", "Georgian"),
    "armenian": ("亚美尼亚语", "Armenian"),
    "kazakh": ("哈萨克语", "Kazakh"),
    "azerbaijani": ("阿塞拜疆语", "Azerbaijani"),
    "belarusian": ("白俄罗斯语", "Belarusian"),
    "irish": ("爱尔兰语", "Irish"),
    "welsh": ("威尔士语", "Welsh"),
    "basque": ("巴斯克语", "Basque"),
    "galician": ("加利西亚语", "Galician"),
    "bosnian": ("波斯尼亚语", "Bosnian"),
    "nepali": ("尼泊尔语", "Nepali"),
    "punjabi": ("旁遮普语", "Punjabi"),
    "telugu": ("泰卢固语", "Telugu"),
    "marathi": ("马拉地语", "Marathi"),
    "malayalam": ("马拉雅拉姆语", "Malayalam"),
    "kannada": ("卡纳达语", "Kannada"),
    "gujarati": ("古吉拉特语", "Gujarati"),
    "sinhala": ("僧伽罗语", "Sinhala"),
    "burmese": ("缅甸语", "Burmese"),
    "khmer": ("高棉语", "Khmer"),
    "mongolian": ("蒙古语", "Mongolian"),
    "amharic": ("阿姆哈拉语", "Amharic"),
    "somali": ("索马里语", "Somali"),
    "kurdish": ("库尔德语", "Kurdish"),
    "maltese": ("马耳他语", "Maltese"),
    "luxembourgish": ("卢森堡语", "Luxembourgish"),
}

CITY_ZH = {
    "beijing": "北京", "shanghai": "上海", "guangzhou": "广州", "shenzhen": "深圳",
    "chengdu": "成都", "hangzhou": "杭州", "nanjing": "南京", "wuhan": "武汉",
    "xian": "西安", "chongqing": "重庆", "tianjin": "天津", "suzhou": "苏州",
    "qingdao": "青岛", "dalian": "大连", "shenyang": "沈阳", "changsha": "长沙",
    "zhengzhou": "郑州", "jinan": "济南", "fuzhou": "福州", "xiamen": "厦门",
    "kunming": "昆明", "hefei": "合肥", "nanchang": "南昌", "guiyang": "贵阳",
    "nanning": "南宁", "haikou": "海口", "harbin": "哈尔滨", "urumqi": "乌鲁木齐",
    "hong kong": "香港", "macau": "澳门", "taipei": "台北", "kaohsiung": "高雄",
    "taichung": "台中", "tainan": "台南",
    "tokyo": "东京", "osaka": "大阪", "kyoto": "京都", "nagoya": "名古屋",
    "sapporo": "札幌", "fukuoka": "福冈", "yokohama": "横滨", "okinawa": "冲绳",
    "seoul": "首尔", "busan": "釜山", "incheon": "仁川", "singapore": "新加坡",
    "bangkok": "曼谷", "kuala lumpur": "吉隆坡", "jakarta": "雅加达", "manila": "马尼拉",
    "hanoi": "河内", "ho chi minh": "胡志明市", "mumbai": "孟买", "delhi": "德里",
    "new delhi": "新德里", "bengaluru": "班加罗尔", "dubai": "迪拜", "istanbul": "伊斯坦布尔",
    "london": "伦敦", "manchester": "曼彻斯特", "birmingham": "伯明翰", "edinburgh": "爱丁堡",
    "paris": "巴黎", "lyon": "里昂", "marseille": "马赛", "toulouse": "图卢兹",
    "berlin": "柏林", "munich": "慕尼黑", "hamburg": "汉堡", "frankfurt": "法兰克福",
    "cologne": "科隆", "stuttgart": "斯图加特", "amsterdam": "阿姆斯特丹", "rotterdam": "鹿特丹",
    "brussels": "布鲁塞尔", "zurich": "苏黎世", "geneva": "日内瓦", "vienna": "维也纳",
    "madrid": "马德里", "barcelona": "巴塞罗那", "valencia": "瓦伦西亚", "seville": "塞维利亚",
    "rome": "罗马", "milan": "米兰", "naples": "那不勒斯", "turin": "都灵",
    "lisbon": "里斯本", "porto": "波尔图", "dublin": "都柏林", "athens": "雅典",
    "stockholm": "斯德哥尔摩", "oslo": "奥斯陆", "copenhagen": "哥本哈根", "helsinki": "赫尔辛基",
    "warsaw": "华沙", "krakow": "克拉科夫", "prague": "布拉格", "budapest": "布达佩斯",
    "bucharest": "布加勒斯特", "moscow": "莫斯科", "saint petersburg": "圣彼得堡", "kyiv": "基辅",
    "new york": "纽约", "los angeles": "洛杉矶", "chicago": "芝加哥", "houston": "休斯顿",
    "miami": "迈阿密", "san francisco": "旧金山", "seattle": "西雅图", "boston": "波士顿",
    "washington": "华盛顿", "atlanta": "亚特兰大", "dallas": "达拉斯", "denver": "丹佛",
    "austin": "奥斯汀", "las vegas": "拉斯维加斯", "california": "加利福尼亚", "texas": "得克萨斯",
    "florida": "佛罗里达", "toronto": "多伦多", "montreal": "蒙特利尔", "vancouver": "温哥华",
    "ottawa": "渥太华", "calgary": "卡尔加里", "mexico city": "墨西哥城",
    "sao paulo": "圣保罗", "rio de janeiro": "里约热内卢", "buenos aires": "布宜诺斯艾利斯",
    "bogota": "波哥大", "santiago": "圣地亚哥", "lima": "利马",
    "sydney": "悉尼", "melbourne": "墨尔本", "brisbane": "布里斯班", "perth": "珀斯",
    "auckland": "奥克兰", "wellington": "惠灵顿",
    "cairo": "开罗", "johannesburg": "约翰内斯堡", "cape town": "开普敦", "nairobi": "内罗毕",
    "lagos": "拉各斯", "casablanca": "卡萨布兰卡",
}


def normalize_key(text: str) -> str:
    s = unicodedata.normalize("NFKD", text or "")
    s = "".join(ch for ch in s if unicodedata.category(ch) != "Mn")
    s = s.lower().replace("&", " and ")
    s = "".join(ch if (ch.isalnum() or ch.isspace()) else " " for ch in s)
    return " ".join(s.split())


def clean_state(raw: str):
    s = (raw or "").strip()
    if "(" in s:
        s = s.split("(")[0].strip()
    if "," in s:
        s = s.split(",")[0].strip()
    if len(s) > 48:
        s = s[:48].strip()
    key = normalize_key(s)
    return key, s


def classify_genre(tags_raw: str) -> int:
    tags = f" {(tags_raw or '').lower()} "
    if not tags.strip():
        return len(GENRE_RULES) - 1
    for idx, (_zh, _en, keywords) in enumerate(GENRE_RULES[:-1]):
        for kw in keywords:
            if kw in tags:
                return idx
    return len(GENRE_RULES) - 1


def classify_lang(lang_raw: str) -> tuple:
    raw = (lang_raw or "").strip().lower()
    if not raw:
        return ("未标注", "Unlabeled")
    for part in raw.replace(";", ",").split(","):
        token = part.strip()
        if not token:
            continue
        if token in LANG_ZH:
            return LANG_ZH[token]
    first = raw.replace(";", ",").split(",")[0].strip()
    if not first or len(first) > 24:
        return ("未标注", "Unlabeled")
    title = first.title()
    return (title, title)


def compute_pop(votes: int, clicks: int) -> int:
    score = max(0, votes) + max(0, clicks) * 2
    if score <= 0:
        return 0
    return min(9, int(math.log10(score + 1) * 1.8))


def fetch_stations(limit: int, mirror: str = "") -> list:
    mirrors = [mirror.rstrip("/")] if mirror else API_MIRRORS
    params = urllib.parse.urlencode({
        "hidebroken": "true",
        "lastcheckok": "1",
        "order": "votes",
        "reverse": "true",
        "limit": str(limit),
    })
    last_err = None
    for base in mirrors:
        url = f"{base}/json/stations/search?{params}"
        req = urllib.request.Request(
            url,
            headers={
                "User-Agent": USER_AGENT,
                "Accept": "application/json",
                "Accept-Encoding": "gzip",
            },
        )
        try:
            print(f"Fetching {url} ...", flush=True)
            with urllib.request.urlopen(req, timeout=60) as resp:
                raw = resp.read()
                if resp.headers.get("Content-Encoding", "").lower() == "gzip":
                    raw = gzip.decompress(raw)
                data = json.loads(raw.decode("utf-8"))
                if isinstance(data, list) and data:
                    print(f"Fetched {len(data)} raw stations from {base}", flush=True)
                    return data
        except Exception as exc:
            last_err = exc
            print(f"Mirror {base} failed: {exc}", file=sys.stderr)
    raise SystemExit(f"Failed to fetch stations from Radio Browser: {last_err}")


def main():
    ap = argparse.ArgumentParser(description="Build Citywave catalog directly from Radio Browser API.")
    ap.add_argument("--out", default="app/src/main/assets/data", help="Output assets/data directory")
    ap.add_argument("--limit", type=int, default=35000, help="Maximum stations to fetch from Radio Browser")
    ap.add_argument("--https-only", action="store_true", default=True, help="Keep only HTTPS streams (default: true)")
    ap.add_argument("--allow-http", action="store_true", help="Include HTTP streams in addition to HTTPS")
    ap.add_argument("--mirror", default="", help="Optional specific Radio Browser API base URL")
    ap.add_argument("--raw-json", default="", help="Optional local Radio Browser JSON file to read instead of fetching")
    ap.add_argument("--save-raw", default="", help="Optional path to save fetched raw JSON for local debugging")
    args = ap.parse_args()

    https_only = not args.allow_http

    if args.raw_json:
        with open(args.raw_json, "r", encoding="utf-8") as f:
            raw_list = json.load(f)
    else:
        raw_list = fetch_stations(args.limit, args.mirror)
        if args.save_raw:
            with open(args.save_raw, "w", encoding="utf-8") as f:
                json.dump(raw_list, f, ensure_ascii=False)

    # 1. Clean & deduplicate stations independently
    seen_urls = set()
    stations = []
    for item in raw_list:
        if item.get("lastcheckok") != 1:
            continue
        url = (item.get("url_resolved") or item.get("url") or "").strip()
        if not url:
            continue
        low_url = url.lower()
        if https_only:
            if not low_url.startswith("https://"):
                continue
            if item.get("ssl_error"):
                continue
        else:
            if not (low_url.startswith("https://") or low_url.startswith("http://")):
                continue

        name = " ".join((item.get("name") or "").split())
        if not name:
            continue
        cc = (item.get("countrycode") or "").strip().upper()
        if len(cc) != 2 or not cc.isalpha():
            continue

        norm_url = low_url.rstrip("/")
        if norm_url in seen_urls:
            continue
        seen_urls.add(norm_url)

        uid = (item.get("stationuuid") or "").strip()
        if not uid:
            continue

        bitrate = int(item.get("bitrate") or 0)
        bitrate = max(0, min(65535, bitrate))
        is_hls = bool(item.get("hls")) or (".m3u8" in low_url)
        votes = int(item.get("votes") or 0)
        clicks = int(item.get("clickcount") or 0)
        pop = compute_pop(votes, clicks)
        # Bit 0 = HLS; Bit 3 (8) = verified HTTPS with no SSL error (Tier-1 random pool)
        flags = (1 if is_hls else 0) | (8 if low_url.startswith("https://") and not item.get("ssl_error") else 0)

        state_key, state_disp = clean_state(item.get("state") or "")
        prec = 0 if state_key else 3

        stations.append({
            "id": uid,
            "name": name,
            "url": url,
            "cc": cc,
            "country_en": (item.get("country") or cc).strip(),
            "genre": classify_genre(item.get("tags") or ""),
            "lang_pair": classify_lang(item.get("language") or ""),
            "bitrate": bitrate,
            "flags": flags,
            "is_hls": is_hls,
            "pop": pop,
            "prec": prec,
            "state_key": state_key,
            "state_disp": state_disp,
            "votes": votes,
        })

    if not stations:
        raise SystemExit("No valid stations after filtering.")

    # Sort deterministically by popularity, bitrate, name
    stations.sort(key=lambda s: (-s["pop"], -s["votes"], -s["bitrate"], s["name"].lower(), s["id"]))

    # 2. Build country table
    cc_counts = Counter(s["cc"] for s in stations)
    cc_en_fallback = {}
    for s in stations:
        cc_en_fallback.setdefault(s["cc"], s["country_en"])

    countries = []
    for cc, cnt in cc_counts.most_common():
        if cc in COUNTRY_INFO:
            zh, en, reg = COUNTRY_INFO[cc]
        else:
            en = cc_en_fallback.get(cc, cc)
            zh = en
            reg = "na"
        countries.append((cc, zh, en, reg, cnt))
    cc_to_idx = {cc: i for i, (cc, _, _, _, _) in enumerate(countries)}
    cc_to_reg = {cc: REGION_INDEX[reg] for cc, _, _, reg, _ in countries}

    # 3. Build language table (top 95 named languages + Unlabeled)
    lang_counts = Counter(s["lang_pair"] for s in stations)
    unlabeled = ("未标注", "Unlabeled")
    top_langs = [unlabeled] + [
        lp for lp, _ in lang_counts.most_common(98) if lp != unlabeled
    ]
    lang_to_idx = {lp: i for i, lp in enumerate(top_langs)}

    # 4. Build city/region groupings per country
    city_groups = defaultdict(Counter)
    for s in stations:
        if s["state_key"]:
            city_groups[(s["cc"], s["state_key"])][s["state_disp"]] += 1

    cities_by_country = {}
    city_index = {}
    for (cc, key), counter in city_groups.items():
        best_disp = counter.most_common(1)[0][0]
        total = sum(counter.values())
        zh = CITY_ZH.get(key, "")
        kind = "city" if key in CITY_ZH else "region"
        cities_by_country.setdefault(cc, []).append({
            "key": key,
            "raw": best_disp,
            "zh": zh,
            "n": total,
            "kind": kind,
        })

    for cc, arr in cities_by_country.items():
        arr.sort(key=lambda x: (-x["n"], x["raw"]))
        city_index[cc] = {x["key"]: i for i, x in enumerate(arr)}

    other_idx = {}
    for cc, _, _, _, _ in countries:
        empty_n = sum(1 for s in stations if s["cc"] == cc and not s["state_key"])
        arr = cities_by_country.setdefault(cc, [])
        if empty_n or not arr:
            arr.append({
                "key": "",
                "raw": "其他与全国",
                "zh": "其他与全国",
                "n": empty_n,
                "kind": "none",
            })
        other_idx[cc] = len(arr) - 1

    # 5. Write catalog.bin and strings.bin
    out_dir = args.out
    os.makedirs(out_dir, exist_ok=True)
    catalog = bytearray()
    strings = bytearray()

    genre_n = Counter()
    lang_n = Counter()
    region_n = Counter()
    hls_total = 0

    for s in stations:
        ci = cc_to_idx[s["cc"]]
        gi = s["genre"]
        li = lang_to_idx.get(s["lang_pair"], 0)
        ri = cc_to_reg[s["cc"]]
        cidx = city_index[s["cc"]][s["state_key"]] if s["state_key"] else other_idx[s["cc"]]

        off = len(strings)
        for val in (s["name"], s["url"], s["id"]):
            strings += val.encode("utf-8") + b"\0"

        catalog += struct.pack(
            "<HBBBBBBHHI",
            ci,
            gi,
            li,
            ri,
            s["flags"] & 0xFF,
            s["pop"] & 0xFF,
            s["prec"] & 0xFF,
            s["bitrate"],
            cidx,
            off,
        )

        genre_n[gi] += 1
        lang_n[li] += 1
        region_n[ri] += 1
        if s["is_hls"]:
            hls_total += 1

    with open(os.path.join(out_dir, "catalog.bin"), "wb") as f:
        f.write(catalog)
    with open(os.path.join(out_dir, "strings.bin"), "wb") as f:
        f.write(strings)
    with open(os.path.join(out_dir, "cities.json"), "w", encoding="utf-8") as f:
        json.dump(
            {cc: cities_by_country[cc] for cc, _, _, _, _ in countries},
            f,
            ensure_ascii=False,
            separators=(",", ":"),
        )

    built_at = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    index = {
        "v": 2,
        "source": "radio-browser.info",
        "builtAt": built_at,
        "total": len(stations),
        "hls": hls_total,
        "countries": [
            {
                "cc": cc,
                "zh": zh,
                "en": en,
                "n": cnt,
                "cities": len(cities_by_country[cc]),
            }
            for cc, zh, en, _reg, cnt in countries
        ],
        "genres": [
            {"zh": zh, "en": en, "n": genre_n[i]}
            for i, (zh, en, _) in enumerate(GENRE_RULES)
        ],
        "langs": [
            {"zh": zh, "en": en, "n": lang_n[i]}
            for i, (zh, en) in enumerate(top_langs)
        ],
        "regions": [
            {"k": k, "zh": zh, "n": region_n[REGION_INDEX[k]]}
            for k, zh in REGIONS
        ],
        "hot": [cc for cc in HOT_COUNTRIES if cc in cc_to_idx],
    }
    with open(os.path.join(out_dir, "index.json"), "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, separators=(",", ":"))

    print(f"builtAt     {built_at}")
    print(f"stations    {len(stations)}")
    print(f"countries   {len(countries)}")
    print(f"hls         {hls_total}")
    print(f"cities      {sum(len(v) for v in cities_by_country.values())}")
    print(f"index.json  {os.path.getsize(os.path.join(out_dir, 'index.json')) / 1024:.1f} KB")
    print(f"cities.json {os.path.getsize(os.path.join(out_dir, 'cities.json')) / 1024:.1f} KB")
    print(f"catalog.bin {os.path.getsize(os.path.join(out_dir, 'catalog.bin')) / 1024:.1f} KB")
    print(f"strings.bin {os.path.getsize(os.path.join(out_dir, 'strings.bin')) / 1024 / 1024:.2f} MB")


if __name__ == "__main__":
    main()
