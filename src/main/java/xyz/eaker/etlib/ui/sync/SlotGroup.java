package xyz.eaker.etlib.ui.sync;

/**
 * Defines a logical slot group and Shift-click transfer priority (inspired by ModularUI).
 */
public record SlotGroup(String name, int shiftClickPriority, boolean allowShiftTransfer) {

    public SlotGroup(String name, int shiftClickPriority) {
        this(name, shiftClickPriority, true);
    }
}
