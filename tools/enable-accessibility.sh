#!/usr/bin/env bash
# Copyright 2026 caden
# SPDX-License-Identifier: Apache-2.0

set -euo pipefail

if [[ $# -ne 1 || -z "$1" || "$1" == -* ]]; then
    printf '用法：%s <电视IP:5555 或 ADB 设备序列号>\n' "$0" >&2
    exit 2
fi

device=$1
if ! command -v adb >/dev/null 2>&1; then
    printf '请先把 adb 加入终端 PATH。\n' >&2
    exit 1
fi
if [[ "$(adb -s "$device" get-state 2>/dev/null)" != device ]]; then
    printf 'ADB 设备 %s 未连接或尚未授权。请在电视端允许 ADB 调试。\n' "$device" >&2
    exit 1
fi

response=$(adb -s "$device" shell '
set -e
service_class=com.cadenliu.android.tv.timecontrol.WatchService
package=${service_class%.*}
service=$package/$service_class
short_service=$package/.${service_class##*.}
case "$(pm path "$package")" in
    package:*) ;;
    *) echo "请先在电视上安装「看一会儿」。" >&2; exit 1 ;;
esac
case "$(dumpsys package "$package")" in
    *" $service "*|*" $short_service "*) ;;
    *) echo "已安装的版本未注册辅助功能组件 $service，请安装对应的 APK。" >&2; exit 1 ;;
esac

enabled=$(settings get secure enabled_accessibility_services)
[ "$enabled" != null ] || enabled=
case ":$enabled:" in
    *":$service:"*|*":$short_service:"*) ;;
    *) settings put secure enabled_accessibility_services "${enabled:+$enabled:}$service" ;;
esac
if [ "$(settings get secure accessibility_enabled)" != 1 ]; then
    settings put secure accessibility_enabled 1
fi

enabled=$(settings get secure enabled_accessibility_services)
case ":$enabled:" in
    *":$service:"*|*":$short_service:"*)
        if [ "$(settings get secure accessibility_enabled)" = 1 ]; then
            echo TVCONTROLLER_ACCESSIBILITY_ENABLED
            exit 0
        fi
        ;;
esac
echo "电视没有保留辅助功能设置，请检查系统权限。" >&2
exit 1
' | tr -d '\r')

if [[ "$response" != *TVCONTROLLER_ACCESSIBILITY_ENABLED* ]]; then
    printf '电视未确认设置已保存。%s\n' "$response" >&2
    exit 1
fi
printf '已开启「看一会儿」的辅助功能。回到应用首页确认监控状态。\n'
