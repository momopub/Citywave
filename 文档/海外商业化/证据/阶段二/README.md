# 阶段二证据索引

采集日期：2026-11-20（Asia/Shanghai）  
范围：新加坡市场、内容/广播、隐私、版权、消费者/退款、Google Play 账号与 TV 要求、品牌/商标/域名  
性质：公开资料与查询时页面留存，不是法律意见、商标 clearance 或平台审核结果

本目录按“同一文件名主干保留页面、PDF、截图和抽取文本”的方式保存。优先引用官方页面或官方 PDF；`*.txt` 是从页面/PDF 抽取的检索和工作文本，遇到歧义应回看同名的 `.html`、`.pdf` 或 `.png`。页面是动态内容，只代表采集时状态。

`SHA256SUMS.txt` 记录生成本索引时除自身以外全部文件的 SHA-256，只证明之后可检查文件是否被替换或误改，不证明来源、真实性或权利状态。

## 1 关键证据

### 新加坡监管、内容与消费者

| 文件 | 用途 |
| --- | --- |
| `imda-tv-radio.txt`、`imda-tv-radio.pdf` | IMDA Television and Radio 页面；online radio 的 class licence/Internet Code 指引 |
| `imda-internet-code-of-practice.pdf`、`.pdf.txt` | Internet Code of Practice 原文 |
| `imda-content-code-ott-vod-niche.pdf`、`.pdf.txt` | OTT/VOD/Niche 内容准则 |
| `imda-content-code-radio-services.pdf`、`.pdf.txt` | 电台内容准则 |
| `sg-broadcasting-act.pdf`、`.pdf.txt` | Broadcasting Act 1994；服务定义和监管边界 |
| `sg-broadcasting-class-licence.pdf`、`.pdf.txt` | 广播 class licence 文本 |
| `ccs-consumer-protection.txt` | CCS 消费者保护说明 |
| `ccs-cpfta-overview.txt` | CPFTA 概览 |
| `ccs-legislation-guidelines.txt` | CCS 法规与指引入口 |

### 隐私与数据保护

| 文件 | 用途 |
| --- | --- |
| `pdpc-data-protection-obligations.txt` | PDPA 十项主要义务 |
| `pdpc-pdpa-overview-detail.txt` | PDPA 适用范围与关键定义 |
| `pdpc-data-breach.txt` | 数据泄露通知要求 |
| `pdpc-appoint-dpo.txt` | DPO 委任要求 |

### 版权与音乐权利

| 文件 | 用途 |
| --- | --- |
| `sg-copyright-act-2021.pdf`、`.pdf.txt` | Copyright Act 2021 原文；重点见第 61、120–121、146、190–191 条 |
| `ipos-copyright-factsheet-businesses.pdf`、`.pdf.txt` | IPOS 面向企业的版权说明 |
| `musicrights.sg.txt`、`iprs-home.txt`、`rias.org.sg.txt` | 新加坡音乐权利组织公开入口；仅作后续授权路径线索，不代表已授权 |

### Google Play、账号、付款与 TV

| 文件 | 用途 |
| --- | --- |
| `gp-developer-program-policy.txt` | 开发者计划政策、隐私/Data safety/IP 等基础要求 |
| `gp-user-data-policy.txt` | 用户数据与隐私政策要求 |
| `gp-required-info.txt` | 开发者账号所需信息 |
| `gp-org-verification-guide.txt` | 组织账号验证流程 |
| `gp-acceptable-documents-cn.txt` | 中国主体可接受的组织文件 |
| `gp-verify-identity.txt`、`gp-verify-website.txt` | 身份和网站验证 |
| `gp-supported-locations.txt` | 开发者/商户支持地区 |
| `gp-registration-fee.txt` | 注册费用 |
| `gp-wire-payouts.txt`、`gp-order-processing-payouts.txt` | 电汇结算与订单处理 |
| `gp-service-fees.txt`、`gp-tax-vat.txt` | 服务费与新加坡 GST |
| `gp-payments-policy.txt`、`gp-one-time-products.txt` | Google Play Billing 与一次性商品 |
| `gp-manage-refunds.txt`、`gp-user-refunds.txt`、`gp-refund-protection-chargeback.txt` | 退款与 chargeback |
| `gp-testing-requirements.txt` | 新个人账号测试要求 |
| `gp-tv-requirements.txt`、`gp-tv-quality.txt`、`android-tv-quality.txt` | Google TV 上架和质量要求 |
| `gp-technical-quality.txt`、`gp-multiplatform-quality.txt`、`gp-target-api.txt` | 技术质量、目标 API 和多平台要求 |

### 品牌、商标与域名

| 文件 | 用途 |
| --- | --- |
| `gplay-search-citywave.txt` | Google Play 新加坡站 `citywave` 搜索结果 |
| `gplay-citywaveradio-detail.txt` | 同名同类 `CityWave Radio` 详情 |
| `citywaveradio-site.txt` | `citywaveradio.com` 在线电台页面 |
| `wipo-search-citywave.txt` | WIPO 精确检索当前可见的 5 条结果 |
| `euipo-citywave-017995633.txt` | EUIPO `017995633` 详情（类别 25/28/41） |
| `citywave-de-site.txt` | `citywave.de` 的 standing-wave 业务与品牌使用 |
| `domain-whois.txt` | 主要域名 WHOIS 摘要 |
| `rdap-citywave.app.json` | `citywave.app` RDAP |
| `rdap-citywave.sg.json`、`rdap-citywave.tv.json` | RDAP 返回 404 的原始响应；不等于域名可用 |
| `appstore-sg-citywave.json` | App Store 新加坡站搜索结果 |

## 2 取证方法与限制

1. IMDA 部分页面存在 WAF/自动化访问限制；官方 PDF 和页面文本已分别保存，但 `.txt` 只用于检索，关键条款应回看 PDF。
2. IPOS Digital Hub 在自动化会话中触发 reCAPTCHA。`ipos-search-citywave.txt` 和 `ipos-tm-search-citywave.txt` 只证明检索入口和阻塞状态，不能证明新加坡没有相同商标。
3. WIPO 页面首次加载曾显示 internal error；重新执行精确检索后显示 5 条结果、Page 1 / 1。`wipo-search-citywave.txt` 只记录结果列表，未逐件展开全部详情。
4. 下列文件是抓取失败、空文件或非目标页面，不应用作事实来源：`23c676b08bf7fc83092e2c35c2fc36ae.html`、`49c38e45b0a4c6ea4afaf659ad8db01b.html`、`8a0d907dd6f5251e7ad27cb453bdaba9.html`、`bing-search-citywave-trademark.txt`、`wipo-branddb-citywave.txt`。保留它们只为说明失败过程，不补造内容。
5. Google Play、App Store、WIPO、EUIPO、WHOIS/RDAP 结果会随地区、时间和页面状态变化；不能把一次查询当成永久状态。
6. RDAP/WHOIS 的 404 或“未匹配”不等于域名可注册、可使用或不侵犯他人权利。
7. 本目录没有取得律师意见、平台书面确认、商标注册检索报告、授权函或付款/账号注册结果。

## 3 复核顺序

1. 先看 `15-阶段二汇总.md`、`16-阶段二交接记录.md` 了解状态和未决事项。
2. 查具体结论时，以对应专项 Markdown 的章节为主，再打开这里列出的原始页面/PDF。
3. 任何涉及是否可发行、是否侵权、是否需牌照或是否可收费的判断，仍以 D08/D09/D10 等负责人决定和外部专业意见为准。

在工作区根目录校验证据文件：

```sh
shasum -a 256 -c 文档/海外商业化/证据/阶段二/SHA256SUMS.txt
```
