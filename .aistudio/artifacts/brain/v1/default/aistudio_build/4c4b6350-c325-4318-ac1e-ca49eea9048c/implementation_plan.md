# Explore Tab — Productive Refreshment & Discovery

Add a new **Explore** tab to Mulberry positioned between **Library** and **Settings** by default. While its content library is being built, the tab showcases a calm orbital knowledge-nodes animation, a clear coming-soon note, and preview cards outlining the upcoming pillars (Research, Articles, Simulations, and Productive Breaks).

## User Review & Critical Decisions

> [!IMPORTANT] All primary design choices from the clarification phase are locked in below. Review and approve to begin building.

- **Confirmed Decision 1 — Default Placement**: Explore sits between **Library** and **Settings** (`Desk · Library · Explore · Settings`) in both the floating bottom dock and the landscape navigation rail.
- **Confirmed Decision 2 — Hero Animation**: An orbital knowledge-nodes animation built natively with Compose Canvas — concentric translucent orbits, softly glowing primary/accent node satellites, a pulsing compass core, and subtle orbital motion adapted to all 6 Mulberry themes.
- **Confirmed Decision 3 — Screen Content**: Hero orbital animation + clean "Coming soon" status badge and note + non-interactive preview cards describing the four upcoming pillars (*Latest Research*, *Curated Articles*, *Interactive Simulations*, and *Productive Refreshment*), clearly marked as upcoming so there are no dead-end buttons.
- **Confirmed Decision 4 — Iconography**: Microsoft Fluent Compass icons (`CompassNorthwest24Regular` / `CompassNorthwest24Filled`) for the tab, plus existing Microsoft Fluent icons for pillar cards. Zero emojis anywhere in the UI.
- **Recommended Default — Existing User Tab Order**: For installs that already saved a custom 3-tab order, Explore is inserted right before Settings (or immediately after Library if Settings was reordered), while still respecting any future reordering or hiding in *Customize Navigation*.

---

## 1. Overview & Core Concept

- **What It Does**: Introduces **Explore** as Mulberry's fourth top-level destination — a quiet space reserved for productive refreshment between deep study sessions, reading the latest research work, exploring articles, and interacting with visual simulations.
- **Target Audience / Persona**: Students and self-directed learners using Mulberry who want a calm, distraction-free break space integrated right beside their Library and Study Desk.
- **Key Value**: Establishes the navigation footprint and visual identity of Explore early without adding clutter, dead controls, or extra libraries, while giving users a refined, theme-aware experience the moment they tap it.

---

## 2. User Experience & Visual Design

### Key User Flows
1. **Tab Discovery (Portrait & Landscape)**: Opening Mulberry displays four tabs in order — **Desk · Library · Explore · Settings** — inside the floating liquid-glass bottom dock on phones and the vertical floating navigation rail on tablets/landscape.
2. **Entering Explore**: Tapping the Compass tab smoothly glides the elastic liquid-glass pill into place and reveals the Explore screen with a calm fade-and-rise motion.
3. **Observing the Experience**: Users see:
   - A clean top header ("Explore") paired with a subtle translucent "Coming soon" pill badge.
   - The **Orbital Knowledge Nodes** hero animation gently revolving around a central Fluent Compass emblem.
   - A concise editorial note explaining what Explore is for ("A calm corner for productive refreshment — reading the latest research, exploring articles, browsing simulations, and more.").
   - A responsive grid/list of **four upcoming pillar preview cards** (each with a Microsoft Fluent icon badge, title, short one-line description, and subtle "Upcoming" tag).
4. **Adaptive Layout**: On compact screens the hero sits above a single-column or 2-column pillar grid with generous bottom padding so nothing hides under the floating dock; on medium/expanded screens it balances cleanly with a max content width (`600.dp`–`720.dp`) or side-by-side hero and pillar layout.
5. **Tab Customization & Back Navigation**: Long-pressing any tab opens *Customize Navigation*, where Explore can be reordered or toggled hidden/visible (Library remains locked as the required anchor). Pressing system Back on Explore returns to Desk, matching the existing root navigation behavior.

### Visual Identity & Theme
- **Aesthetic Direction**: Calm editorial glass — airy spacing, delicate orbital geometry, frosted liquid-glass surfaces, and zero visual noise.
- **Color Palette & Mood**: Fully bound to Mulberry's 6 palettes via `LocalMulberryColors` and `MaterialTheme.colorScheme`:
  - Background uses `colors.backgroundGradient` (with subtle radial aura behind the orbital canvas).
  - Orbital rings and connector arcs use `colors.borderSubtle` and `colors.primary` at low alpha for crisp readability in both light themes (*Olded*, *Paper*) and dark themes (*Midnight*, *Forest*, *Espresso*, *Dusk*).
  - Nodes and core emblem use `colors.primary`, `colors.surfaceTint`, and semantic accents (`accentSuccess`, `accentWarning`, `SemanticColors.Sync`) tinted harmoniously with theme contrast.
  - Pillar preview cards use `colors.surfaceCard` with thin `colors.borderSubtle` borders and frosted depth.
- **Typography & Hierarchy**: Reuses Mulberry's already-bundled **Poppins** (headings, badge accents, orbital/section titles) and **Inter** (body copy, coming-soon note, pillar descriptions) with `sp` scaling and comfortable line height.
- **Component Styling & Layout**: Matches the existing floating dock, `LiquidGlass` surface feel, rounded card geometry (`16.dp`–`24.dp`), and `48.dp+` minimum touch targets on every tab and interactive control. Zero hardcoded emojis; strictly Microsoft Fluent 24dp Regular/Filled icons.

### Interactive Feedback & Motion
- **Continuous Orbital Animation**: Driven by a single `rememberInfiniteTransition` (zero extra animation dependencies) with smooth linear orbital rotation for three tilted/concentric tracks, gentle counter-rotation on select satellite nodes, subtle node-to-core hairline resonance, and a slow breathing scale/glow on the central compass ring.
- **Low-Power / Clean Performance**: Drawn inside a self-contained Compose `Canvas` using `DrawScope` dimensions (`size.width`, `size.height`) for crisp scaling on every screen size and orientation with no allocations inside the draw loop.
- **Staggered Reveal**: Coming-soon copy and pillar cards settle in with subtle `AnimatedVisibility` transitions under 300ms when visiting the screen.
- **Dock & Rail Sync**: Selecting Explore triggers the existing elastic spring-stretch pill transition and dual-stage haptic feedback on both horizontal and vertical docks.

---

## 3. Key Product Decisions & Trade-Offs

- **Decision 1 — Pure Native Compose Canvas Animation**
  - *Chosen Approach*: Build the orbital knowledge-nodes animation directly with Jetpack Compose `Canvas` + `rememberInfiniteTransition`.
  - *Why*: Adapts instantaneously to all 6 Mulberry themes, stays razor-sharp at any DPI/window size, adds zero APK bloat, and avoids duplicating or adding third-party animation dependencies.
  - *Alternatives Considered*: Lottie/JSON animation files (adds a new dependency and requires hardcoding/patching colors for 6 themes) or static generated artwork (doesn't animate smoothly).

- **Decision 2 — Preview Cards Without Dead Actions**
  - *Chosen Approach*: Render the four pillar cards as clean informational preview cards (no clickable navigation or fake "Notify me" buttons).
  - *Why*: Delivers the visual depth and clarity the user requested while honoring the no-dead-end-UI rule since no backend feed or notification subscription exists yet for Explore.
  - *Alternatives Considered*: Fake notification toggles or empty modal dialogs (misleading to users).

- **Decision 3 — Full Cross-App Navigation Synchronization**
  - *Chosen Approach*: Update every navigation surface and state mapper in lockstep — enum definitions, default tab ordering, persisted-tab migration for existing installs, portrait bottom bar, landscape navigation rail, deep-link routing, and tab customization live preview.
  - *Why*: Prevents mismatches between portrait/landscape modes, keeps *Customize Navigation* accurate with 4 tabs, and ensures existing users see Explore in the intended slot without losing their app state.

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram

```text
┌────────────────────────────────────────────────────────────────┐
│                        App State Layer                         │
│  MulberryViewModel                                             │
│  • tabConfigs (persisted order + visibility, migrates EXPLORE) │
│  • visibleTabs (Flow<List<MulberryTab>>)                       │
│  • currentTab (Flow<MulberryTab>)                              │
└──────────────────────────────┬─────────────────────────────────┘
                               │
                               ▼
┌────────────────────────────────────────────────────────────────┐
│                     Navigation & Shell                         │
│  MainActivity                                                  │
│  • Deep-link router ("explore" → EXPLORE)                      │
│  • HorizontalPager (Desk · Library · Explore · Settings)       │
│  • BackHandler (returns non-Desk root tabs to Desk)            │
│                                                                │
│  ┌────────────────────────┐   ┌──────────────────────────────┐ │
│  │ ElasticGlassBottomBar  │   │ MulberryNavigationRail       │ │
│  │ (Portrait, 4-tab fit)  │   │ (Landscape/Tablet, tall pill)│ │
│  └───────────┬────────────┘   └──────────────┬───────────────┘ │
│              └──────────────┬────────────────┘                 │
│                             ▼                                  │
│                  CustomizeTabsSheet                            │
│          (Live 4-tab preview, drag reorder, toggle)            │
└─────────────────────────────┬──────────────────────────────────┘
                              │
                              ▼
┌────────────────────────────────────────────────────────────────┐
│                       ExploreScreen                            │
│  • Header ("Explore" + "Coming soon" pill badge)               │
│  • OrbitalKnowledgeAnimation (Canvas + InfiniteTransition)     │
│    - 3 concentric orbital paths & subtle radial glow           │
│    - 4 orbiting Fluent-themed nodes (Research, Articles,       │
│      Simulations, Breaks) + breathing Compass core             │
│  • Coming Soon Editorial Note                                  │
│  • Upcoming Pillars Preview Grid (4 informational cards)       │
└────────────────────────────────────────────────────────────────┘
```

### Data Model & State
- **Tab Registry**: Adds `EXPLORE` to both `MulberryTab` and `DeskTab` between `LIBRARY` and `SETTINGS`, with `testTag = "nav_tab_explore"`, `title = "Explore"`, and Microsoft Fluent Compass regular/filled icons.
- **Default Configs**: `DEFAULT_TAB_CONFIGS` becomes `[DESK, LIBRARY, EXPLORE, SETTINGS]`, all visible by default.
- **Migration Safety**: When loading saved `nav_tab_configs` that do not yet contain `EXPLORE`, insert `EXPLORE` immediately before `SETTINGS` (or directly after `LIBRARY` if `SETTINGS` appears earlier), preserving the user's existing visibility and order choices for the other tabs.
- **Static Pillar Metadata**: A small immutable list of the 4 upcoming pillar descriptors (title, short description, Microsoft Fluent icon reference, accent slot mapped to theme colors). No new database tables, Room migrations, or network dependencies required.
- **Zero New Dependencies**: Everything uses existing Jetpack Compose, Material 3, Foundation Canvas/Animation, and the existing bundled Poppins/Inter fonts and `FluentIcons` registry.

### Interactive Component & State Mapping
- **Bottom Dock & Side Rail**: Each renders `activeTabs` dynamically, selects `CompassNorthwest24Filled` / `CompassNorthwest24Regular` for Explore, adjusts rail min/max height slightly for 4 comfortable `48.dp+` items, and adjusts dock label spacing so all 4 tabs stay crisp on narrow handheld widths without overflow or clipping.
- **Customize Navigation Sheet**: Automatically includes Explore in both the reorderable list and live preview bar; users can drag to reorder or toggle visibility (with the existing rule requiring Library locked and at least 2 visible tabs).
- **Deep Link & Back Handling**: Adds an `"explore"` destination match in intent routing; pressing Back while on Explore delegates to the existing return-to-Desk handler.
- **Strings & Accessibility**: Adds descriptive string resources for Explore title, badge, coming-soon message, pillar titles/descriptions, and non-null icon content descriptions plus `snake_case` Compose `testTag` modifiers (`explore_screen`, `explore_orbital_animation`, `explore_coming_soon_badge`, `explore_pillar_card_<id>`, `nav_tab_explore`).

### Cross-App Verification Checklist
- Confirm every `when` expression over `MulberryTab` and `DeskTab` handles `EXPLORE` exhaustively.
- Confirm both portrait (`ElasticGlassBottomBar`) and landscape (`MulberryNavigationRail`) stay visually balanced and respect system bar insets.
- Confirm theme switching across all 6 palettes cleanly updates orbital glow, paths, node fills, and card surfaces.
- Confirm zero emojis and zero duplicate Gradle dependencies are introduced.
- Verify with a full app build (`compile_applet`).
