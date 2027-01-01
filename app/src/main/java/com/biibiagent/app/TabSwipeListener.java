package com.biibiagent.app;

/** Live horizontal swipe callbacks so the player's bottom tabs can follow the finger. */
interface TabSwipeListener {
    /** Cumulative horizontal drag distance in pixels and smoothed horizontal velocity in px/s. */
    void onTabSwipeDrag(float dx, float velocityX);

    /** Finger lifted (or gesture cancelled); the host settles to the adjacent tab or springs back. */
    void onTabSwipeEnd(float dx, float velocityX, boolean cancelled);
}
