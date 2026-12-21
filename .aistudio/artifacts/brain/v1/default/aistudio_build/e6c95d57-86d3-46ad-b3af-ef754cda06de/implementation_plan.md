# Universal Liquid Glass Theme for Modal Sheets & Sheet Buttons

Every modal bottom sheet in Mulberry will get an enhanced, unmistakably translucent frosted Liquid Glass container (with subtle luminous internal depth so nested refraction stays vivid across all devices and themes), and every primary, secondary, outlined, and destructive button inside every modal sheet will be converted universally to tactile Liquid Glass buttons.

## User Review & Critical Decisions

> [!NOTE]
> **Continuing with your previously confirmed preference:** translucent frosted glass with crisp legibility across all 6 Mulberry themes, Microsoft Fluent icons everywhere (no emojis), and zero new or duplicate dependencies.

## 1. Overview & Core Concept

- **What It Does**:
  1. Upgrades the shared modal sheet surface so the glass sheen, specular rim highlight, and translucent depth read clearly across all 6 themes (Olded, Paper, Midnight, Forest, Espresso, Dusk) on both Android 12+ (with OS blur-behind) and older devices.
  2. Adds flexible Liquid Glass primary, secondary/outlined, and danger button slots to the design system and converts **every** modal sheet button (~35 buttons across all 13 sheet files) to real Liquid Glass refraction + spring-loaded tactile press + haptics.
  3. Brings interactive modal sheet option cards, preset chips, and prof-selector rows into the same unified Liquid Glass surface vocabulary.
- **Target Audience / Persona**: Mulberry students interacting with profile, library, book detail, desk planning, settings, reader, update, and tab-customization sheets.
- **Key Value**: Complete, unmistakable visual and tactile consistency between Mulberry's main screens, floating docks, modal sheets, and every button inside them.

## 2. User Experience & Visual Design

- **Key User Flows**:
  - Opening any modal sheet reveals a rounded frosted glass sheet with a luminous top-edge sheen, refined translucent rim border, subtle ambient inner tint gradient, and sleek glass drag handle.
  - Every action button inside the sheet (**Save**, **Edit Profile**, **Verify Code**, **Download to Shelf**, **Read Textbook**, **Update Now**, **Later**, **Cancel**, **Close**, **Delete**, **Apply**, **Reset**, etc.) renders as a real Liquid Glass button with vibrant lens refraction, edge highlight, soft elevation shadow, and bouncy spring press with haptics.
  - Disabled buttons stay clearly dimmed with reduced tint and no press bounce while preserving their glass silhouette.
  - Destructive buttons (such as delete/unbind confirmations) retain a clear translucent danger tint inside the same glass optical pipeline.
- **Visual Identity & Theme**:
  - *Sheet Glass*: Multi-layered translucent tint calibrated for crisp readability in both dark and light themes (`Olded`, `Paper`, `Midnight`, `Forest`, `Espresso`, `Dusk`), plus hardware blur-behind on Android 12+ and subtle ambient glass glow underneath nested controls so `Kyant0/AndroidLiquidGlass` refraction is visibly rich even when system cross-window blur is unavailable.
  - *Buttons*:
    - Primary actions → translucent primary-tinted glass (`PRIMARY` preset) with specular rim and soft accent shadow.
    - Secondary / Cancel / Close / Outlined actions → frosted tinted glass (`SECONDARY` preset) with crisp hairline rim highlight.
    - Destructive actions → translucent danger-tinted glass (`PRIMARY` preset with danger tint override).
    - Compact preset chips & sheet option tiles → `CHIP` / `CARD` glass presets with spring press.
  - *Special Sheet Preservation*: The **Update** sheet keeps its animated glowing top border layered seamlessly over the upgraded glass sheet.
- **Interactive Feedback & Motion**: Bouncy tactile spring compression (`0.94f`) and dual-stage haptic feedback on every sheet button, preserving all existing loading spinners, `testTag` identifiers, and 48dp minimum touch targets.

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Flexible slot-based Liquid Glass button primitives**
  - *Chosen Approach*: Add slot-based Liquid Glass button composables (`content: @Composable RowScope.() -> Unit`) alongside existing icon+label helpers so every sheet button—including spinners, dynamic text, and custom icons—upgrades cleanly without rewriting business logic or dropping accessibility tags.
  - *Why*: Covers all ~35 buttons universally while keeping code compact, consistent, and low-risk.
  - *Alternatives Considered*: Keeping plain Material `Button`/`OutlinedButton` and only changing colors — rejected because it loses real backdrop blur, lens refraction, specular rim highlights, and tactile Liquid Glass press physics.
- **Decision 2: Luminous ambient backing inside the shared sheet layer**
  - *Chosen Approach*: Paint a subtle theme-matched ambient gradient and top specular sheen inside the shared sheet's captured backdrop layer before composing child controls.
  - *Why*: Nested Liquid Glass buttons and cards sample this layer via `drawBackdrop`; giving it gentle tonal variation ensures real refraction and glass edge depth remain visible even on emulators/devices that disable cross-window blur.
- **Decision 3: Preserve existing sheet behavior & keyboard fixes**
  - *Chosen Approach*: Keep all sheet states, `testTag`s, navigation flows, the **Your Profile** IME/scroll fix, and the stabilized **Download** cancel button intact.

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

- **Architecture & Component Diagram**:

```text
┌──────────────────────────────────────────────────────────┐
│  Liquid Glass Design System Layer                        │
│  ┌────────────────────────────────────────────────────┐  │
│  │  LiquidGlassModalBottomSheet (upgraded optics)     │  │
│  │  • Translucent frosted tint + ambient inner sheen  │  │
│  │  • API 31+ cross-window hardware blur-behind       │  │
│  │  • Specular rim border + LiquidGlassDragHandle     │  │
│  │  • Scoped LayerBackdrop for nested refraction      │  │
│  └────────────────────────┬───────────────────────────┘  │
│                           │ contains                     │
│  ┌────────────────────────▼───────────────────────────┐  │
│  │  Universal Liquid Glass Button Primitives          │  │
│  │  • LiquidGlassPrimaryButton (slot + label/icon)    │  │
│  │  • LiquidGlassSecondaryButton (slot + label/icon)  │  │
│  │  • Danger tint support + enabled/disabled state    │  │
│  │  • Spring press + haptics + 48dp touch target      │  │
│  └────────────────────────┬───────────────────────────┘  │
└───────────────────────────┼──────────────────────────────┘
                            ▼
  Applied universally across ALL 13 modal sheet files:
  • User Profile & Prof Picker       • Library & Book Details
  • Schedule Session & Reminder      • Weekly Goal & Add to Desk
  • Desk Shelf Actions               • Settings Sheets
  • Reader TOC, More, Eye Relax,     • Customize Tabs, Update,
    & Thumbnails                       & Shared Book Actions
```

- **Data Model & State**: Zero data model or ViewModel changes; strictly UI/design-system layer upgrade.
- **Interactive Component & State Mapping**:
  - *Every sheet primary button* → `LiquidGlassPrimaryButton` preserving `onClick`, `enabled`, loading indicators, icons, and `testTag`.
  - *Every sheet secondary/outlined/cancel/close button* → `LiquidGlassSecondaryButton` preserving `onClick`, `enabled`, icons, and `testTag`.
  - *Every sheet destructive button* → `LiquidGlassPrimaryButton` with translucent danger tint override.
  - *Sheet option cards & preset pills* → `liquidGlass(CARD/CHIP)` + `liquidGlassPress` across Profile, Prof Selector, Weekly Goal presets, Reminder presets, and Reader sheets.
