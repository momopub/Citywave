#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Build the geo assets used by the home-screen signal map.

Inputs : ne_110m_land.geojson          (Natural Earth 110m land polygons)
         ne_50m_admin_0_countries.geojson (Natural Earth 50m admin-0 countries)
         app/src/main/assets/data/index.json (the app's own country list)
Outputs: app/src/main/assets/data/map_dots.b64   (land dot lattice, lat/lon)
         app/src/main/assets/data/country_geo.json (cc -> [lat, lon])

The dot lattice is sampled on a fixed grid in the same equirectangular
projection the map view uses, so the renderer only has to project and draw.
"""
import argparse
import base64
import json
import os
import random
import struct

# 与 SignalMapView 保持一致的画布几何（1920x1080 基准）
MAP_X0, MAP_W = 790.0, 1130.0
LAT_TOP, LAT_BOT = 84.0, -56.0
MAP_Y0, MAP_H = 158.0, 436.0
STEP_PX = 6.5

# Natural Earth 的 50m 图层缺这 8 个海外领地，手工补上代表坐标。
MANUAL = {
    "GP": [16.25, -61.58], "GF": [3.93, -53.13], "YT": [-12.83, 45.17],
    "RE": [-21.12, 55.53], "UM": [19.28, 166.60], "BQ": [12.18, -68.24],
    "GI": [36.14, -5.35], "MQ": [14.64, -61.02],
}


def proj(lon, lat):
    return (MAP_X0 + (lon + 180.0) / 360.0 * MAP_W,
            MAP_Y0 + (LAT_TOP - lat) / (LAT_TOP - LAT_BOT) * MAP_H)


def rings_of(geom):
    t, c = geom["type"], geom["coordinates"]
    if t == "Polygon":
        for r in c:
            yield r
    elif t == "MultiPolygon":
        for p in c:
            for r in p:
                yield r


def load_land(path):
    gj = json.load(open(path))
    rings = []
    for f in gj["features"]:
        for r in rings_of(f["geometry"]):
            if len(r) < 4:
                continue
            xs = [p[0] for p in r]
            ys = [p[1] for p in r]
            rings.append((min(xs), min(ys), max(xs), max(ys), r))
    return rings


def inside(lon, lat, ring):
    x0, y0, x1, y1, pts = ring
    if lon < x0 or lon > x1 or lat < y0 or lat > y1:
        return False
    hit, j = False, len(pts) - 1
    for i in range(len(pts)):
        xi, yi = pts[i][0], pts[i][1]
        xj, yj = pts[j][0], pts[j][1]
        if (yi > lat) != (yj > lat) and lon < (xj - xi) * (lat - yi) / (yj - yi) + xi:
            hit = not hit
        j = i
    return hit


def land_dots(rings):
    random.seed(23)  # 与设计稿同一组随机数，点阵浓淡一致
    step_lon = STEP_PX / MAP_W * 360.0
    step_lat = STEP_PX / MAP_H * (LAT_TOP - LAT_BOT)
    out = []
    lat = LAT_TOP
    while lat >= LAT_BOT:
        lon = -180.0
        while lon <= 180.0:
            if any(inside(lon, lat, r) for r in rings):
                out.append((lat, lon, round(0.15 + 0.13 * random.random(), 2)))
            lon += step_lon
        lat -= step_lat
    return out


def ring_centroid(r):
    """面积加权质心；兜底用外接框中心。"""
    a = cx = cy = 0.0
    for i in range(len(r) - 1):
        x0, y0 = r[i][0], r[i][1]
        x1, y1 = r[i + 1][0], r[i + 1][1]
        cross = x0 * y1 - x1 * y0
        a += cross
        cx += (x0 + x1) * cross
        cy += (y0 + y1) * cross
    if abs(a) < 1e-9:
        xs = [p[0] for p in r]
        ys = [p[1] for p in r]
        return (min(xs) + max(xs)) / 2.0, (min(ys) + max(ys)) / 2.0
    a *= 0.5
    return cx / (6 * a), cy / (6 * a)


def country_geo(path, wanted):
    gj = json.load(open(path))
    out = {}
    for f in gj["features"]:
        p = f["properties"]
        cc = p.get("ISO_A2_EH") or p.get("ISO_A2") or ""
        if cc in ("-99", "", None):
            cc = p.get("ISO_A2") or ""
        if cc not in wanted or cc in out:
            continue
        rings = [r for r in rings_of(f["geometry"]) if len(r) >= 4]
        if not rings:
            continue
        # 取面积最大的那块（本土），避免海外领地/飞地拉偏中心
        biggest = max(rings, key=lambda r: abs(sum(
            r[i][0] * r[i + 1][1] - r[i + 1][0] * r[i][1] for i in range(len(r) - 1)
        )))
        lon, lat = ring_centroid(biggest)
        out[cc] = [round(lat, 2), round(lon, 2)]
    for cc, v in MANUAL.items():
        if cc in wanted:
            out.setdefault(cc, v)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--land", required=True)
    ap.add_argument("--countries", required=True)
    ap.add_argument("--index", required=True)
    ap.add_argument("--out", required=True)
    a = ap.parse_args()

    index = json.load(open(a.index))
    wanted = [c["cc"] for c in index["countries"]]

    dots = land_dots(load_land(a.land))
    blob = struct.pack("<H", len(dots))
    for lat, lon, _ in dots:
        blob += struct.pack("<hh", int(round(lat * 100)), int(round(lon * 100)))
    for _, _, al in dots:
        blob += struct.pack("<B", int(round(al * 255)))
    os.makedirs(a.out, exist_ok=True)
    with open(os.path.join(a.out, "map_dots.b64"), "w") as f:
        f.write(base64.b64encode(blob).decode("ascii"))

    geo = country_geo(a.countries, set(wanted))
    with open(os.path.join(a.out, "country_geo.json"), "w") as f:
        json.dump(geo, f, ensure_ascii=False, separators=(",", ":"))

    missing = [c for c in wanted if c not in geo]
    print("dots   :", len(dots), "->", len(base64.b64encode(blob)), "bytes b64")
    print("geo    :", len(geo), "/", len(wanted))
    print("missing:", len(missing), missing)


if __name__ == "__main__":
    main()
