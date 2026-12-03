#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Subset Noto Sans SC to the characters the app can actually show."""
import argparse
import json
import os
import re
import sys
from pathlib import Path

from fontTools.ttLib import TTFont
from fontTools.subset import Subsetter, Options
from fontTools.varLib.instancer import instantiateVariableFont

UI_EXTRA = """
Citywave 世界电台 现在听什么 按下确定就随机落一个台 随机听 在筛选范围内随机落一个台
全部类型 全部语言 全部地区 继续播放 我的收藏 收藏的电台 最近听过 最近播放过的
热门国家 国家与地区 排序 常用优先 类型 码率 只看 城市 地区 其他与全国 无城市
选择城市或地区 按电台数 只看城市 共 个 向下继续滚动 进入完整列表 全部类型
电台 正在连接 约 秒 还有 向下滚动 排序 热度 筛选 作用于随机听和国家 城市 电台列表
项已选 符合条件 重置 应用并返回 已选 收藏页 我的收藏 按收藏时间 随机听收藏
设置 版本 数据版本 统计 清空收藏 清空最近 音频输出 当前设备 确认 取消 关闭
长按确定 工具菜单 重新连接 查看电台信息 收藏 取消收藏 正在播放 已暂停 播放失败
换一个 这个台有点慢 没有找到 换个关键词 还没有收藏 按长按确定可以把正在听的台收进来
加载中 载入中 请稍候 第 页 上一页 下一页 个国家 个城市 个电台 个流派 种语言
正在载入电台 默认 输出 扬声器 电视 蓝牙 未知 全部 无 有 正在 连接 失败 重试
中 文 英 语 法 德 西 班 牙 日 本 韩 俄 罗 斯 阿 拉 伯 葡 萄 牙 意 大 利
"""

EXTRA_PUNCT = "·—…「」『』《》、，。！？：；（）【】“”‘’％×÷≥≤→←↑↓●○■□★☆♥⏵⏸"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", default="tools/fontsrc/NotoSansSC.ttf")
    ap.add_argument("--data", default="app/src/main/assets/data")
    ap.add_argument("--design", default="", help="Optional extra HTML/text file to scan for glyphs")
    ap.add_argument("--out", default="app/src/main/res/font")
    args = ap.parse_args()

    chars = set(chr(c) for c in range(0x20, 0x7F))
    chars |= set(EXTRA_PUNCT) | set(UI_EXTRA)
    for name in ("index.json", "cities.json"):
        p = Path(args.data) / name
        if p.exists():
            chars |= set(p.read_text(encoding="utf-8"))
    if args.design:
        design = Path(args.design)
        if design.is_file():
            chars |= set(design.read_text(encoding="utf-8", errors="ignore"))

    # 界面文案写在 Kotlin / strings.xml 里，一并扫进来，避免上新文案后出现方块字。
    for path in Path("app/src/main/java").rglob("*.kt"):
        text = path.read_text(encoding="utf-8", errors="ignore")
        for lit in re.findall(r'"([^"\\\n]*)"', text):
            chars |= set(lit)
    for path in Path("app/src/main/res/values").glob("*.xml"):
        chars |= set(path.read_text(encoding="utf-8", errors="ignore"))
    chars = {c for c in chars if c.isprintable() or c in " \n"}
    chars.discard("\n")

    font = TTFont(args.src)
    cmap = set()
    for table in font["cmap"].tables:
        cmap |= set(table.cmap.keys())
    missing = sorted(c for c in chars if ord(c) not in cmap and ord(c) > 0x7F)
    if missing:
        print(f"missing glyphs ({len(missing)}): {''.join(missing[:60])}")

    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    for weight, fname in ((400, "noto_sans_sc_regular.ttf"),
                          (500, "noto_sans_sc_medium.ttf"),
                          (700, "noto_sans_sc_bold.ttf")):
        inst = instantiateVariableFont(TTFont(args.src), {"wght": weight}, updateFontNames=True)
        opts = Options()
        opts.layout_features = ["*"]
        opts.name_IDs = ["*"]
        opts.name_legacy = True
        opts.notdef_outline = True
        opts.recalc_bounds = True
        opts.drop_tables += ["DSIG"]
        sub = Subsetter(options=opts)
        sub.populate(unicodes=[ord(c) for c in chars])
        sub.subset(inst)
        inst.flavor = None
        inst.save(out / fname)
        print(f"{fname}  {(out / fname).stat().st_size / 1024:.0f} KB")

    print(f"chars {len(chars)}")


if __name__ == "__main__":
    main()
