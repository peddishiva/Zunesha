---
name: Zunesha
description: A focused Android interface with charcoal surfaces and a warm accent.
colors:
  dark-background: "#111010"
  dark-surface: "#1b1918"
  dark-surface-variant: "#302a28"
  dark-primary: "#f7f4f2"
  dark-on-primary: "#211a18"
  dark-primary-container: "#633029"
  dark-on-primary-container: "#ffdad4"
  dark-text: "#f3edea"
  light-background: "#f9f7f5"
  light-surface: "#fffbf9"
  light-primary: "#a5261c"
  light-on-primary: "#ffffff"
  light-text: "#201a19"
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

**Creative North Star: "Focused warmth"**

Zunesha uses quiet charcoal surfaces, bold readable headings, and warm red accents to make a focus session feel intentional. The visual direction adapts the contrast and rounded controls of the supplied references while keeping Zunesha's own content, Android interactions, and identity.

**Key Characteristics:**

- Dark charcoal and bright primary actions, with a complementary warm light theme.
- Clear hierarchy for the current session, progress, and next action.
- Selective glass navigation and action surfaces, with an opaque fallback.

## Colors

Material color roles come from `Color.kt` and `Theme.kt`. The dark primary action uses an almost white surface with dark text; warm red containers distinguish selected or focus-related elements. The light scheme uses a deeper red primary on warm paper. Success and warning states use their own paired semantic colors rather than relying on the accent alone.

## Typography

The Material type scale uses the system sans-serif family. Headline medium is bold at 28sp with a 34sp line height; body medium is regular at 14sp with a 20sp line height. Smaller labels use tabular numerals where configured. Sizes use sp so text follows the device font scale.

## Layout

Screens use vertical scrolling for content and reserve space for the floating bottom navigation and focus action dock. Related information is grouped, and prominent actions remain easy to find. Respect system window insets, keyboard space, and large-text wrapping.

## Elevation & Depth

Depth comes from tonal surfaces and selectively applied backdrop blur and refraction. The glass implementation uses an opaque tonal surface when effects are unavailable or reduced motion is enabled. Keep text and controls legible against content behind floating surfaces.

## Shapes

Cards and action buttons use rounded corners; the floating navigation has a 30dp radius and selected tab shapes use a 24dp radius. The focus action dock has a 24dp radius, with 16dp action buttons.

## Components

- **Primary buttons:** Use the theme's primary and on-primary roles, with a visible disabled state and an accessible touch target.
- **Cards and lists:** Use surface roles and clear selected states. Show app names and icons; package identifiers are for disambiguation or unavailable-app fallback.
- **Navigation:** The four labelled destinations use a floating glass container and preserve tab semantics. Selection uses a distinct tonal shape.
- **Focus action dock:** Keeps the primary focus action and setup action reachable while preserving scroll clearance.
- **Status and permission panels:** Use semantic colors, explain the state in text, and retain the full meaning of permission disclosures.

## Do's and Don'ts

### Do:

- **Do** preserve light and dark color-role pairings and test with larger system text.
- **Do** use clear labels and at least 48dp touch targets for interactive controls.
- **Do** preserve the glass fallback for reduced motion and older Android versions.

### Don't:

- **Don't** copy the reference app's logos, automotive imagery, or unrelated features.
- **Don't** use color alone to communicate selection, warning, or completion.
- **Don't** let floating surfaces obscure the last item or block a primary action.
