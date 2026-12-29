# 📜 GIN-IP: Release Changelog

> **Project:** GIN-IP Android by Vladimir Bulantsev + AI  
> **Repository:** [GinCz/Android ↗](https://github.com/GinCz/Android/tree/main/GIN-IP)  
> **Author:** Vladimir Bulantsev ([GinCz ↗](https://github.com/GinCz))  
> **Scope:** Comprehensive version log for the network diagnostics, geolocation, and intelligent Speed Test utility.

---

## 🔬 Version History & Architecture Log

*(Click on any release header below to expand details)*

<details open>
<summary><b>🔥 Release v020 (2026-12-29) — VPN-Resilient Parallel IP/Geo Resolution & Server Fix [Current Release]</b></summary>
<br>

* **Key Capabilities & Fixes:**
  - **Root Cause Server Fix (`DE-222` & `RU-109`):** Added missing `?action=ip` JSON handler to `eco-seo.cz/ip/index.php` and `prodvig-saita.ru/ip/index.php` (previously returned full HTML page, causing `Gson` parse failure on every launch).
  - **Dedicated Fast IP Client:** Separate `OkHttpClient` with `connectTimeout=4s`, `readTimeout=4s`, `writeTimeout=4s`, hard `callTimeout=5s`, and `retryOnConnectionFailure=false` so blocked/throttled Russian or third-party VPN endpoints never stall `Detecting...`.
  - **Parallel Multi-Source Race:** Concurrently races `ip-api.com` (with `asname,reverse` fields), `ipwho.is`, `api.sypexgeo.net`, `https://eco-seo.cz/ip/?action=ip`, `https://prodvig-saita.ru/ip/?action=ip`, `api.ipify.org`, and `icanhazip.com` using an `AtomicInteger`-closed `Channel`, returning the first valid IP+Geo+ISP immediately.
  - **HTTPS `RU-109` Endpoint:** Switched `ServerNode.RU_109` and `SpeedTestEngine` from `http://` to `https://prodvig-saita.ru/ip` to eliminate the extra `301` redirect hop.
  - **UI & Lifecycle Hardening:** Added `ipGeoJob` cancellation on refresh/tab switch/destroy, `finally` guard on refresh button, strict IPv4/IPv6 validation, `Unavailable` / `Недоступно` fallback instead of misleading `127.0.0.1`, and dynamic footer version `BuildConfig.VERSION_NAME`.

</details>

<details>
<summary><b>🚀 Release v019 / v018 (2026-11-08) — Intelligent Speed Test with ISP Matching & Multi-Stream</b></summary>
<br>

* **Key Capabilities:**
  - **ISP Matching First:** Automatically resolves active carrier name and ASN (`INTERCONNECT s.r.o.`, `Vodafone`, `CETIN`, `O2`). When carrier test nodes are present, prioritizes on-net servers over overloaded third-party nodes.
  - **3-Position Target Node Selector:**
    - `⚡ AUTO (ISP)`: Dynamically selects nearest on-net carrier server to measure true connection tier bandwidth (default).
    - `🇪🇺 DE (222)`: Direct latency and throughput benchmark to private server in Germany (NetCup).
    - `🇷🇺 RU (109)`: Direct latency and throughput benchmark to private server in Russia (FastVDS Moscow).
  - **Top-5 Ping Race Fallback:** When no local on-net server is detected, executes multi-packet ICMP/HTTP ping race against 5 nearest hosts with auto-elimination of stalled nodes.
  - **Multi-Stream Progressive Download:** Progressively scales chunk sizes (4.4 MB to 24.1 MB) across concurrent threads to saturate high-speed Gigabit connections (up to 1 Gbps).
  - **Interface Update:** Subtitle telemetry displays active server and latency (`★ INTERCONNECT s.r.o. (Prague) — 2 ms`), with one-tap clipboard report export.

</details>

<details>
<summary><b>🚀 Release v017 (2026-10-18) — Footer Signature & Visual Polish</b></summary>
<br>

* **Key Capabilities:**
  - Clean sand-yellow signature text `VladiMIR+AI ||| v017` pinned to bottom edge.
  - Removed redundant border framing on footer button for a cleaner Android TV interface.

</details>

<details>
<summary><b>🚀 Release v016 (2026-10-14) — Dynamic Localization & City Deduplication</b></summary>
<br>

* **Key Capabilities:**
  - Instant live localization switching for interface labels and region names without app restart.
  - Resolved city name deduplication in geolocation strings.

</details>

<details>
<summary><b>🚀 Release v010 (2026-10-08) — Baseline Release of GIN-IP</b></summary>
<br>

* **Key Capabilities:**
  - Lightweight Material 3 UI with pure OLED dark theme.
  - Real-time display of local LAN/Wi-Fi IP, default gateway, and hardware MAC address.

</details>
