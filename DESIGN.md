---
name: Zunesha
description: A calm, minimal, Apple-inspired Android focus and digital-wellbeing interface built with Material 3.
colors:
  dark-background: "#000000"
  dark-surface: "#1C1C1E"
  dark-surface-variant: "#2C2C2E"
  dark-primary: "#0A84FF"
  dark-on-primary: "#FFFFFF"
  dark-text: "#F5F5F7"
  light-background: "#F2F2F7"
  light-surface: "#FFFFFF"
  light-primary: "#007AFF"
  light-on-primary: "#FFFFFF"
  light-text: "#1C1C1E"
typography:
  headline:
    fontFamily: "sans-serif"
    fontWeight: 700
  body:
    fontFamily: "sans-serif"
    fontWeight: 400
  label:
    fontFamily: "sans-serif"
    fontWeight: 600
---

# Design System: Zunesha

## Overview

Zunesha uses calm, minimal tonal surfaces, strong typographic hierarchy, and restrained semantic accents so focus sessions, screen-time insights, and schedules stay effortless to scan.

**Key Characteristics:**

- Crisp light and dark Material 3 surfaces with quiet inset grouped lists.
- Generous spacing, tabular numerals for live timers, and clear visual hierarchy.
- Lightweight native bottom navigation and non-overlapping docked primary actions.

## Colors

Material color roles come from `Color.kt` and `Theme.kt`. Success, warning, and destructive states use dedicated paired semantic roles rather than relying on color alone.

## Typography

The Material type scale uses the system sans-serif family with tabular numerals (`tnum`) on live countdowns and elapsed timers. Sizes use `sp` so text scales with system font preferences.

## Layout

Screens use vertical scrolling for content and reserve dedicated clearance for the bottom navigation bar and docked Start Focus action so interactive controls never overlap content. Respect system window insets, keyboard space, and large-text wrapping.

## Shapes & Elevation

Cards, inset list groups, segmented controls, and action buttons use soft rounded geometry with clean tonal separation rather than heavy shadows or stacked borders.

## Components

- **Primary buttons:** Use the theme's primary and on-primary roles, with a visible disabled state and at least 48dp accessible touch targets.
- **Lists & rows:** Use grouped inset containers with hairline dividers, app icons, and clear selected indicators.
- **Navigation:** Four labelled bottom destinations (`Focus`, `Stats`, `Schedules`, `History`) with accessible tab semantics.
- **Status & permission panels:** Use clear, truthful disclosures for Accessibility Service, optional overlay, Usage Access, and UPI/banking safety.

## Do's and Don'ts

### Do:

- **Do** preserve light and dark color-role pairings and test with larger system text.
- **Do** use clear labels and at least 48dp touch targets for interactive controls.
- **Do** keep blocking pause and Android Accessibility Settings shortcuts easy to reach.

### Don't:

- **Don't** use color alone to communicate selection, warning, or completion.
- **Don't** let floating surfaces obscure list items or primary actions.
- **Don't** add unrelated third-party branding or visual clutter.
