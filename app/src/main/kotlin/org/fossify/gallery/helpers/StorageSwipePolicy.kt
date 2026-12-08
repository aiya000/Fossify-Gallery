package org.fossify.gallery.helpers

// Whether a sideways drag of the folder list may turn it to another storage, see
// MainActivity.StorageSwipe. Out here so it can be asked without a screen: `input swipe` does not
// make a drag the list takes, so a driving script cannot reach this.
//
// Only at the top of the folder list (#136). Inside a group or a folder of grouped subfolders the
// drag used to switch storage all the same, and landed on the same group on the next storage --
// which usually holds nothing of it, so the screen read "This group is empty", a place nobody
// asked to go. Beyond that: not with only one storage, not while the last switch is still
// sliding, not while the list scrolls sideways (a sideways drag is the scroll then), and not
// while folders are selected (a drag reorder or a drag selection ends with a sideways move too)
fun canSwipeStorage(
    storageCount: Int,
    isAnimating: Boolean,
    scrollsHorizontally: Boolean,
    isSelecting: Boolean,
    isInsideGroup: Boolean,
    isInsideFolder: Boolean
): Boolean = storageCount > 1
    && !isAnimating
    && !scrollsHorizontally
    && !isSelecting
    && !isInsideGroup
    && !isInsideFolder

// The storage a sideways drag leads to, null when there is none that way: the storages are walked
// in the order the menu lists them (StorageOrder), dragging left (direction < 0) towards the next
// one and right towards the one before. The ends do not wrap, so a drag off either end leaves the
// list where it is. The folder list and the destination picker's chips walk the same row
fun storageSwipeTarget(storages: List<Int>, current: Int, direction: Int): Int? {
    val index = storages.indexOf(current)
    if (index < 0 || direction == 0) {
        return null
    }

    return storages.getOrNull(if (direction < 0) index + 1 else index - 1)
}
