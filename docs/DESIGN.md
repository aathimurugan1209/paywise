# EnvelopeX — Design System

EnvelopeX is a calm, friendly money-planning app. The visual language borrows from
paper envelopes and passbooks: warm paper surfaces, a deep evergreen primary, and a
coral "pay" accent. Numbers are the hero; everything else stays quiet.

## 1. Brand

- **Name:** EnvelopeX
- **Tagline:** "Give every rupee a home."
- **Personality:** trustworthy, optimistic, tidy, human. Never gamified or noisy.
- **Logo:** a rounded envelope with a rupee mark. Evergreen background, warm white mark.

## 2. Palette

### Light

| Token | Hex | Use |
|---|---|---|
| primary | `#0E7C66` | Primary actions, selected states, brand |
| onPrimary | `#FFFFFF` | Text on primary |
| primaryContainer | `#A8F2D8` | Soft highlight chips, progress tracks |
| onPrimaryContainer | `#002019` | Text on primary container |
| secondary | `#4C635C` | Secondary text/actions |
| secondaryContainer | `#CFE9DF` | Neutral chips |
| tertiary | `#B4472C` | Coral accent, "Pay" action |
| onTertiary | `#FFFFFF` | Text on coral |
| tertiaryContainer | `#FFDAD1` | Coral-tinted containers |
| error | `#BA1A1A` | Negative balances and destructive actions |
| background | `#FFFBF7` | Warm paper background |
| surface | `#FFFBF7` | Screen surface |
| surfaceContainerLow | `#FFF4EC` | Cards |
| surfaceContainer | `#F8EEE6` | Elevated sections |
| outline | `#6F7975` | Borders |
| outlineVariant | `#BFC9C4` | Dividers |

### Dark

| Token | Hex | Use |
|---|---|---|
| primary | `#5DDBAE` | Primary actions |
| onPrimary | `#003829` | Text on primary |
| primaryContainer | `#00513D` | Containers |
| secondary | `#B1CCC2` | Secondary text |
| tertiary | `#FFB4A0` | Coral accent |
| error | `#FFB4AB` | Negative balances |
| background | `#101412` | Background |
| surface | `#101412` | Surface |
| surfaceContainerLow | `#191E1B` | Cards |
| surfaceContainer | `#1D2420` | Elevated sections |
| outline | `#89938F` | Borders |
| outlineVariant | `#3F4945` | Dividers |

Status colours are semantic and never rely on colour alone: green = healthy, amber =
watch (70–100% used), red = over budget/negative. Text labels and icons accompany
every status. Envelope colours are user-selectable from a 12-colour palette; they are
used only as accents (icon tile + progress bar), never as the sole carrier of meaning.

## 3. Typography

- Family: **Inter** via the Compose downloadable Google Fonts provider, with the
  platform sans-serif as automatic fallback when the provider is unavailable.
- Weights: 400 regular, 500 medium, 600 semibold, 700 bold.
- Amounts use `fontFeatureSettings = "tnum"` for tabular figures so balances do not
  jitter while animating.
- Scale (Material 3 mapping):
  - displaySmall 36sp/44sp bold — hero balance
  - headlineMedium 28sp/36sp semibold — screen titles
  - headlineSmall 24sp/32sp semibold — card totals
  - titleLarge 20sp/28sp semibold — section headers
  - titleMedium 16sp/24sp semibold — card titles
  - bodyLarge 16sp/24sp — body
  - bodyMedium 14sp/20sp — secondary body
  - labelLarge 14sp/20sp medium — buttons
  - labelSmall 11sp/16sp medium — overlines, all caps with 0.8sp tracking
- Large amounts may use `maxLines = 1` with auto-size down to 24sp.
- Font scaling: layouts use `sp`, wrap content vertically, and never clip; tested at
  1.3x and 2.0x font scale.

## 4. Spacing and shape

- Base spacing unit: 4dp. Common steps: 4, 8, 12, 16, 20, 24, 32, 40.
- Screen horizontal padding: 20dp. Card internal padding: 16–20dp.
- Card corner radius: 20dp; hero card 24dp; bottom sheets 28dp top corners.
- Minimum touch target: 48dp. Buttons 52dp tall; primary "Pay" FAB 64dp.
- Elevation is used sparingly: cards use tonal surfaces and a 1dp outline rather than
  heavy shadows. The hero card and pay FAB are the only strongly elevated elements.
- Progress bars: 8dp tall, fully rounded; 12dp on hero card.

## 5. Components

1. **Hero summary card** — salary, spent, remaining, safe-to-spend/day; gradient
   primary container; animated numbers.
2. **Envelope card** — icon tile, name, balance (tabular), percentage used, animated
   progress, status colour; negative balance in error colour with a minus sign.
3. **Balance text** — one component that formats paise as Indian-grouped rupees and
   tints negatives; used everywhere.
4. **Money keypad** — 3x4 grid, large digits, backspace; used by pay and manual entry.
5. **Status chip** — pending/confirmed/cancelled with icon + label.
6. **Transaction row** — payee, envelope, note, date, amount; swipe-free explicit edit
   and delete actions for accessibility.
7. **Pending banner** — amber, with count and "Review" action.
8. **Empty state** — line illustration (vector), title, supporting text, optional action.
9. **Loading state** — skeleton cards with a subtle shimmer; no full-screen spinner.
10. **Error state** — inline card with retry action.
11. **Charts** — custom Compose Canvas donut and bar charts (see DECISIONS). Donut has a
    centre total; bars have a highlighted "today" column and axis labels.
12. **Confirmation sheet** — modal bottom sheet with Yes / No / Not sure; haptic on Yes.
13. **Section header** — title + optional text action.
14. **Filter chips** — envelope/status filters, horizontally scrollable.
15. **Bottom bar** — Home, Transactions, centre Pay FAB, Reports, Settings.

## 6. Motion

- Screen transitions: 220ms fade-through with a 24dp slide.
- Progress bars animate over 600ms with `FastOutSlowInEasing`.
- Balance numbers animate over 450ms.
- Envelope cards stagger in at 40ms intervals on first composition.
- Pay confirmation triggers `HapticFeedbackType.LongPress`.
- No looping decorative animation; motion communicates state only.
- Respect the system animator duration scale (Compose animations do by default).

## 7. Iconography

Material Symbols (extended icons) with rounded, 24dp default size. Envelope icons are
stored as stable string keys so data survives icon-set changes. Every icon-only button
has a content description; decorative icons use `contentDescription = null`.

## 8. Accessibility

- Contrast: all text pairs meet WCAG AA (4.5:1 body, 3:1 large).
- Touch targets >= 48dp, including icon buttons and chips.
- Negative balances use "-" plus error colour plus a spoken label, never colour alone.
- Charts have textual summaries in the report table and content descriptions.
- TalkBack order follows visual order; sheets trap focus; back closes sheets first.
- All strings live in `strings.xml`; no concatenated sentences where a placeholder
  would break translation.
