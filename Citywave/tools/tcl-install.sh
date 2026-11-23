#!/bin/sh
# 在这台 TCL 电视（75N9L-BA73 / tc8000_ay30a2）上安装或覆盖安装 APK。
#
# 为什么不能直接 adb install：
#   TCL 把 com.android.packageinstaller 注册成了「必需校验器」(Required verifier)，
#   它会拦掉所有 adb/shell 安装，报 INSTALL_FAILED_VERIFICATION_FAILURE。
#   package_verifier_enable=0、verifier_verify_adb_installs=0 都压不住它。
#   临时停用它 → 装 → 立刻恢复，即可正常安装，且 -r 覆盖安装会保留应用数据。
#
# 用法：
#   ./tools/tcl-install.sh app/build/outputs/apk/release/app-release.apk
#   ./tools/tcl-install.sh <apk> 192.168.110.110:5555
set -e

ADB="${ADB:-adb}"
APK="$1"
SERIAL="$2"

[ -n "$APK" ] || { echo "用法: $0 <apk> [serial]"; exit 1; }
[ -f "$APK" ] || { echo "找不到 APK: $APK"; exit 1; }

if [ -n "$SERIAL" ]; then
    A="$ADB -s $SERIAL"
else
    A="$ADB"
fi

restore() {
    $A shell pm enable com.android.packageinstaller || true
    echo "== 已恢复安装器 =="
    $A shell pm list packages -e | grep packageinstaller || true
}
trap restore EXIT INT TERM

echo "== 1/4 临时停用 com.android.packageinstaller =="
$A shell pm disable-user --user 0 com.android.packageinstaller

echo "== 2/4 推送到电视 =="
$A push "$APK" /data/local/tmp/codex-install.apk

echo "== 3/4 pm install -r（覆盖安装，保留数据） =="
$A shell pm install -r /data/local/tmp/codex-install.apk

echo "== 4/4 确认安装结果 =="
$A shell dumpsys package com.fm.citywave | grep -E "versionCode|versionName|lastUpdateTime" | head -3
