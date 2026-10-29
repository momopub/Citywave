#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Build the native app's data assets from the citywave snapshot.

Inputs : api_core_cn.json + api_rest.json (parallel arrays)
Outputs: assets/data/index.json, cities.json, catalog.bin, strings.bin

catalog.bin is a fixed 16-byte record per station, in snapshot order:
  u16 country, u8 genre, u8 lang, u8 region, u8 flags,
  u8 pop, u8 prec, u16 bitrate, u16 city, u32 stringOffset
strings.bin is name\\0url\\0id\\0 per station.
"""
import argparse
import json
import os
import struct
import sys
import unicodedata
from collections import Counter, defaultdict

REGIONS = [("eu", "欧洲"), ("am", "美洲"), ("as", "亚洲"),
           ("af", "非洲"), ("oc", "大洋洲"), ("na", "未标注")]
REGION_INDEX = {k: i for i, (k, _) in enumerate(REGIONS)}
TZ_REGION = {"Europe": "eu", "America": "am", "Asia": "as",
             "Africa": "af", "Australia": "oc", "Pacific": "oc"}

HOT = ["CN", "US", "DE", "FR", "GB", "JP"]

# 国家卡片一行只放得下 8 个字左右，太长的国名换成通行简称。
COUNTRY_ZH_SHORT = {
    "阿拉伯联合酋长国": "阿联酋",
    "波斯尼亚和黑塞哥维那": "波黑",
    "特立尼达和多巴哥": "特立尼达",
    "圣文森特和格林纳丁斯": "圣文森特",
    "圣皮埃尔和密克隆": "圣皮埃尔",
    "法属南部和南极领地": "法属南部领地",
    "美国本土外小岛屿": "美国边远小岛",
}

# 城市白名单（同时提供中文名）。键是 normalize() 后的写法。
CITY_ZH = {
    "paris": "巴黎", "london": "伦敦", "berlin": "柏林", "moscow": "莫斯科",
    "athens": "雅典", "dubai": "迪拜", "new york": "纽约", "los angeles": "洛杉矶",
    "chicago": "芝加哥", "miami": "迈阿密", "san francisco": "旧金山",
    "washington": "华盛顿", "boston": "波士顿", "seattle": "西雅图",
    "toronto": "多伦多", "montreal": "蒙特利尔", "vancouver": "温哥华",
    "ottawa": "渥太华", "calgary": "卡尔加里", "edmonton": "埃德蒙顿",
    "sydney": "悉尼", "melbourne": "墨尔本", "brisbane": "布里斯班",
    "perth": "珀斯", "adelaide": "阿德莱德", "canberra": "堪培拉",
    "auckland": "奥克兰", "wellington": "惠灵顿",
    "tokyo": "东京", "osaka": "大阪", "kyoto": "京都", "nagoya": "名古屋",
    "sapporo": "札幌", "fukuoka": "福冈", "seoul": "首尔", "busan": "釜山",
    "beijing": "北京", "shanghai": "上海", "guangzhou": "广州", "shenzhen": "深圳",
    "chengdu": "成都", "hangzhou": "杭州", "nanjing": "南京", "wuhan": "武汉",
    "xian": "西安", "chongqing": "重庆", "tianjin": "天津", "suzhou": "苏州",
    "qingdao": "青岛", "dalian": "大连", "shenyang": "沈阳", "changsha": "长沙",
    "zhengzhou": "郑州", "jinan": "济南", "fuzhou": "福州", "xiamen": "厦门",
    "kunming": "昆明", "hefei": "合肥", "nanchang": "南昌", "guiyang": "贵阳",
    "nanning": "南宁", "haikou": "海口", "urumqi": "乌鲁木齐", "lhasa": "拉萨",
    "hong kong": "香港", "macau": "澳门", "taipei": "台北", "kaohsiung": "高雄",
    # 中国内地的地级市：数据源里只有拼音，补上中文名
    "handan": "邯郸", "binzhou": "滨州", "tongliao": "通辽", "yichang": "宜昌",
    "baoji": "宝鸡", "beihai": "北海", "dongguan": "东莞", "guangyuan": "广元",
    "guilin": "桂林", "harbin": "哈尔滨", "lishui": "丽水", "liuzhou": "柳州",
    "shangqiu": "商丘", "shangyu": "上虞", "xinyu": "新余", "yan an": "延安",
    "yichun": "宜春", "anyang": "安阳", "baoshan": "保山", "basuo": "八所",
    "chaozhou": "潮州", "chengtangcun": "陈塘村", "chuxiong": "楚雄",
    "chuzhou": "滁州", "enshi": "恩施", "guigang": "贵港", "hohhot": "呼和浩特",
    "huaibei": "淮北", "huangshan": "黄山", "hulunbuir": "呼伦贝尔",
    "jiangyin": "江阴", "longyan": "龙岩", "luoyang": "洛阳", "luliang": "吕梁",
    "macheng": "麻城", "puyang": "濮阳", "sanmenxia": "三门峡",
    "shantou": "汕头", "tonghua": "通化", "tongling": "铜陵",
    "xiangxiang": "湘乡", "xianyang": "咸阳", "xinyang": "信阳", "xuzhou": "徐州",
    "ya an": "雅安", "yueyang": "岳阳", "zhangjiakou": "张家口",
    "zhanjiang": "湛江", "zhaotong": "昭通", "zhumadian": "驻马店",
    "zhuzhou": "株洲", "zibo": "淄博",
    # 台港澳日韩新：这些地方的中文名比原文更好读
    "hsinchu": "新竹", "taichung": "台中", "tainan": "台南", "hualien": "花莲",
    "nantou": "南投", "taitung": "台东", "taoyuan": "桃园", "yilan": "宜兰",
    "hokaido": "北海道", "hokkaido": "北海道", "sakura": "佐仓",
    "kobe": "神户", "kamakura": "镰仓", "shiga": "滋贺",
    "gyeonggi": "京畿道", "gyeonggi do": "京畿道", "incheon": "仁川",
    "toa payoh": "大巴窑", "bukit timah": "武吉知马",
    "singapore": "新加坡", "bangkok": "曼谷", "jakarta": "雅加达",
    "manila": "马尼拉", "kuala lumpur": "吉隆坡", "hanoi": "河内",
    "ho chi minh city": "胡志明市", "mumbai": "孟买", "delhi": "德里",
    "new delhi": "新德里", "bangalore": "班加罗尔", "chennai": "金奈",
    "kolkata": "加尔各答", "hyderabad": "海得拉巴", "karachi": "卡拉奇",
    "lahore": "拉合尔", "dhaka": "达卡", "colombo": "科伦坡",
    "kathmandu": "加德满都", "tehran": "德黑兰", "baghdad": "巴格达",
    "istanbul": "伊斯坦布尔", "ankara": "安卡拉", "jerusalem": "耶路撒冷",
    "tel aviv": "特拉维夫", "cairo": "开罗", "alexandria": "亚历山大",
    "casablanca": "卡萨布兰卡", "nairobi": "内罗毕", "lagos": "拉各斯",
    "accra": "阿克拉", "johannesburg": "约翰内斯堡", "cape town": "开普敦",
    "addis ababa": "亚的斯亚贝巴", "dakar": "达喀尔", "tunis": "突尼斯",
    "algiers": "阿尔及尔", "madrid": "马德里", "barcelona": "巴塞罗那",
    "valencia": "瓦伦西亚", "seville": "塞维利亚", "bilbao": "毕尔巴鄂",
    "lisbon": "里斯本", "porto": "波尔图", "rome": "罗马", "milan": "米兰",
    "naples": "那不勒斯", "turin": "都灵", "florence": "佛罗伦萨",
    "venice": "威尼斯", "bologna": "博洛尼亚", "palermo": "巴勒莫",
    "vienna": "维也纳", "salzburg": "萨尔茨堡", "zurich": "苏黎世",
    "geneva": "日内瓦", "bern": "伯尔尼", "basel": "巴塞尔",
    "munich": "慕尼黑", "hamburg": "汉堡", "frankfurt": "法兰克福",
    "cologne": "科隆", "stuttgart": "斯图加特", "dusseldorf": "杜塞尔多夫",
    "leipzig": "莱比锡", "dresden": "德累斯顿", "hanover": "汉诺威",
    "bremen": "不来梅", "nuremberg": "纽伦堡", "bonn": "波恩",
    "amsterdam": "阿姆斯特丹", "rotterdam": "鹿特丹", "the hague": "海牙",
    "utrecht": "乌得勒支", "brussels": "布鲁塞尔", "antwerp": "安特卫普",
    "copenhagen": "哥本哈根", "stockholm": "斯德哥尔摩", "oslo": "奥斯陆",
    "helsinki": "赫尔辛基", "reykjavik": "雷克雅未克", "warsaw": "华沙",
    "krakow": "克拉科夫", "prague": "布拉格", "budapest": "布达佩斯",
    "bucharest": "布加勒斯特", "sofia": "索非亚", "belgrade": "贝尔格莱德",
    "zagreb": "萨格勒布", "sarajevo": "萨拉热窝", "skopje": "斯科普里",
    "tirana": "地拉那", "kyiv": "基辅", "kiev": "基辅", "minsk": "明斯克",
    "vilnius": "维尔纽斯", "riga": "里加", "tallinn": "塔林",
    "saint petersburg": "圣彼得堡", "dublin": "都柏林", "edinburgh": "爱丁堡",
    "glasgow": "格拉斯哥", "manchester": "曼彻斯特", "birmingham": "伯明翰",
    "liverpool": "利物浦", "belfast": "贝尔法斯特", "cardiff": "卡迪夫",
    "mexico city": "墨西哥城", "ciudad de mexico": "墨西哥城",
    "guadalajara": "瓜达拉哈拉", "monterrey": "蒙特雷",
    "bogota": "波哥大", "medellin": "麦德林", "lima": "利马", "quito": "基多",
    "santiago": "圣地亚哥", "buenos aires": "布宜诺斯艾利斯",
    "cordoba": "科尔多瓦", "montevideo": "蒙得维的亚", "asuncion": "亚松森",
    "la paz": "拉巴斯", "caracas": "加拉加斯", "sao paulo": "圣保罗",
    "rio de janeiro": "里约热内卢", "brasilia": "巴西利亚",
    "salvador": "萨尔瓦多", "recife": "累西腓", "fortaleza": "福塔莱萨",
    "porto alegre": "阿雷格里港", "belo horizonte": "贝洛奥里藏特",
    "havana": "哈瓦那", "santo domingo": "圣多明各", "san juan": "圣胡安",
    "guatemala city": "危地马拉城", "san jose": "圣何塞",
    "panama city": "巴拿马城", "honolulu": "檀香山",
    "thessaloniki": "塞萨洛尼基", "barranquilla": "巴兰基亚",
    "lyon": "里昂", "marseille": "马赛", "toulouse": "图卢兹", "nice": "尼斯",
    "nantes": "南特", "strasbourg": "斯特拉斯堡", "bordeaux": "波尔多",
    "lille": "里尔", "rennes": "雷恩", "montpellier": "蒙彼利埃",
    "grenoble": "格勒诺布尔", "toulon": "土伦", "reims": "兰斯",
    "le havre": "勒阿弗尔", "dijon": "第戎", "angers": "昂热", "nimes": "尼姆",
    "clermont ferrand": "克莱蒙费朗", "le mans": "勒芒",
    "aix en provence": "普罗旺斯地区艾克斯", "brest": "布雷斯特",
    "tours": "图尔", "amiens": "亚眠", "limoges": "利摩日", "annecy": "安纳西",
    "perpignan": "佩皮尼昂", "besancon": "贝桑松", "metz": "梅斯",
    "orleans": "奥尔良", "rouen": "鲁昂", "mulhouse": "米卢斯", "caen": "卡昂",
    "nancy": "南锡", "avignon": "阿维尼翁", "poitiers": "普瓦捷",
    "la rochelle": "拉罗谢尔", "pau": "波城", "bayonne": "巴约讷",
    "cannes": "戛纳", "antibes": "昂蒂布", "biarritz": "比亚里茨",
}

# 地区/省州中文名（kind = region）
REGION_ZH = {
    # 中国
    "zhejiang": "浙江", "henan": "河南", "jiangsu": "江苏", "guangdong": "广东",
    "shandong": "山东", "hebei": "河北", "anhui": "安徽", "liaoning": "辽宁",
    "jilin": "吉林", "sichuan": "四川", "hunan": "湖南", "fujian": "福建",
    "inner mongolia": "内蒙古", "heilongjiang": "黑龙江", "xinjiang": "新疆",
    "tibet": "西藏", "yunnan": "云南", "guizhou": "贵州", "guangxi": "广西",
    "jiangxi": "江西", "shanxi": "山西", "shaanxi": "陕西", "gansu": "甘肃",
    "qinghai": "青海", "ningxia": "宁夏", "hainan": "海南", "hubei": "湖北",
    # 德国
    "bavaria": "巴伐利亚", "north rhine westphalia": "北莱茵-威斯特法伦",
    "hessen": "黑森", "baden wurttemberg": "巴登-符腾堡", "saxony": "萨克森",
    "thuringia": "图林根", "lower saxony": "下萨克森", "saarland": "萨尔",
    "rhineland palatinate": "莱茵兰-普法尔茨",
    "schleswig holstein": "石勒苏益格-荷尔斯泰因", "brandenburg": "勃兰登堡",
    "mecklenburg vorpommern": "梅克伦堡-前波美拉尼亚",
    "saxony anhalt": "萨克森-安哈尔特",
    # 法国
    "ile de france": "法兰西岛", "auvergne rhone alpes": "奥弗涅-罗讷-阿尔卑斯",
    "occitanie": "奥克西塔尼", "nouvelle aquitaine": "新阿基坦",
    "hauts de france": "上法兰西", "grand est": "大东部",
    "provence alpes cote d azur": "普罗旺斯-阿尔卑斯-蓝色海岸",
    "pays de la loire": "卢瓦尔河地区", "normandy": "诺曼底",
    "brittany": "布列塔尼", "bourgogne franche comte": "勃艮第-弗朗什-孔泰",
    "centre val de loire": "中央-卢瓦尔河谷", "corsica": "科西嘉",
    # 加拿大
    "ontario": "安大略", "quebec": "魁北克", "british columbia": "不列颠哥伦比亚",
    "alberta": "阿尔伯塔", "manitoba": "曼尼托巴",
    "saskatchewan": "萨斯喀彻温", "nova scotia": "新斯科舍",
    "new brunswick": "新不伦瑞克", "newfoundland": "纽芬兰",
    # 美国
    "california": "加利福尼亚", "florida": "佛罗里达", "texas": "得克萨斯",
    "virginia": "弗吉尼亚", "pennsylvania": "宾夕法尼亚", "ohio": "俄亥俄",
    "illinois": "伊利诺伊", "michigan": "密歇根", "georgia": "佐治亚",
    "north carolina": "北卡罗来纳", "south carolina": "南卡罗来纳",
    "new jersey": "新泽西", "massachusetts": "马萨诸塞", "maryland": "马里兰",
    "washington state": "华盛顿州", "oregon": "俄勒冈", "colorado": "科罗拉多",
    "arizona": "亚利桑那", "nevada": "内华达", "utah": "犹他",
    "minnesota": "明尼苏达", "wisconsin": "威斯康星", "missouri": "密苏里",
    "tennessee": "田纳西", "alabama": "亚拉巴马", "louisiana": "路易斯安那",
    "indiana": "印第安纳", "kentucky": "肯塔基", "oklahoma": "俄克拉何马",
    "iowa": "艾奥瓦", "kansas": "堪萨斯", "arkansas": "阿肯色",
    "mississippi": "密西西比", "nebraska": "内布拉斯加", "idaho": "爱达荷",
    "hawaii": "夏威夷", "alaska": "阿拉斯加", "maine": "缅因",
    "new hampshire": "新罕布什尔", "vermont": "佛蒙特", "rhode island": "罗得岛",
    "delaware": "特拉华", "montana": "蒙大拿", "wyoming": "怀俄明",
    "north dakota": "北达科他", "south dakota": "南达科他",
    "west virginia": "西弗吉尼亚", "new mexico": "新墨西哥",
    # 澳大利亚
    "new south wales": "新南威尔士", "queensland": "昆士兰",
    "victoria": "维多利亚", "western australia": "西澳大利亚",
    "south australia": "南澳大利亚", "tasmania": "塔斯马尼亚",
    # 意大利
    "lombardia": "伦巴第", "lazio": "拉齐奥", "veneto": "威尼托",
    "toscana": "托斯卡纳", "campania": "坎帕尼亚", "sicilia": "西西里",
    "piedmont": "皮埃蒙特", "emilia romagna": "艾米利亚-罗马涅",
    # 西班牙
    "catalonia": "加泰罗尼亚", "andalusia": "安达卢西亚",
    "comunidad de madrid": "马德里自治区", "cantabria": "坎塔布里亚",
    "galicia": "加利西亚", "basque country": "巴斯克",
    # 巴西
    "rio grande do sul": "南里奥格兰德", "minas gerais": "米纳斯吉拉斯",
    "bahia": "巴伊亚", "parana": "巴拉那", "santa catarina": "圣卡塔琳娜",
    "pernambuco": "伯南布哥", "ceara": "塞阿拉",
    # 墨西哥
    "sinaloa": "锡那罗亚", "jalisco": "哈利斯科", "sonora": "索诺拉",
    "chihuahua": "奇瓦瓦", "nuevo leon": "新莱昂", "veracruz": "韦拉克鲁斯",
    "puebla": "普埃布拉", "guanajuato": "瓜纳华托",
    # 英国
    "england": "英格兰", "scotland": "苏格兰", "wales": "威尔士",
    "northern ireland": "北爱尔兰",
    # 其他
    "rheinland pfalz": "莱茵兰-普法尔茨", "niedersachsen": "下萨克森",
    "sachsen": "萨克森", "thuringen": "图林根",
    "nordrhein westfalen": "北莱茵-威斯特法伦",
    "baden wuerttemberg": "巴登-符腾堡",
}

# 别名：normalize 之后映射到规范键
ALIAS = {
    "nrw": "north rhine westphalia",
    "nordrhein westfalen": "north rhine westphalia",
    "bayern": "bavaria",
    "niedersachsen": "lower saxony",
    "sachsen": "saxony",
    "sachsen anhalt": "saxony anhalt",
    "rheinland pfalz": "rhineland palatinate",
    "thuringen": "thuringia",
    "baden wuerttemberg": "baden wurttemberg",
    "moskva": "moscow",
    "москва": "moscow",
    "санкт петербург": "saint petersburg",
    "london england": "london",
    "ciudad de mexico": "mexico city",
    "sao paulo": "sao paulo",
    "saint petersburg": "saint petersburg",
}


def normalize(s):
    s = unicodedata.normalize("NFKD", s or "")
    s = "".join(ch for ch in s if not unicodedata.combining(ch))
    s = s.lower().replace("&", " and ")
    s = s.replace("-", " ").replace("_", " ").replace(".", " ")
    s = "".join(ch if (ch.isalnum() or ch.isspace()) else " " for ch in s)
    return " ".join(s.split())


def pick_display(raw):
    s = (raw or "").strip()
    if "(" in s:
        s = s.split("(")[0].strip()
    if "," in s:
        a, b = [p.strip() for p in s.split(",", 1)]
        ka, kb = normalize(a), normalize(b)
        if ka in CITY_ZH and kb in CITY_ZH:
            s = a
        elif kb in CITY_ZH:
            s = b
        elif ka in CITY_ZH:
            s = a
        else:
            s = a
    parts = s.split()
    if len(parts) > 1 and len(parts[-1]) == 2 and parts[-1].isupper():
        s = " ".join(parts[:-1])
    return s.strip()


def canonical(raw):
    s = pick_display(raw)
    key = normalize(s)
    if key not in CITY_ZH and key not in REGION_ZH:
        words = key.split()
        for cut in (3, 2, 1):
            if len(words) > cut and " ".join(words[:cut]) in CITY_ZH:
                key = " ".join(words[:cut])
                s = " ".join(s.split()[:cut])
                break
    return ALIAS.get(key, key), s


def zh_of(key):
    return CITY_ZH.get(key) or REGION_ZH.get(key) or ""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", default="../../work/web-src")
    ap.add_argument("--out", default="app/src/main/assets/data")
    args = ap.parse_args()

    core = json.load(open(os.path.join(args.src, "api_core_cn.json"), encoding="utf-8"))
    rest = json.load(open(os.path.join(args.src, "api_rest.json"), encoding="utf-8"))
    n = core["n"]
    assert n == len(rest["name"]) == len(core["g"])
    countries = [(cc, COUNTRY_ZH_SHORT.get(zh, zh), en)
                 for cc, zh, en in core["countries"]]
    genres = core["genres"]
    langs = core["langs"]
    tzs = core["tzs"]

    # 地区：只认六个时区前缀；Atlantic/Indian 等少数桶归入「未标注」。
    region_of = []
    for i in range(n):
        t = rest["tz"][i]
        name = tzs[t] if t >= 0 else ""
        region_of.append(REGION_INDEX[TZ_REGION.get(name.split("/")[0], "na")])

    # 城市分组：按国家 + 规范键归并。
    groups = defaultdict(Counter)
    display = {}
    for i in range(n):
        raw = (rest["state"][i] or "").strip()
        if not raw:
            continue
        key, disp = canonical(raw)
        cc = countries[core["c"][i]][0]
        groups[(cc, key)][disp] += 1
        display.setdefault((cc, key), raw)

    cities_by_country = {}
    city_index = {}
    for (cc, key), counter in groups.items():
        best = counter.most_common(1)[0][0]
        total = sum(counter.values())
        kind = "city" if key in CITY_ZH else "region"
        cities_by_country.setdefault(cc, []).append({
            "key": key, "raw": best, "zh": zh_of(key), "n": total, "kind": kind,
        })

    for cc, arr in cities_by_country.items():
        arr.sort(key=lambda x: (-x["n"], x["raw"]))
        city_index[cc] = {x["key"]: i for i, x in enumerate(arr)}

    # 每个国家补一条「其他与全国」，永远排最后。
    other_idx = {}
    for ci, (cc, _zh, _en) in enumerate(countries):
        empty = sum(1 for i in range(n) if core["c"][i] == ci and not (rest["state"][i] or "").strip())
        arr = cities_by_country.setdefault(cc, [])
        if empty:
            arr.append({"key": "", "raw": "其他与全国", "zh": "其他与全国", "n": empty, "kind": "none"})
        other_idx[cc] = len(arr) - 1

    # 写 catalog / strings
    out_dir = args.out
    os.makedirs(out_dir, exist_ok=True)
    catalog = bytearray()
    strings = bytearray()
    for i in range(n):
        cc = countries[core["c"][i]][0]
        raw_state = (rest["state"][i] or "").strip()
        if raw_state:
            key, _ = canonical(raw_state)
            cidx = city_index[cc][key]
        else:
            cidx = other_idx[cc]
        off = len(strings)
        for value in (rest["name"][i], rest["url"][i], rest["id"][i]):
            strings += (value or "").encode("utf-8") + b"\0"
        catalog += struct.pack(
            "<HBBBBBBHH I".replace(" ", ""),
            core["c"][i], core["g"][i], core["l"][i], region_of[i],
            core["fl"][i] & 0x0F, min(9, core["pop"][i]), core["prec"][i],
            max(0, min(65535, core["br"][i])), cidx, off,
        )

    with open(os.path.join(out_dir, "catalog.bin"), "wb") as f:
        f.write(catalog)
    with open(os.path.join(out_dir, "strings.bin"), "wb") as f:
        f.write(strings)
    with open(os.path.join(out_dir, "cities.json"), "w", encoding="utf-8") as f:
        json.dump({cc: cities_by_country[cc] for cc, _z, _e in countries}, f,
                  ensure_ascii=False, separators=(",", ":"))

    genre_n = Counter(core["g"])
    lang_n = Counter(core["l"])
    country_n = Counter(core["c"])
    region_n = Counter(region_of)
    index = {
        "v": 1,
        "builtAt": core.get("builtAt", ""),
        "total": n,
        "countries": [{
            "cc": cc, "zh": zh, "en": en, "n": country_n[i],
            "cities": len(cities_by_country[cc]),
        } for i, (cc, zh, en) in enumerate(countries)],
        "genres": [{"zh": g, "en": core["genresEn"][i], "n": genre_n[i]}
                   for i, g in enumerate(genres)],
        "langs": [{"zh": l, "en": core["langsEn"][i], "n": lang_n[i]}
                  for i, l in enumerate(langs)],
        "regions": [{"k": k, "zh": zh, "n": region_n[REGION_INDEX[k]]} for k, zh in REGIONS],
        "hot": HOT,
        # 设计稿的 2,669 是「URL 以 .m3u8 结尾」的口径，fl 位另有 20 条偏差，界面沿用前者。
        "hls": sum(1 for u in rest["url"] if ".m3u8" in (u or "").lower()),
    }
    with open(os.path.join(out_dir, "index.json"), "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, separators=(",", ":"))

    # 校验
    assert n == 33583, n
    assert len(countries) == 215
    assert len(genres) == 11 and len(langs) == 99
    assert index["hls"] == 2669, index["hls"]
    assert region_n[REGION_INDEX["eu"]] == 15355
    assert region_n[REGION_INDEX["am"]] == 9340
    assert region_n[REGION_INDEX["as"]] == 4449
    assert region_n[REGION_INDEX["af"]] == 922
    assert region_n[REGION_INDEX["oc"]] == 734
    assert genre_n[genres.index("流行")] == 6704
    assert lang_n[langs.index("法语")] == 1709
    fr = cities_by_country["FR"]
    print(f"FR cities  {len(fr)}")
    paris = next(c for c in fr if c["key"] == "paris")
    print(f"Paris      {paris['n']} · {paris['zh']}")
    pop_i, fr_i = genres.index("流行"), langs.index("法语")
    pop_fr = sum(1 for i in range(n) if core["g"][i] == pop_i and core["l"][i] == fr_i)
    assert pop_fr == 263, pop_fr

    print(f"stations   {n}")
    print(f"countries  {len(countries)}")
    print(f"cities     {sum(len(v) for v in cities_by_country.values())}")
    print(f"index      {os.path.getsize(os.path.join(out_dir, 'index.json')) / 1024:.1f} KB")
    print(f"cities.json {os.path.getsize(os.path.join(out_dir, 'cities.json')) / 1024:.1f} KB")
    print(f"catalog    {os.path.getsize(os.path.join(out_dir, 'catalog.bin')) / 1024:.1f} KB")
    print(f"strings    {os.path.getsize(os.path.join(out_dir, 'strings.bin')) / 1024 / 1024:.2f} MB")
    print(f"regions    {[(zh, region_n[REGION_INDEX[k]]) for k, zh in REGIONS]}")


if __name__ == "__main__":
    main()
