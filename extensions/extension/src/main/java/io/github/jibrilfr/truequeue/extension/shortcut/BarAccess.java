package io.github.jibrilfr.truequeue.extension.shortcut;

/** What the patch adds to the class of the app that shows the bar at the bottom. */
@SuppressWarnings("checkstyle:MethodName")
public interface BarAccess {

    /** The data of a button. */
    byte[] truequeue_data(Object button);

    /** A button with this data. */
    Object truequeue_button(byte[] data);

    /** Shows all the buttons again. */
    void truequeue_refresh();
}
