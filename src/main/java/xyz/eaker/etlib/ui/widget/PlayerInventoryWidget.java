package xyz.eaker.etlib.ui.widget;

import xyz.eaker.etlib.ui.layout.Column;
import xyz.eaker.etlib.ui.layout.Grid;

/**
 * Standard Minecraft 3x9 player inventory + 4px gap + 1x9 hotbar slot block.
 * Automatically binds to {@code player_inv_0..26} and {@code player_hotbar_0..8}
 * registered by {@code ETMenu#addPlayerInventorySlots}.
 */
public class PlayerInventoryWidget extends Column {

    public static final String GROUP_INVENTORY = "player_inventory";
    public static final String GROUP_HOTBAR = "player_hotbar";

    public PlayerInventoryWidget() {
        this("player_inv_", "player_hotbar_");
    }

    public PlayerInventoryWidget(String invKeyPrefix, String hotbarKeyPrefix) {
        gap(4);

        Grid mainGrid = new Grid().columns(9).cellSize(18, 18);
        for (int i = 0; i < 27; i++) {
            mainGrid.addChild(new SlotWidget(invKeyPrefix + i, GROUP_INVENTORY));
        }

        Grid hotbarGrid = new Grid().columns(9).cellSize(18, 18);
        for (int i = 0; i < 9; i++) {
            hotbarGrid.addChild(new SlotWidget(hotbarKeyPrefix + i, GROUP_HOTBAR));
        }

        addChildren(mainGrid, hotbarGrid);
    }
}
