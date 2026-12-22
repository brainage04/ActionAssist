# Macros

## Pebble macro

Look at a dirt block with an empty hand and start it. It holds sneak and right-clicks 20 times per second. ATM10 To the Sky's pebble script only drops pebbles for a sneaking, empty-handed right-click. When a picked-up pebble lands in your hand, the macro shift-clicks the hotbar into the main inventory. When two or fewer main-inventory slots remain free, it crafts every stack of four or more pebbles into its block in the 2x2 crafting grid. When one or no slot remains free, it deposits into the selected container.

## Crop macro

Look at a crop and start it. It right-clicks 20 times per second, holds the vein-mining key (FTB Ultimine's by default) so right-clicks harvest and replant the whole field, and taps sneak on every other client tick for Squat Grow. That is 10 crouches per second, the most Minecraft allows: the server reads sneak once per tick, and a crouch needs one tick down and one tick up. When one or no inventory slot remains free, it deposits into the selected container.

## Deposits

Look at a chest (or any container block within reach) and press `F6` to select it. Press `F6` on it again to clear it. When the inventory fills, the macro releases its keys, opens the container, shift-clicks everything it collected into it, closes it, and carries on. You do not need to look at the container.

## Reserved slots

Whatever occupies your inventory when a macro starts is never moved, compacted, or deposited. A macro needs at least three free slots to start. The pebble macro also needs an empty main hand.

A macro stops with an action-bar message if the inventory fills with no container selected, the container does not open within two seconds (for example, when it is out of reach), or 30 seconds while a slow server has not answered the click, you close or replace the container while it is depositing, or the container accepts none of the items. Deposit clicks and closure are restricted to the menu opened for that deposit. Interrupting it does not close your inventory or another screen. Outside a deposit, opening any screen yourself pauses the macro until the screen closes.
