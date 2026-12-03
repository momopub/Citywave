# Third-Party Licenses & Notices

Citywave incorporates or builds upon the following open-source libraries, assets, and public data sources:

## 1. AndroidX & AndroidX Media3 (ExoPlayer)
- **License**: Apache License 2.0
- **Source**: https://developer.android.com/jetpack / https://github.com/androidx/media

## 2. flag-icons (Country Flags)
- **Source**: https://github.com/lipis/flag-icons (`v7.5.0`)
- **Usage**: Official 4x3 SVG flags rendered to PNG via `tools/build_flags.py` into `app/src/main/assets/flags/`.
- **License**: MIT License
  > Copyright (c) 2013 Panayiotis Lipiridis
  >
  > Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:
  >
  > The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.
  >
  > THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## 3. Noto Sans SC (Subsetted UI Font)
- **Source**: https://github.com/notofonts/noto-cjk
- **Usage**: Subsetted via `tools/build_fonts.py` into `app/src/main/res/font/noto_sans_sc_*.ttf`.
- **License**: SIL Open Font License 1.1 (OFL-1.1)

## 4. Natural Earth (World Map Land & Country Coordinates)
- **Source**: https://www.naturalearthdata.com/
- **Usage**: Processed via `tools/build_geo.py` into `app/src/main/assets/data/map_dots.b64` and `country_geo.json`.
- **License**: Public Domain

## 5. Radio Browser (Public Radio Station Directory)
- **Source**: https://www.radio-browser.info/
- **Usage**: Station metadata fetched directly via `tools/build_data.py` into `app/src/main/assets/data/`.
- **License**: Public community directory (individual audio stream rights remain with their respective broadcasters).
