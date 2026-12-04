# Design of TV Favorites

This app's own design choices. They apply to this app only (see CLAUDE.md, "Decisions stay in this repository"). Everything not covered here follows Material 3 (the material-design-3-ui skill).

- Icon: a heart with a play button, gradient `#FF7AA8` → `#E83A7A` → `#A82BC4`, on plain white
  (no plate); the play button is white. The TV banner is the same icon (same padding) on white,
  and the row logo on the TV home screen is the bare heart. Seed `#E83A7A` for the fallback
  palette (the gradient's middle stop).
- Signature element: the services' own pictures of the shows, always landscape (16:9). On the
  phone a 16:9 thumbnail in each row, on the TV
  16:9 cards in rows ("All", then one per service), as on the Android TV home screen.
- The TV is always dark and uses TV Material (focus scale and glow) for everything you can focus;
  text fields and dialogs reuse Material 3 with the same colours.
- Reordering on the TV has no drag handle: long press › Move, then ◀ ▶ and OK (the card shows a
  border and the hint while it moves).
- Icons are Material's (filled) paths as vector drawables, as there is no icon library.
