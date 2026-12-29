# Design of TV Favorites

This app's own design choices. They apply to this app only (see CLAUDE.md, "Decisions stay in this repository"). Everything not covered here follows Material 3 (the material-design-3-ui skill).

- Icon: a heart with a play button, gradient `#FF7AA8` → `#E83A7A` → `#A82BC4`, on plain white
  (no plate); the play button is white. The TV banner is the same icon (same padding) on white,
  and the row logo on the TV home screen is the bare heart. Seed `#E83A7A` for the fallback
  palette (the gradient's middle stop).
- Signature element: the services' own pictures of the shows, always landscape (16:9). On the
  phone a 16:9 thumbnail in each row, on the TV
  16:9 cards in rows ("All", then one per service), as on the Android TV home screen.
- The TV is always dark and uses TV Material for everything you can focus; text fields and dialogs
  reuse Material 3 with the same colours.
- Grouped tiles, on the TV and on the phone: settings and lists are tiles one tone above the
  background (`surfaceContainer`), 2 dp apart, in a group with 20 dp outer and 4 dp inner corners,
  under a section header in the primary colour. Titles of pages are semibold.
- On the TV the remote's focus is the only filled accent: the focused tile or button takes the
  primary colour, becomes fully round and grows a little (3 %). Nothing else on a page is filled
  with the primary colour, except the round badge on a card that is being moved.
- TV pages below the home screen have two columns inside the overscan margin (48 × 27 dp): the
  title and what the page is about on the left (372 dp), the tiles on the right. Above 1.3× text
  size they become one scrolling column.
- The connection with the phone is the one illustrated card: on the TV's Settings (left column,
  opens the code to scan) and at the top of the phone's Settings (`primaryContainer`, 28 dp
  corners). The same drawing is on the TV's empty home screen.
- TV home screen: the bare heart and the app's name on the left, "Connect phone" and "Settings" as
  pill buttons on the right. Each row has its name and its number of favorites. Cards are 208 dp
  wide with 16 dp corners; the focused card grows 8 % with a 3 dp ring in the primary colour, its
  title turns brighter and the line under it says "Hold OK for options".
- The row with the focus stands at the top of the TV home screen, together with its name. After
  another page the remote is back on the item it left from, and after deleting a card on the card
  that took its place (`TvFocus`, `PageFocus`). A picture that can't be loaded makes way for the title.
- Motion: pages on the TV fade through, pages on the phone slide along (shared axis), pictures fade
  in, and rows and cards glide to a new place with the theme's Expressive motion scheme. With
  animations turned off on the device nothing slides.
- Shadows are only for what floats: the add button, and a row that is being dragged (6 dp, in the
  row's own rounded shape). The focused TV card has a soft glow in the primary colour instead.
- Waiting is shown with the Expressive loading indicator, never with a spinner: 24 dp inside a
  button or the connection card, 64 dp in the middle of a page.
- Reordering on the phone: the row is lifted by its handle, its neighbours make room, and at the edge
  of the screen the list scrolls along.
- Reordering on the TV has no drag handle: long press › Move, then ◀ ▶ and OK (the card shows two
  arrows over its picture and the hint while it moves).
- Icons are Material's (filled) paths as vector drawables, as there is no icon library.
- Where connected buttons get less than 112dp each (scaled with the text size: a three-way choice with large text), they use 8dp side padding and the chosen one shows only its fill, without the check, so a word never breaks in the middle ("Syst-em" before 2026-12-05).
