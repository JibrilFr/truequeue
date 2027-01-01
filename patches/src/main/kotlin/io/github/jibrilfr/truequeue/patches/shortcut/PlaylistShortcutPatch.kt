package io.github.jibrilfr.truequeue.patches.shortcut

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.addPatchInterface
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import io.github.jibrilfr.truequeue.patches.search.OpenMenuFingerprint
import io.github.jibrilfr.truequeue.patches.search.ShowHeaderFingerprint
import io.github.jibrilfr.truequeue.patches.shared.Constants.COMPATIBILITY_YOUTUBE_MUSIC
import io.github.jibrilfr.truequeue.patches.shared.EXTENSION
import io.github.jibrilfr.truequeue.patches.shared.RunCommandFingerprint
import io.github.jibrilfr.truequeue.patches.shared.changeMessage
import io.github.jibrilfr.truequeue.patches.shared.commandType
import io.github.jibrilfr.truequeue.patches.shared.invoke
import io.github.jibrilfr.truequeue.patches.shared.parseCommand
import io.github.jibrilfr.truequeue.patches.shared.parseMessage
import io.github.jibrilfr.truequeue.patches.shared.settingsPatch
import io.github.jibrilfr.truequeue.patches.shared.showSetting

private const val SHORTCUT = "$EXTENSION/shortcut/Shortcut;"
private const val BAR_ACCESS = "$EXTENSION/shortcut/BarAccess;"

@Suppress("unused")
val playlistShortcutPatch = patch(
    name = "Playlist shortcut",
    description = "Adds a button for a playlist to the bar at the bottom, with its name and its picture. " +
        "To choose the playlist, open it, then its menu.",
) {
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    dependsOn(settingsPatch)

    execute {
        showSetting("hasShortcut")
        ShowHeaderFingerprint.method.changeMessage(1, "$SHORTCUT->readHeader")
        OpenMenuFingerprint.method.changeMessage(0, "$SHORTCUT->changeMenu")
        runOwnCommand()
        addButton()
        openPage()
    }
}

/** The item that the menu gets has a command that only the extension knows. */
private fun runOwnCommand() {
    RunCommandFingerprint.method.addInstructions(
        0,
        """
            invoke-static { }, $SHORTCUT->isOffered()Z
            move-result t0
            if-eqz t0, :run
            if-eqz p1, :run
            invoke-virtual { p1 }, ${commandType()}->toByteArray()[B
            move-result-object t0
            invoke-static { t0 }, $SHORTCUT->run([B)Z
            move-result t0
            if-eqz t0, :run
            return-void
            :run
            nop
        """,
    )
}

private fun addButton() {
    val button = CreateBarButtonFingerprint.originalMethod.returnType
    val bar = RefreshBarFingerprint.classDef
    bar.addPatchInterface(
        BAR_ACCESS,
        "truequeue_data",
        """
            check-cast p1, $button
            invoke-virtual { p1 }, $button->toByteArray()[B
            move-result-object v0
            return-object v0
        """,
    )
    bar.addPatchInterface(
        BAR_ACCESS,
        "truequeue_button",
        """
            ${parseMessage(button, bytes = "p1", result = "v0", registry = "v1")}
            return-object v0
        """,
    )
    bar.addPatchInterface(BAR_ACCESS, "truequeue_refresh", RefreshBarFingerprint.originalMethod)

    val (keepList, _, isVisible) = ShowBarFingerprint.instructionMatches
    val view = isVisible.getInstruction<FiveRegisterInstruction>().registerC
    val (list, controller) = keepList.getInstruction<TwoRegisterInstruction>().let { it.registerA to it.registerB }
    ShowBarFingerprint.method.apply {
        addInstructions(isVisible.index, "invoke-static { v$view }, $SHORTCUT->tabCreated(Landroid/view/View;)V")
        // After the app keeps the list, so after the patches that change which buttons it has.
        addInstructions(
            keepList.index + 1,
            "invoke-static { v$controller, v$list }, $SHORTCUT->addTo(${BAR_ACCESS}Ljava/util/List;)V",
        )
    }
}

/** Opens the playlist over the current tab, as a tap on it does elsewhere. A tab only exists for the pages of the app. */
private fun openPage() {
    OpenTabFingerprint.method.addInstructions(
        0,
        """
            invoke-static { p1 }, $SHORTCUT->open(Ljava/lang/String;)Z
            move-result t0
            if-eqz t0, :tab
            return-void
            :tab
            nop
        """,
    )

    val bar = RefreshBarFingerprint.classDef
    val run = OpenTabFingerprint.instructionMatches.last().methodReference
    val router = bar.fields.single { it.type == run.definingClass }
    bar.addPatchInterface(
        BAR_ACCESS,
        "truequeue_run",
        """
            ${parseCommand()}
            iget-object v1, p0, $router
            const/4 v2, 0x0
            ${run.invoke} { v1, v0, v2 }, $run
            return-void
        """,
    )

    val currentPage = CurrentPageFingerprint.originalMethod
    val pages = bar.fields.single { it.type == currentPage.definingClass }
    bar.addPatchInterface(
        BAR_ACCESS,
        "truequeue_page",
        """
            iget-object v0, p0, $pages
            invoke-virtual { v0 }, $currentPage
            move-result-object v0
            return-object v0
        """,
    )
    bar.addPatchInterface(
        BAR_ACCESS,
        "truequeue_back",
        """
            iget-object v0, p0, $pages
            invoke-virtual { v0 }, ${ClosePageFingerprint.originalMethod}
            return-void
        """,
    )
}
