# Macros

## Pebble macro

Look at a dirt block with an empty hand and start it. It holds sneak and right-clicks 20 times per second. ATM10 To the Sky's pebble script only drops pebbles for a sneaking, empty-handed right-click. When a picked-up pebble lands in your hand, the macro shift-clicks the hotbar into the main inventory. When two or fewer main-inventory slots remain free, it crafts every stack of four or more pebbles into its block in the 2x2 crafting grid. When one or no slot remains free, it deposits into the selected container.

## Crop macro

Look at a crop and start it. It right-clicks 20 times per second, holds the vein-mining key (FTB Ultimine's by default) so right-clicks harvest and replant the whole field, and taps sneak on every other client tick for Squat Grow. That is 10 crouches per second, the most Minecraft allows: the server reads sneak once per tick, and a crouch needs one tick down and one tick up. When one or no inventory slot remains free, it deposits into the selected container.

## Deposits

Look at a chest (or any container block within reach) and press `F6` to select it. Press `F6` on it again to clear it. Keep a clear line of sight from your farming spot. When inventory space runs low, the macro releases its keys and turns the camera to the container. It waits for the crosshair to land on that block, right-clicks it, shift-clicks collected items into the visible menu and closes it. It turns back to the previous view before resuming.

## Reserved slots

Whatever occupies your inventory when a macro starts is never moved, compacted, or deposited. A macro needs at least three free slots to start. The pebble macro also needs an empty main hand.

A macro stops with an action-bar message if it has nowhere to deposit, cannot aim at the selected block within two seconds, or the container accepts nothing. Once clicked, the container has two seconds to open, or up to 30 seconds while a slow server has not answered the click.

Moving or turning during a deposit stops the macro and leaves you in control of the view. Closing or replacing the menu also stops it. Deposit clicks and closure are restricted to the menu opened for that deposit. Outside a deposit, opening any screen yourself pauses the macro until the screen closes.
