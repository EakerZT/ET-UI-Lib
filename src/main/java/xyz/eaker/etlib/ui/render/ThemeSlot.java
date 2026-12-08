package xyz.eaker.etlib.ui.render;

/**
 * Standard built-in theme texture & tint slot keys.
 * External mods may pass any custom namespaced string key (e.g. {@code "endlesstech:fluid_slot"}).
 */
public final class ThemeSlot {

    private ThemeSlot() {}

    // WindowFrame & ears
    public static final String PANEL = "panel";
    /** 4-sided base texture from which all 4 directional inactive tabs are automatically derived. */
    public static final String TAB_INACTIVE_PANEL = "tab_inactive_panel";
    public static final String TITLE_EAR = "title_ear";
    public static final String TAB_ACTIVE = "tab_active";
    public static final String TAB_INACTIVE = "tab_inactive";
    public static final String BOTTOM_TAB_ACTIVE = "bottom_tab_active";
    public static final String BOTTOM_TAB_INACTIVE = "bottom_tab_inactive";
    public static final String LEFT_TAB_ACTIVE = "left_tab_active";
    public static final String LEFT_TAB_INACTIVE = "left_tab_inactive";
    public static final String RIGHT_TAB_ACTIVE = "right_tab_active";
    public static final String RIGHT_TAB_INACTIVE = "right_tab_inactive";
    public static final String LEFT_EAR = "left_ear";
    public static final String SCROLL_EAR = "scroll_ear";

    // L-shaped 3x3 inner corner seam junction patches
    /** Missing top-left (┘): top-edge ear/tab left side meeting panel top edge. */
    public static final String INNER_CORNER_TL = "inner_corner_tl";
    /** Missing top-right (└): top-edge ear/tab right side meeting panel top edge, or right scroll ear top meeting panel right edge. */
    public static final String INNER_CORNER_TR = "inner_corner_tr";
    /** Missing bottom-left (┐): reserved for left/bottom ears. */
    public static final String INNER_CORNER_BL = "inner_corner_bl";
    /** Missing bottom-right (┌): right scroll ear bottom meeting panel right edge. */
    public static final String INNER_CORNER_BR = "inner_corner_br";

    // Core widgets
    public static final String SLOT = "slot";
    public static final String FLUID_SLOT = "fluid_slot";
    public static final String SLOT_HIGHLIGHT_BACK = "slot_highlight_back";
    public static final String SLOT_HIGHLIGHT_FRONT = "slot_highlight_front";
    // Text buttons (vanilla 200x20, 3 states)
    public static final String BUTTON = "button";
    public static final String BUTTON_HOVER = "button_hover";
    public static final String BUTTON_DISABLED = "button_disabled";
    // Icon / square buttons (16x16 border=2, 5 states)
    public static final String ICON_BUTTON = "icon_button";
    public static final String ICON_BUTTON_HOVER = "icon_button_hover";
    public static final String ICON_BUTTON_SELECTED = "icon_button_selected";
    public static final String ICON_BUTTON_SELECTED_HOVER = "icon_button_selected_hover";
    public static final String ICON_BUTTON_DISABLED = "icon_button_disabled";
    public static final String INPUT = "input";
    public static final String INPUT_FOCUS = "input_focus";
    public static final String SCROLLBAR_TRACK = "scrollbar_track";
    public static final String SCROLLBAR_THUMB = "scrollbar_thumb";
    public static final String SCROLLBAR_THUMB_DISABLED = "scrollbar_thumb_disabled";
    public static final String PROGRESS_TRACK = "progress_track";
    public static final String PROGRESS_FILL = "progress_fill";
    public static final String SLIDER_TRACK = "slider_track";
    public static final String SLIDER_TRACK_HOVER = "slider_track_hover";
    public static final String SLIDER_HANDLE = "slider_handle";
    public static final String SLIDER_HANDLE_HOVER = "slider_handle_hover";
    public static final String CHECKBOX = "checkbox";
    public static final String CHECKBOX_HOVER = "checkbox_hover";
    public static final String CHECKBOX_CHECKED = "checkbox_checked";
    public static final String CHECKBOX_CHECKED_HOVER = "checkbox_checked_hover";

    // Overlays
    public static final String TOOLTIP = "tooltip";
}
