package com.github.dm17ryk.smartaikeyboard.ime

/**
 * What the area under the toolbar shows, and whether it must get its keys back (#200): it shows the
 * keys, or the panel that is open, and never nothing. Pure, so it can be tested.
 */
object KeysArea {
    enum class Shows {
        /** The key rows. */
        KEYS,
        /** The view of the panel the keyboard has open. */
        OPEN_PANEL,
        /** A panel the keyboard does not have open (left behind). */
        OTHER_PANEL,
        /** Nothing at all. */
        NOTHING,
    }

    /**
     * What the area shows: [childCount] views, [openPanelShown] when one of them is the open panel's view,
     * [panelShown] when one is any panel's view.
     */
    fun shows(childCount: Int, openPanelShown: Boolean, panelShown: Boolean): Shows = when {
        childCount == 0 -> Shows.NOTHING
        openPanelShown -> Shows.OPEN_PANEL
        panelShown -> Shows.OTHER_PANEL
        else -> Shows.KEYS
    }

    /** True when the keys must be built again; [panelOpen] when the keyboard has a panel open in their place. */
    fun needsKeys(panelOpen: Boolean, shows: Shows): Boolean =
        if (panelOpen) shows != Shows.OPEN_PANEL else shows != Shows.KEYS

    /** The entrance (#49) plays on key rows only, never on a panel's views. */
    fun canPlayEntrance(shows: Shows): Boolean = shows == Shows.KEYS
}
