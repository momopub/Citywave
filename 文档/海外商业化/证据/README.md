# 海外商业化证据记录

采集日期：2026-11-20

本目录只保存可复核的最小证据，不保存上游源码、电台令牌或用户数据。

阶段二的官方页面、品牌检索和注册/收款资料见 `阶段二/README.md`。

- `upstream-radio-commit.txt`：固定审查提交、仓库元数据、关键文件哈希和许可缺失情况。
- `flag-icons-LICENSE.txt`：与 241 面国旗逐字节对应的 `lipis/flag-icons v7.5.0` MIT 许可证。
- `baseline-hashes.txt`：现有 APK、关键数据、字体和目录聚合哈希。
- `baseline-input-hashes.txt`：2026-11-20 审阅修订时新增的 Gradle 配置、Manifest、Wrapper、构建入口和工具脚本逐文件哈希。不含密钥、凭证和机器本地配置，只证明采集时的文件状态，不证明旧 APK 与源码对应。

临时克隆目录只用于本次比对。长期可复核依据是远程 URL、固定提交号和本目录中的哈希记录，而不是临时路径。

## 复核方法

```sh
git clone https://github.com/hzxs163/radio.git
git -C radio checkout 841261d82f495dde8fafe84525b196e6be3f6763

git clone --depth 1 --branch v7.5.0 https://github.com/lipis/flag-icons.git

python3 Citywave/tools/build_data.py \
  --src <radio>/backups/2026-10-29 \
  --out <temporary-output>

shasum -a 256 <temporary-output>/* Citywave/app/src/main/assets/data/*
```

只比较来源和产物，不在项目内保存上游快照。

目录聚合哈希的复核方式（在工作区根目录执行，路径前缀必须保留）：

```sh
for d in Citywave/app/src/main/java Citywave/app/src/main/res Citywave/app/src/main/assets; do
  find "$d" -type f | sort | xargs shasum -a 256 | shasum -a 256
done
```

2026-11-20 复核结果与 `baseline-hashes.txt` 一致，源码、资源和资产目录未变。

本次同时复核 Kotlin 文件数为 32、总行数为 6,595，修正原文的 24 个文件统计。构建输入哈希核验可在工作区根目录执行：

```sh
shasum -a 256 -c 文档/海外商业化/证据/baseline-input-hashes.txt
```

本次没有重新构建、重新渲染 PNG、复现地图或重新核验 APK 签名，不能把原审计结果写成本次重新执行的结果。国旗比对确认的是上游 SVG 与 MIT 项目版本一致，现有 PNG 转换链仍需补证或重新生成；地图实际原始输入也未确认。

原始决策确认消息不在本目录中。D01–D06 日期和内容沿用原台账与授权清单，不额外编造消息链接；后续补存确认引用。哈希不能替代许可、创作、权属和法律复核证据。
