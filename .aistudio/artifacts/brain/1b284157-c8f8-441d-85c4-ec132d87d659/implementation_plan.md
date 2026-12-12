# Imperium Voxel: Native 3D Freeciv Client & Embedded Android Server

A mobile-first 3D Android client for Freeciv powered by the **official upstream Freeciv C server (`3.2.7`, tag `R3_2_7` from `github.com/freeciv/freeciv`)** compiled natively for Android via NDK, paired with a dual-protocol client supporting both **latest stable standard Freeciv TCP servers** and **Freeciv-web WebSocket/JSON servers**. The user interface combines Freeciv-Go inspired adaptive mobile ergonomics, a classical marble, gold, and crimson banner aesthetic, and a pure native Kotlin OpenGL ES 3.0 isometric voxel renderer faithfully portraying all 19 terrain tiles, 23 improvements, and 51 units from the reference HTML studio.

---

### User Review & Critical Decisions

> [!IMPORTANT]
> This revised plan replaces the custom Kotlin game simulation with the **official upstream Freeciv `3.2.7` C server** compiled natively for Android, and implements a **pure UI/network client** compatible with both **standard Freeciv (`3.2.x`)** and **Freeciv-web** multiplayer servers.

- **Confirmed Decision 1 — Official Upstream Freeciv Server Built for Android**: Instead of re-implementing Freeciv rules in Kotlin, the app compiles the real C server (`common/`, `utility/`, `ai/`, `server/`) from upstream `freeciv/freeciv` (`R3_2_7`, latest stable 3.2.7) as an Android NDK native shared library (`libfreeciv_server.so`) bundled with official rulesets (`classic`, `civ2civ3`, `sandbox`, nations), running on a managed background thread with localhost TCP + server command pipe.
- **Confirmed Decision 2 — Dual-Protocol Multiplayer & Solo Client**: The Android app acts strictly as a native client connecting over **standard Freeciv 3.2.x binary TCP packets** (to the embedded local `freeciv-server` on `127.0.0.1:5556` or any remote Freeciv 3.2.x server / `meta.freeciv.org` listing) AND over **Freeciv-web WebSocket JSON packets** (`ws://`/`wss://` via OkHttp) for latest stable Freeciv-web servers.
- **Confirmed Decision 3 — Pure Native Kotlin OpenGL ES 3.0 Voxel Renderer**: All 19 voxel terrain biomes, 23 Freeciv extras, 51 voxel units, Trident edge blending (`None` / `Bool` / `Full` + feather radius), and ambient animations (water ripples, waterwheels, rotors) are built in Kotlin and rendered natively in `GLSurfaceView`.
- **Confirmed Decision 4 — Classical Architecture Theme & Adaptive Layouts**: Travertine marble panels, burnished gold accents, imperial crimson banners, and `Cinzel` + `Plus Jakarta Sans` + `JetBrains Mono` typography adapt fluidly across portrait phones, landscape phones, and tablets.

---

### 1. Overview & Core Concept

- **What It Does**: Lets players launch authentic single-player Freeciv games backed by the genuine C `freeciv-server` running locally on Android, or join live multiplayer games on external standard Freeciv `3.2.x` servers and Freeciv-web servers—all rendered through a crisp 3D isometric voxel world and touch-optimized mobile HUD.
- **Target Audience / Persona**: Freeciv veterans wanting 100% ruleset/AI/savegame parity on mobile, multiplayer players connecting to public or private Freeciv / Freeciv-web servers, and 4X strategy fans drawn to tactile voxel dioramas.
- **Key Value**: True upstream Freeciv compatibility (rulesets, AI behavior, diplomacy, combat math, savegames, and multiplayer protocol fidelity) wrapped in a responsive, touch-first 3D Android experience.

---

### 2. User Experience & Visual Design

#### Key User Flows
1. **Imperial Forum (Start, Solo Setup & Server Browser)**:
   - Opens on a rotating live 3D OpenGL ES voxel diorama behind a classical marble portico header.
   - **Local Solo Game (Embedded `freeciv-server`)**: Choose ruleset (`civ2civ3`, `classic`, `sandbox`), map size, topology, AI count, difficulty, and nation, or load a saved `.sav` game from internal storage. Launches the native C `freeciv-server` on a local port, auto-connects the client via TCP, issues `/create` & `/start` commands, and enters the map.
   - **Multiplayer Lobby (Standard & Freeciv-Web)**:
     - Queries `meta.freeciv.org` for live standard Freeciv `3.2.x` TCP games and supports Freeciv-web server/proxy endpoints.
     - Allows saving custom server bookmarks (Host, Port, Protocol Mode: `Standard TCP 3.2.x` or `Freeciv-Web WebSocket`, Player Name) in local Room persistence.
     - Pre-game **Staging Room** displays connected players, nation selection dialog, server chat/console (`/set`, `/list`, `/start`), and Ready toggle.
2. **Primary 3D World Map & Freeciv-Go Tactical HUD**:
   - **Native OpenGL ES 3.0 Canvas**: Pinch-to-zoom, one-finger pan, two-finger orbit/tilt, and raycast tap-to-select tiles, units, and cities. Server terrain/extra/ownership updates automatically map to the 19 voxel tile types (with cities visually upgrading grassland/plains into Ancient, Medieval, or Modern Metropolis tiles and irrigated/farmed plains into Homestead/Watermill/Red Barn variants) and dynamically re-blend Trident edges.
   - **Top Imperial Banner Bar**: Nation crest & government badge, Turn & Year, Gold treasury + net/turn, Science research progress bar, Tax/Luxury/Science rates pill, and quick triggers for Tech Tree, Nations/Diplomacy, Messages/Chat, and Server Console/Menu.
   - **Interactive Minimap & Fog of War**: Corner minimap showing explored vs. fogged vs. unexplored tiles, national borders, and viewport box; tap anywhere to jump camera.
   - **Bottom Command Pedestal & End Turn Seal**: Contextual crimson-and-gold order buttons for the selected unit (Move/Goto, Attack, Fortify, Sentry, Build City, Road, Railroad, Irrigation, Mine, Fortress, Airbase, Pillage, Disband, Wake/Skip), Next Idle Unit button, and gilded **Turn Done** button synced directly with server turn packets.
3. **City Dialog (Classical Curia Sheet)**:
   - Opens when tapping any owned city (or side pane on landscape/tablets):
     - **Overview**: Population, Food Granary, Shield Box, Trade/Gold/Luxury/Science yields, Citizen mood strip, and Garrisoned/Supported units.
     - **Citizens & Radius Map**: Interactive 5×5 city-radius voxel tile selector dispatching citizen-work/specialist packets to the server.
     - **Production Queue & Gold Buy**: Browse unlocked units, buildings, and wonders from server ruleset packets; change production, manage worklist, or rush-buy with gold.
4. **Tech Tree, Diplomacy & Server Console**:
   - **Research Sheet**: Era-grouped tech dependency graph populated from server `RULESET_TECH` packets, allowing selection of current research & long-term tech goal.
   - **Nations & Diplomacy**: Lists all players/AI nations from server player packets with scores, embassy status, treaty proposals (Ceasefire, Peace, Alliance, Shared Vision), and War declarations.
   - **Server Console & Chat**: Real-time chat and `/` command input routed to the connected Freeciv server (`GAME_START`, `/save`, `/set`, player chat).
5. **Voxel Codex**: Accessible from the Forum to inspect all 19 tiles, 23 extras, and 51 units in 3D solo/grid/random-map view with live Trident blending controls.

#### Visual Identity & Theme
- **Aesthetic Direction**: *Classical Roman & Hellenistic Civic Architecture* — warm travertine marble cards, carved stone hairlines, burnished gold filigree, and imperial crimson banners.
- **Color Palette & Mood**:
  - *Marble Surfaces*: Warm Travertine (`#F5EFE6`), Polished Alabaster (`#FBF8F3`), Carved Stone (`#D8CEBE`), Obsidian Slate (`#1E1B18`) for dark translucent HUD overlays.
  - *Imperial Crimson Banners*: Tyrian Red (`#8E1B22`), Terracotta Crimson (`#B22A2F`), Soft Banner Tint (`#F4DFDF`).
  - *Gold Accents*: Burnished Gold (`#C89D28`), Laurel Gold (`#E5B94C`), Antique Bronze (`#7D5E2A`).
- **Typography**: `Cinzel` (serif display for city/nation/header banners), `Plus Jakarta Sans` (UI body & controls), `JetBrains Mono` (coords, gold/turn telemetry, server logs).
- **Adaptive Portrait & Landscape Layouts**:
  - *Portrait (`Compact`)*: Slim top imperial banner, collapsible corner minimap, full-bleed 3D canvas, bottom unit command bar + Turn Done seal, modal bottom sheets (`navigationBarsPadding` + `safeDrawing` compliant).
  - *Landscape / Tablet (`Medium` & `Expanded`)*: Left vertical crimson/marble rail with docked minimap and selected tile/unit card, top telemetry bar, wide 3D viewport, and side-by-side split panes inside City Dialog and Lobby.

---

### 3. Key Product Decisions & Trade-Offs

- **Decision 1 — Native Android Build of Upstream `freeciv-server` (`R3_2_7`)**
  - *Chosen Approach*: Bundle and cross-compile the official `freeciv/freeciv` `R3_2_7` C source (`utility/`, `common/`, `ai/`, `server/`, plus generated packet/specenum headers and bundled `sqlite3` amalgamation + NDK `zlib` + Android HTTP/ICU shims) via CMake & Android NDK into `libfreeciv_server.so`, packaged alongside official `data/` rulesets.
  - *Why*: Delivers authentic Freeciv 3.2.7 gameplay, AI, rulesets, and savegames directly on Android without maintaining a fragile custom rules re-implementation, while complying with Android's W^X execution rules by running via JNI on a dedicated native thread.
  - *Alternatives Considered*: Invoking an external Termux binary is unsuitable for standalone APKs; writing a custom Kotlin 4X engine was rejected per user feedback to use the real upstream server.
- **Decision 2 — Native Packet Codec & Dual Client Transport (`3.2.x` Binary TCP + Freeciv-Web JSON WebSocket)**
  - *Chosen Approach*: Implement a `FreecivTransport` abstraction with two real protocol backends:
    1. **Standard TCP Binary Client (`3.2.x`)**: Uses Freeciv `R3_2_7`'s `common/networking/` packet layer (compiled cleanly into `libfreeciv_client_net.so` via JNI or driven directly from `R3_2_7/common/networking/packets.def`) over TCP sockets (default port `5556`) so binary deltas, compression, capability negotiation (`+Freeciv-3.2-network`), and packet framing match upstream `3.2.7` bit-for-bit.
    2. **Freeciv-Web WebSocket Client**: Uses OkHttp `WebSocket` speaking JSON-encoded Freeciv packets (`pid` + JSON fields) compatible with `freeciv-web` / `freeciv-proxy` endpoints and HTTP metaserver endpoints.
  - *Why*: Leveraging upstream `R3_2_7`'s own C networking packet marshaling for standard TCP eliminates hand-coded binary packet drift, while OkHttp WebSockets handle `freeciv-web` cleanly.
- **Decision 3 — Pure Native Kotlin OpenGL ES 3.0 Voxel Renderer**
  - *Chosen Approach*: Native `GLSurfaceView` renderer with batched voxel buffers for all 19 terrains, 23 improvements, 51 units, Trident edge blending, fog-of-war tinting, and animated water/waterwheels/rotors.
  - *Why*: Maximum GPU throughput, native touch gesture responsiveness, and exact fidelity to the provided HTML voxel art.
- **Decision 4 — Local Room Persistence for Server Bookmarks & Local Save Metadata**
  - *Chosen Approach*: Store saved server profiles, recent connections, and local `.sav` campaign metadata in Room via Repository + `StateFlow`; actual game saves are written by `freeciv-server` into app internal storage.

---

### 4. Technical Architecture & Data Strategy *(Technical Reference)*

#### Architecture & Component Diagram

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                   Jetpack Compose Adaptive Client UI                        │
│  ┌──────────────┐  ┌─────────────────────────┐  ┌────────────────────────┐  │
│  │ Imperial     │  │  Tactical Map HUD       │  │ Curia Modal / Split    │  │
│  │ Forum &      │  │ (Top Bar, Minimap,      │  │ Sheets (City, Tech,    │  │
│  │ Lobby        │  │  Unit Orders, Turn Done)│  │  Diplomacy, Console)   │  │
│  └──────┬───────┘  └────────────┬────────────┘  └───────────┬────────────┘  │
└─────────┼───────────────────────┼───────────────────────────┼───────────────┘
          │                       │ StateFlow / Client Actions│
          ▼                       ▼                           ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                   FreecivClientViewModel (Pure Client Coordinator)          │
│   • ClientGameState (Map, Rulesets, Players, Units, Cities, Techs, Chat)    │
│   • Maps server terrain/extra/city state -> 19 Voxel Biomes + 51 Units      │
└──────────────────────────┬───────────────────────────┬──────────────────────┘
                           │                           │
         ┌─────────────────▼───────────┐   ┌───────────▼─────────────────┐
         │  Standard Freeciv 3.2.x     │   │  Freeciv-Web Client         │
         │  TCP Binary Transport       │   │  (OkHttp WebSocket + JSON)  │
         │  (JNI packet codec from     │   │  • ws:// / wss:// proxy     │
         │   R3_2_7 common/networking) │   │  • Freeciv-web metaserver   │
         └──────────┬──────────────────┘   └───────────┬─────────────────┘
                    │ 127.0.0.1:5556 (Local)           │
                    │ or Remote Host:5556              │ Remote Web Proxy
         ┌──────────▼──────────────────┐               ▼
         │  Embedded Freeciv Server    │      External Freeciv / Freeciv-Web
         │  (libfreeciv_server.so)     │      Multiplayer Servers
         │  • Upstream R3_2_7 C Source │
         │  • Official data/ Rulesets  │
         │  • Local .sav Storage       │
         └─────────────────────────────┘
                    │
                    ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                  Native OpenGL ES 3.0 Voxel Renderer                        │
│  • 19 Terrains + Trident Blending + 23 Extras + 51 Units + Fog/Borders      │
│  • Raycast Tile Picking + Smooth Camera Orbit/Zoom/Pan                      │
└─────────────────────────────────────────────────────────────────────────────┘
                    │
                    ▼
┌─────────────────────────────────────────────────────────────────────────────┐
│                  Room Persistence (Server Bookmarks & Saves)                │
└─────────────────────────────────────────────────────────────────────────────┘
```

#### Data Model & State
- **Client Game Mirror (`ClientGameState`)**: Pure client-side projection populated exclusively by server packets (whether from the embedded local `freeciv-server` or a remote multiplayer server):
  - `MapInfo` (`xsize`, `ysize`, `topology_id`) and `TileState` array (server terrain ID, extra flags, city ID, owner player ID, visibility `UNKNOWN`/`FOGGED`/`KNOWN`, mapped to one of the 19 voxel tile presets + 23 voxel extras).
  - `RulesetCatalog`: Dynamically populated from `RULESET_TERRAIN`, `RULESET_UNIT`, `RULESET_BUILDING`, `RULESET_TECH`, `RULESET_NATION`, and `RULESET_GOVERNMENT` packets sent on server connect (with icons/3D model bindings mapped to the 51 voxel units and 23 extras).
  - `PlayerState`, `CityState`, `UnitState`, `DiplomacyState`, `MessageLogEntry`, and `ConnectionPhase` (`DISCONNECTED`, `CONNECTING`, `PREGAME_LOBBY`, `RUNNING`, `ERROR`).
- **Embedded Server Manager (`EmbeddedServerController`)**: Controls lifecycle of `libfreeciv_server.so` (`startServer(port, ruleset, saveFile)`, `sendCommand(cmd)`, `stopServer()`, `ServerStatus` + console output stream).

#### Interactive Component & State Mapping
- **3D Map Viewport (`FreecivGLSurfaceView`)**: Incremental tile-mesh invalidation on `PACKET_TILE_INFO`, `PACKET_CITY_INFO`, and `PACKET_UNIT_INFO` deltas; raycast tap resolves `(tileX, tileY)` and dispatches `selectTile`, `selectUnit`, `openCity`, or `requestUnitMove` / `requestUnitAction` packets to the active transport.
- **Standard TCP & Freeciv-Web Packet Sync**: Outgoing user actions (`Turn Done`, `Unit Move`, `Found City`, `City Change Production`, `City Buy`, `Set Research`, `Set Tax Rates`, `Diplomacy Pact`, `Chat/Command`) serialize into the exact active wire format (3.2.x binary packet via JNI `common/networking` or JSON WebSocket frame) and never mutate authoritative game state locally until server confirmation packets arrive.
- **Server Browser & Embedded Host Launcher**: Fetches live `https://meta.freeciv.org/metaserver.php` server entries, tests reachability, manages Room-persisted server bookmarks, and provides one-tap **Host Local Game** (launching `libfreeciv_server.so` and connecting automatically) or **Join Multiplayer Server**.
