# My Lists swipe actions

The home screen keeps its existing grid, grouped list, navigation, and Liquid Glass toolbar. Swipe behavior belongs to each non-group list row, including a row inside an expanded group.

## Gesture and visuals

- Lock each pointer gesture to horizontal movement only after horizontal travel exceeds touch slop and dominates vertical travel. Let vertical gestures reach the home scroll container.
- Move the entire row as one clipped layer. Keep its siblings and group header stationary. Allow only one row to remain open; tap elsewhere, open another row, navigate, or enter Edit Lists to close it.
- Right reveal: yellow `#FFD60A` circular Pin, white pushpin. Left reveal: separate gray `#46454A` Info and red `#FF453A` Delete circles. Buttons are 46 dp high with 8 dp gaps.
- Beyond the normal reveal, stretch the outer action continuously into a capsule, keep its icon near the leading edge, and dim the Info button during left full swipe. Crossing the full swipe threshold fires one haptic pulse. Release past it to act; otherwise spring to the ordinary reveal or closed position.
- Keep movement bounded by the list container, and suppress horizontal swipes while a Smart List context menu is active.

## Pin state

- Persist pinned list IDs and their ordering separately from the existing UserList record. The source list remains intact, including its group association.
- Pin hides the source row in My Lists and adds a card to the Smart Lists grid with its current name, color, icon, and count. The card opens the original user list.
- Edit Lists shows pinned cards in the same reorderable sequence. A red minus unpins and restores the source row; blue outlined Info opens its list editor.
- A deleted list must also be removed from pin preferences. A renamed or recolored list reflects its current values on the card.

## Validation

Check horizontal and vertical drags, independent rows in expanded groups, tap and full swipe actions, interrupted springs, single-open-row behavior, and persistence after process restart. Confirm both light and dark themes and the Edit Lists transitions on device.

## Implementation notes

### Editing: cross-section drag and group membership

- Drag the right-side reorder handle in My Lists onto the upper Smart Lists editing region and release to pin. Keep the source record and original group association.
- Pin hit testing uses the lifted row center in root coordinates, with half a row of tolerance at the region edges. Release computes an insertion index in the Smart Lists preference sequence rather than always appending.
- Handle coordinates are converted to root space on every drag event, including during edge scrolling. Group normalization restores orphaned children to the top level, and the persistence callback reconciles reordered IDs with existing records without unchecked iterator reads.
- Drag a list before a group header to place it outside that group. Drag after a group header or among its children to join that group. The resulting parentGroupId and order are persisted together.
- Dragging a group retains its child lists as a block; groups cannot be nested.
- The drag surface stays stationary and renders a lifted row outside its card. Neighbor rows animate to preview the insertion gap. The lifted row and settled row animate icon/text indentation as membership changes.
- Edge scrolling keeps tall editing pages usable when the Smart Lists drop area starts off screen. Cancelling the drag leaves the original data untouched.

- `ListSwipeActions.kt` owns a stationary gesture surface around each translated row. Movement is written directly during drag; only release and close use springs (damping 0.86–0.88, stiffness 380).
- Direction lock uses touch slop and requires horizontal travel to exceed vertical travel by 20%. The shared drag flag pauses the home LazyColumn until release or cancellation.
- Ordinary reveal distances are 62 dp for Pin and 116 dp for Info/Delete. Full swipe requires at least 62% of the row width and at least 143.6 dp. Its haptic fires once per gesture.
- The home screen records row bounds to close a reveal on outside touch, and resets it on navigation, toolbar-menu presentation, search, and editing.
- Pin IDs use a separate SharedPreferences key. Ordering uses the existing SmartListPreference sequence, with `pinned:` identifiers. The existing UserList schema is unchanged.
- No deletion confirmation existed in the original home implementation: its edit callback immediately removed the record. A shared confirmation dialog now gates both edit-mode and swipe deletion. Deleting a group restores its children to the top level.
- Build and device verification remain pending: this session's Gradle wrapper cannot open its global distribution lock file. No successful build or device test is claimed.
