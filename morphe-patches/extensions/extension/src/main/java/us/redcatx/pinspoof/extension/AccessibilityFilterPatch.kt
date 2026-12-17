package us.redcatx.pinspoof.patches

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.findFreeRegister
import app.morphe.patcher.util.matchAllMethodIndicesForEach
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXTENSION_PREFIX = "Lus/redcatx/pinspoof/extension/"
private const val EXTENSION_CLASS = "Lus/redcatx/pinspoof/extension/PinSpoofHooks;"

private const val ACCESSIBILITY_SERVICE = "Landroid/accessibilityservice/AccessibilityService;"
private const val ACCESSIBILITY_MANAGER = "Landroid/view/accessibility/AccessibilityManager;"

private val ACCESSIBILITY_SERVICE_TYPES = setOf(ACCESSIBILITY_SERVICE)

/**
 * Filters the exam app's own accessibility view so it cannot see third-party
 * overlays (floating sidebars, screen blockers, etc.), while still letting it
 * see its own AccessibilityService.
 */
@Suppress("unused")
val accessibilityFilterPatch = bytecodePatch(
    name = "PinSpoof Accessibility Filter",
    description = "Hides third-party overlays and accessibility services from the patched app's own AccessibilityService, while keeping the app's own service visible.",
    default = false,
) {
    val filterAccessibilityOverlays by booleanOption(
        key = "filterAccessibilityOverlays",
        default = true,
        title = "Filter Accessibility Events, Windows & Services",
        description = "Drop accessibility events/windows from other packages, return only the app's own accessibility service, and force canDrawOverlays() to false.",
    )

    execute {
        if (filterAccessibilityOverlays != true) return@execute

        // 1. Spoof getEnabledAccessibilityServiceList() to self only.
        methodCall(
            name = "getEnabledAccessibilityServiceList",
            parameters = listOf("I"),
            returnType = "Ljava/util/List;",
        ).matchAllMethodIndicesForEach(requireMatches = false) { index ->
            if (definingClass.startsWith(EXTENSION_PREFIX)) return@matchAllMethodIndicesForEach
            val ref = (getInstruction(index) as? ReferenceInstruction)
                ?.reference as? MethodReference ?: return@matchAllMethodIndicesForEach
            if (ref.definingClass != ACCESSIBILITY_MANAGER) return@matchAllMethodIndicesForEach
            replaceCallAt(
                index,
                "$EXTENSION_CLASS->getEnabledAccessibilityServiceListFiltered($ACCESSIBILITY_MANAGER, I)Ljava/util/List;",
            )
        }

        // 2. Spoof Settings.canDrawOverlays() -> false.
        methodCall(
            smali = "Landroid/provider/Settings;->canDrawOverlays(Landroid/content/Context;)Z",
        ).matchAllMethodIndicesForEach(requireMatches = false) { index ->
            if (definingClass.startsWith(EXTENSION_PREFIX)) return@matchAllMethodIndicesForEach
            replaceCallAt(
                index,
                "$EXTENSION_CLASS->canDrawOverlays(Landroid/content/Context;)Z",
            )
        }

        // 3. Rewrite getWindows() calls on AccessibilityService receivers.
        rewriteAccessibilityCalls(
            methodName = "getWindows",
            parameters = emptyList(),
            returnType = "Ljava/util/List;",
            targetMethod = "$EXTENSION_CLASS->getWindowsFiltered($ACCESSIBILITY_SERVICE)Ljava/util/List;",
        )

        // 4. Rewrite getRootInActiveWindow() calls.
        rewriteAccessibilityCalls(
            methodName = "getRootInActiveWindow",
            parameters = emptyList(),
            returnType = "Landroid/view/accessibility/AccessibilityNodeInfo;",
            targetMethod = "$EXTENSION_CLASS->getRootInActiveWindowFiltered($ACCESSIBILITY_SERVICE)Landroid/view/accessibility/AccessibilityNodeInfo;",
        )

        // 5. Drop foreign AccessibilityEvent callbacks in the app's own service.
        val onEvent = Fingerprint(
            superclass = ACCESSIBILITY_SERVICE,
            name = "onAccessibilityEvent",
            parameters = listOf("Landroid/view/accessibility/AccessibilityEvent;"),
            returnType = "V",
        ).method
        val reg = onEvent.findFreeRegister()
        onEvent.addInstructions(
            0,
            """
                invoke-static {p1}, $EXTENSION_CLASS->shouldDropAccessibilityEvent(Landroid/view/accessibility/AccessibilityEvent;)Z
                move-result v$reg
                if-eqz v$reg, :keep
                return-void
                :keep
            """.trimIndent(),
        )
    }
}

private fun BytecodePatchContext.isAccessibilityServiceType(type: String): Boolean =
    hasAncestorIn(type, ACCESSIBILITY_SERVICE_TYPES)

private fun BytecodePatchContext.hasAncestorIn(classType: String, targets: Set<String>): Boolean {
    var current: String? = classType
    var depth = 0
    while (current != null && depth < 32) {
        if (current in targets) return true
        val def = classDefByOrNull(current) ?: break
        current = def.superclass
        depth++
    }
    return false
}

private fun BytecodePatchContext.rewriteAccessibilityCalls(
    methodName: String,
    parameters: List<String>,
    returnType: String,
    targetMethod: String,
) {
    methodCall(
        name = methodName,
        parameters = parameters,
        returnType = returnType,
    ).matchAllMethodIndicesForEach(requireMatches = false) { index ->
        if (definingClass.startsWith(EXTENSION_PREFIX)) return@matchAllMethodIndicesForEach
        val insn = getInstruction(index)
        if (insn.opcode == Opcode.INVOKE_SUPER || insn.opcode == Opcode.INVOKE_SUPER_RANGE) {
            return@matchAllMethodIndicesForEach
        }
        val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference
            ?: return@matchAllMethodIndicesForEach
        if (!isAccessibilityServiceType(ref.definingClass)) return@matchAllMethodIndicesForEach
        replaceCallAt(index, targetMethod)
    }
}
