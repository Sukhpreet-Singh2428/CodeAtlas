---
name: "CodeAtlas Design System"
description: "An editorial, warm-neutral, typography-driven design system for CodeAtlas, a Codebase Intelligence & Dependency Impact Analyzer."
---

# CodeAtlas Design System

## Overview

CodeAtlas is a Codebase Intelligence & Dependency Impact Analyzer built for software engineers, architects, and maintainers of medium-to-large JavaScript and TypeScript codebases. The visual language pairs the calm, editorial clarity of **Newsreader** and **Inter** with the technical precision of **JetBrains Mono** on warm ivory and deep charcoal surfaces.

- **Brand Personality:** Calm, precise, editorial, and deeply technical—never loud, neon, or template-generic.
- **Design Style:** Editorial Minimalism & Modern Developer Craft. Hierarchy is achieved through refined typography, generous whitespace, subtle warm borders (`1px`), and disciplined use of a muted terracotta primary accent (`#C8795B` / `#904C31`) and muted sage secondary accent (`#879682`).
- **Visual Restraint:** No excessive gradients, no glassmorphism or backdrop blurs, no neon glows, no decorative illustrations, and no redundant card walls. Every pixel serves comprehension of code structure and dependency impact.

## Colors

The palette is anchored in warm ivory (`#F7F6F2`) and crisp white (`#FFFFFF`) surfaces for light mode, paired with deep warm charcoal (`#171714` / `#1F1F1B`) for dark mode. Text uses deep charcoal (`#242522`) and muted warm grey (`#5F5F58` / `#77766F`) to maintain effortless reading during long engineering sessions.

- **Terracotta (`#C8795B`) & Primary (`#904C31`):** Used strategically for primary actions, active navigation indicators, selected graph nodes, and direct impact highlights.
- **Sage (`#879682`) & Secondary (`#546250`):** Used for secondary accents, resolved import badges, and healthy dependency indicators.
- **Semantic Status Colors:** Restrained green, muted amber, and restrained red are reserved strictly for parse status, warnings, circular dependency alerts, and error states.

```yaml
colors:
  terracotta: "#C8795B"
  sage: "#879682"
  warm-grey: "#77766F"
  light:
    background: "#F7F6F2"
    on-background: "#242522"
    surface: "#FFFFFF"
    on-surface: "#242522"
    on-surface-variant: "#5F5F58"
    surface-container-low: "#F7F6F2"
    surface-container: "#F0EEE8"
    surface-container-high: "#E8E5DD"
    primary: "#904C31"
    on-primary: "#FFFFFF"
    primary-container: "#FFEDE7"
    on-primary-container: "#380D00"
    secondary: "#546250"
    on-secondary: "#FFFFFF"
    secondary-container: "#E6F5DE"
    on-secondary-container: "#121F11"
    outline: "#E8E5DD"
    outline-variant: "#D5D1C7"
    success: "#2E6B47"
    on-success: "#FFFFFF"
    success-container: "#E3F2E8"
    on-success-container: "#0F3820"
    warning: "#8C5A14"
    on-warning: "#FFFFFF"
    warning-container: "#FDF1DC"
    on-warning-container: "#3D2404"
    error: "#A8322D"
    on-error: "#FFFFFF"
    error-container: "#FCEAE9"
    on-error-container: "#410A08"
  dark:
    background: "#171714"
    on-background: "#EDEBE4"
    surface: "#1F1F1B"
    on-surface: "#EDEBE4"
    on-surface-variant: "#A8A69E"
    surface-container-low: "#1C1C18"
    surface-container: "#262621"
    surface-container-high: "#2E2E28"
    primary: "#E09172"
    on-primary: "#380D00"
    primary-container: "#561F08"
    on-primary-container: "#FFDBCF"
    secondary: "#A0B09B"
    on-secondary: "#121F11"
    secondary-container: "#273424"
    on-secondary-container: "#D7E7D0"
    outline: "#34342E"
    outline-variant: "#474740"
    success: "#74B88E"
    on-success: "#0A2917"
    success-container: "#1A3D29"
    on-success-container: "#D4EFE0"
    warning: "#E0A853"
    on-warning: "#2E1C02"
    warning-container: "#422C0A"
    on-warning-container: "#FBE6C4"
    error: "#E8827D"
    on-error: "#3B0806"
    error-container: "#4D1715"
    on-error-container: "#FAD9D7"
```

## Typography

CodeAtlas uses a three-role typography system:
1. **Editorial / Display (`Newsreader`):** Used selectively for primary page titles, welcome headings, and empty-state focal statements to give the tool a calm, thoughtful character.
2. **UI Sans (`Inter`):** Used for all navigation, buttons, labels, table headers, and body copy.
3. **Technical Mono (`JetBrains Mono`):** Used for file paths, module identifiers, import/export symbols, line counts, timestamps, and keyboard shortcuts (`⌘K`). All metrics and table numbers use `tabular-nums`.

```yaml
typography:
  display-lg:
    fontFamily: "Newsreader"
    fontSize: 40px
    fontWeight: 500
    lineHeight: 48px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Newsreader"
    fontSize: 30px
    fontWeight: 500
    lineHeight: 36px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Newsreader"
    fontSize: 28px
    fontWeight: 500
    lineHeight: 36px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Inter"
    fontSize: 20px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: -0.2px
  title-lg:
    fontFamily: "Inter"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: -0.1px
  title-md:
    fontFamily: "Inter"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Inter"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Inter"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Inter"
    fontSize: 13px
    fontWeight: 400
    lineHeight: 18px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Inter"
    fontSize: 13px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0px
  label-md:
    fontFamily: "Inter"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.1px
  label-sm:
    fontFamily: "Inter"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 14px
    letterSpacing: 0.3px
  mono-md:
    fontFamily: "JetBrains Mono"
    fontSize: 13px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  mono-sm:
    fontFamily: "JetBrains Mono"
    fontSize: 12px
    fontWeight: 400
    lineHeight: 16px
    letterSpacing: 0px
  mono-xs:
    fontFamily: "JetBrains Mono"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 14px
    letterSpacing: 0px
```

## Layout & Spacing

The application is optimized for desktop (`1440px` / `1280px`) with a persistent left sidebar (`240px` fixed width), a compact top header (`52px` height) with breadcrumbs and global search (`⌘K`), and a fluid main workspace. On tablet (`768px`) and mobile (`390px`), the sidebar collapses into a slide-over drawer, multi-column grids collapse to single-column stacks, and detail panels become full-width sheets.

A strict `4px` base unit (`8px` primary rhythm) governs all component padding and layout gaps.

```yaml
spacing:
  xs: 4px
  sm: 8px
  md: 12px
  lg: 16px
  xl: 24px
  2xl: 32px
  3xl: 48px
  sidebar-width: 240px
  header-height: 52px
  panel-width: 360px
```

## Elevation & Depth

CodeAtlas uses **Tonal Layering + Crisp Hairline Borders** rather than heavy drop shadows:
- Base canvas sits on `background` (`#F7F6F2` light / `#171714` dark).
- Primary cards, tables, and sidebars sit on `surface` (`#FFFFFF` light / `#1F1F1B` dark) bounded by `1px solid outline` (`#E8E5DD` light / `#34342E` dark).
- Inset zones, code blocks, and muted summary strips sit on `surface-container` (`#F0EEE8` light / `#262621` dark).
- Popovers, command palettes (`⌘K`), and floating graph toolbars use a subtle, crisp shadow (`0 4px 16px rgba(36, 37, 34, 0.08)`) paired with a `1px` `outline` border.

## Shapes

Corner radii are restrained and architectural—never overly bubbly or pill-heavy.

```yaml
rounded:
  xs: 4px
  sm: 6px
  DEFAULT: 8px
  md: 10px
  lg: 12px
  full: 9999px
```

- **Buttons, inputs, badges, and graph nodes:** `6px` (`rounded-sm`) or `8px` (`rounded`).
- **Cards, tables, panels, and modals:** `10px` (`rounded-md`) or `12px` (`rounded-lg`).
- **Status dots and avatars:** `9999px` (`rounded-full`). Avoid pill-shaped buttons or excessive pill tags.

## Motion & Micro-interaction

Motion is crisp, purposeful, and never decorative. All transitions animate `transform`, `opacity`, and `color` only, and respect `prefers-reduced-motion`.

```yaml
motion:
  interactive:
    duration: 120ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  panel-enter:
    duration: 200ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  panel-exit:
    duration: 150ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

- **Tone:** Technical, calm, and direct. No marketing fluff, no exclamation marks, no vague AI-speak ("Seamlessly", "Elevate", "Unlock").
- **Capitalization:** Sentence case for headings, buttons, and table headers (`Create new project`, `Run impact analysis`, `Circular dependencies`).
- **Terminology:** Use consistent terms across every screen:
  - *Source file* (not "document" or "asset")
  - *Direct dependency* (outgoing import: `A → B` means `A` imports `B`)
  - *Dependent* or *Imported by* (incoming reference)
  - *Transitive dependent* (indirectly affected file)
  - *Circular dependency* / *Cycle* / *Strongly connected component (SCC)*
- **Action Labels:** Use specific verb phrases (`Analyze project`, `Inspect in graph`, `Run impact analysis`, `Upload ZIP archive`).
- **Empty & Error States:** State plainly what is missing or failed, and provide one clear next action (e.g., *"No circular dependencies detected in this snapshot."* or *"Archive contains no `.ts` or `.js` source files. Check your ignored directory settings."*).

## Graph & File-Type Conventions

- **Directed Edge Semantics:** An arrow `File A → File B` always means **File A imports or depends on File B**.
- **Node States:**
  - *Normal:* `surface` fill, `1px` `outline` border.
  - *Selected:* `2px` `primary` border, `primary-container` subtle tint.
  - *Direct Dependency (Outgoing):* `secondary` (`sage`) border and badge.
  - *Affected Dependent (Incoming):* `primary` (`terracotta`) border and badge.
  - *Circular Participant:* `error` border with cycle indicator dot.
  - *Unresolved Import:* Dashed `warning` border with `warning` indicator.
- **File Extensions:** Shown in compact `mono-xs` tags (`TS`, `TSX`, `JS`, `JSON`) rather than noisy rainbow icons.

## Accessibility & Responsive Behavior

- All interactive controls maintain visible keyboard focus rings (`2px` `primary` offset) and full keyboard navigation (`Tab`, `Enter`, `Escape`, `⌘K`).
- Contrast meets WCAG AA (`>= 4.5:1` for text, `>= 3:1` for UI controls and graph edges).
- Breakpoints: Desktop (`1280px+`, persistent `240px` sidebar), Tablet (`768px–1279px`, collapsible sidebar), Mobile (`<768px`, slide-over drawer + stacked detail sheets + simplified list-based graph inspection).

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Badge** → `@components/badge.html` — `badge-numeric`, `badge-dot`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **Table** → `@components/table.html` — `table-standard`, `table-interactive`, `table-selectable`
