package io.github.jibrilfr.truequeue.patches.shortcut

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterWithin
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.methodCall
import app.morphe.patcher.resource.ResourceType
import app.morphe.patcher.resourceLiteral
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode

private object BarControllerFingerprint : Fingerprint(
    name = "<clinit>",
    strings = listOf("com/google/android/apps/youtube/music/navigation/DefaultPivotBarController"),
)

/** Gets the buttons of the bar again, and shows them. */
internal object RefreshBarFingerprint : Fingerprint(
    classFingerprint = BarControllerFingerprint,
    parameters = listOf(),
    returnType = "V",
    strings = listOf("FEmusic_home"),
)

/** Creates a button from the id of its page, its name and its icon. */
internal object CreateBarButtonFingerprint : Fingerprint(
    classFingerprint = BarControllerFingerprint,
    parameters = listOf("Ljava/lang/String;", "Ljava/lang/String;", "L"),
    returnType = "L",
)

/** Shows the buttons of the bar. It starts by keeping their list. */
internal object ShowBarFingerprint : Fingerprint(
    parameters = listOf("Ljava/lang/Object;"),
    returnType = "V",
    filters = listOf(
        fieldAccess(opcode = Opcode.IPUT_OBJECT, type = "Ljava/util/List;"),
        resourceLiteral(ResourceType.LAYOUT, "image_with_text_tab"),
        methodCall(name = "getVisibility"),
    ),
)

private object PageStackFingerprint : Fingerprint(
    name = "<clinit>",
    strings = listOf("com/google/android/apps/youtube/music/util/BackStackUtil"),
)

/** The name of the page on the screen. */
internal object CurrentPageFingerprint : Fingerprint(
    classFingerprint = PageStackFingerprint,
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
)

/** Closes the page on the screen. */
internal object ClosePageFingerprint : Fingerprint(
    classFingerprint = PageStackFingerprint,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    parameters = listOf(),
    returnType = "V",
)

/** Shows the tab of a button, which has the id in the first parameter. The second one is the command of the button. */
internal object OpenTabFingerprint : Fingerprint(
    parameters = listOf("Ljava/lang/String;", "L"),
    returnType = "V",
    filters = listOf(
        string("hide_search_back_action"),
        methodCall(parameters = listOf("L", "Ljava/util/Map;"), returnType = "V", location = MatchAfterWithin(12)),
    ),
)
