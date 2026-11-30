# Lock Editor (com.lockeditor.rs118)

LSPosed module for AOSP Android 11 (minSdk 29). Hooks `com.android.systemui` and `android` (system framework).

## Build (GitHub Actions)
Push this folder to a GitHub repo -> Actions -> "Android CI" -> download the `LockEditor-debug-apk` artifact.

## App layout
Home is a dashboard: live preview, Portrait/Landscape switch and Edit layout on top, then settings grouped as
Customize (grid, hide, notifications), Automate & protect (Tasker, backups) and App (appearance, setup check, tools).
Each entry opens its own page; pages for grid, hide and notifications show a live preview.

## Use
1. Install the APK, enable it in LSPosed with scopes **System UI** and **System Framework**, then reboot
   (or at least restart SystemUI).
2. Open Lock Editor and tap **Setup check** to verify root, the hooks, the widget host and the wallpaper source.
3. Tap **Edit layout**, then **Add widget**. Root is used to run
   `cmd appwidget grantbind --package com.android.systemui` so SystemUI may host widgets
   (automatic on first bind denial, or via Tools > Grant widget access).

## Editor
- Drag to move, drag the corner handle to resize. **Snap** cycles 1 / 1/2 / 1/4 cell / Free (pixel-level).
- **Guides**: pink dashed lines show alignment with other widgets and the grid; with a fine snap or Free they also pull magnetically.
- **Undo / redo** (top bar) cover moves, resizes, adds, deletes and layer changes.
- **Layers**: Back / ▼ / ▲ / Front in the widget panel. The last widget is drawn on top, on the lock screen too.
- **Notifications**: the amber box is the lock screen notification list. Drag to move, corner handle to resize, or use the panel (W/H %, X/Y dp). Size mode **Stretch** scales the notifications with the box; **Reflow** resizes the list itself so notifications keep their size (more or fewer fit). **Max** caps how many are shown. Toggle the box with the Notifs chip. **Background** (home screen Notification list card, or the notification panel in the editor) sets a custom colour and opacity for the notification cards on the lock screen. Widgets sit above it, as on the real lock screen.
- The editor and home preview show live renders of the widgets as hosted by SystemUI.

## Landscape
Home screen > Lock screen card: Portrait / Landscape switch. The editor opens in the chosen orientation.
Landscape is a second layout (own grid, insets, notification box). A widget can be in both layouts: it is the same hosted widget, so nothing is set up twice.
In the landscape editor, **Import** reuses portrait widgets. Delete only removes a widget from the layout you are editing.
Until a landscape layout is saved, landscape uses the portrait one. Whether the lock screen rotates at all depends on your ROM.

## Tasker
- Plugin: Action > Plugin > Lock Editor. Turn a widget on / off / toggle, or switch to a saved layout (backup by name).
- Without the plugin: Action > System > Send Intent. Action `com.lockeditor.rs118.action.WIDGET`, Package `com.lockeditor.rs118`,
  Target Broadcast Receiver, Extras `widget:<name | all>` and `state:on|off|toggle`. Layouts: action `...action.LAYOUT`, extra `layout:<backup name>`.
- Widgets are found by the name set with **Rename** in the editor, their label, their id, or `all`.
- Tools > Tasker & intents has the help text and a switch to turn external control off.

## Card style (notification cards)
Notification list card > Card style, or the notification panel in the editor: custom background colour and opacity (replaces the original
background, it is not drawn on top of it), corner radius, and text colour (stock / auto / light / dark). Applies on the lock screen only.

## Safe mode
Tools > Safe mode (needs root) makes Lock Editor install no hooks in SystemUI. It switches on by itself when SystemUI restarts 5 times within 90 s.
By hand: create / delete `lockeditor_safe` in `/data/user/0/com.android.systemui`, then restart SystemUI.

## Backups
Backups list: new, restore (saves the current state first), rename, delete, export to a .json file, import from a file.

## Hide stock elements
Clock, date, notifications, shortcuts, lock icon, hints (unlock / charging text), carrier name, status bar.
The Setup check shows which of these were found on your ROM.

## Theme
Tools > Theme: System, Light or Dark.

Debug: LSPosed log / `logcat | grep LockEditor`, or Tools > Status log.
