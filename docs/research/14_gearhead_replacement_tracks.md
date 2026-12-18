# Research 14 — Gearhead replacement tracks

_Date: 2026-07-13_

## Goal
Own the car glass without Google templates forever. “Replace gearhead” ≠ one magic commit.

## Factory display options

| Track | What it replaces | Status | Blocker |
|-------|------------------|--------|---------|
| **RIDE** | Google *chrome* on glass | Live DHU/car Surface + full Amni Dashboard | Host still gearhead for TLS |
| **OWN Wire** | Google *host* on phone | AOA+TLS reaches AuthComplete | **status=-3 cert/identity wall** (research 13) |

## Non-negotiables
- Do **not** ship stolen Google host certificates.
- Factory glass: RIDE until lab HU or legitimate host material.

## Autonomous pursue plan
1. **Keep RIDE production-usable** — `scripts/dhu_ride_verify.ps1` automates install + HU server + DHU + screenshots.
2. **OWN wire stays ready** — plain Auth + SD Request + ChannelOpen path.

## Success definition (M5)
Full Amni UI on **target glass** without Google map-list templates as the primary experience.
- Factory: RIDE surface path (gearhead underneath).
- Owned Android glass: native launcher.
- OWN video: only after AuthComplete status=0 (or lab HU).
