package app.revanced.patches.rif.gallery

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.fingerprint
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import app.revanced.patches.rif.ads.platinumAdSlotFixPatch
import app.revanced.patches.rif.shared.RIF_COMPATIBILITY
import app.revanced.patches.rif.shared.classes
import app.revanced.patches.rif.shared.proxy
import app.revanced.patches.rif.shared.requireScratchRegister
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction

// Ported from notBrian2/revanced-rif-fixes ("Fix Reddit galleries", GPL-3.0) to this bundle's
// Morphe patch API. Reddit answers rif's /api/info requests with 403 "Blocked" since Oct 2026,
// and rif loads a gallery's post through /api/info, so galleries fail to open before the
// "Repair broken gallery images" parser hook ever sees a response. This patch rewrites the
// request to /comments (see GalleryFix.java); the repair patch then handles failed images in
// the reply as before.

private const val EXTENSION = "Lapp/revanced/extension/rif/GalleryFix;"
private const val STRING = "Ljava/lang/String;"

// OkHttp's Request.Builder (okhttp3.Request$Builder), which every rif request goes through.
// The same obfuscated names in the free and Platinum builds.
private const val REQUEST_BUILDER = "Lokhttp3/c0\$a;"

private fun builderMethodFingerprint(name: String, parameters: List<String>, returnType: String) =
    fingerprint {
        custom { method, classDef ->
            classDef.type == REQUEST_BUILDER &&
                method.name == name &&
                method.returnType == returnType &&
                method.parameterTypes.map { it.toString() } == parameters
        }
    }

// Request.Builder.url(String) and Request.Builder.build().
private val requestUrlFingerprint = builderMethodFingerprint("x", listOf(STRING), REQUEST_BUILDER)
private val requestBuildFingerprint = builderMethodFingerprint("b", emptyList(), "Lokhttp3/c0;")

/**
 * Obfuscated names in rif's request task that differ between the free and Platinum builds.
 * The task (free h3.c, Platinum i3.c) sends every rif request in `G()`, stores the status code
 * in `n:I` and reads the body; the headers call right before the status store is how the
 * okhttp3 Response register is found.
 */
private class RequestSymbols(val task: String, val responseHeaders: String)

private val REQUEST_BUILDS = listOf(
    RequestSymbols(task = "Lh3/c;", responseHeaders = "E"), // free
    RequestSymbols(task = "Li3/c;", responseHeaders = "C"), // Platinum
)

/** The symbol set of the app being patched, told apart by which request task it contains. */
private fun BytecodePatchContext.requestSymbols(): RequestSymbols {
    val matching = REQUEST_BUILDS.filter { symbols ->
        classes.any { classDef ->
            classDef.type == symbols.task && classDef.methods.any { method ->
                method.name == "G" && method.parameterTypes.isEmpty() &&
                    method.returnType == "Ljava/lang/Object;"
            }
        }
    }
    return matching.singleOrNull()
        ?: throw PatchException("rif request task not found: matched ${matching.size} builds")
}

/** A method by its class and exact signature; throws if it isn't there. */
private fun BytecodePatchContext.method(
    type: String,
    name: String,
    parameters: List<String>,
    returnType: String,
): MutableMethod {
    val classDef = classes.firstOrNull { it.type == type } ?: throw PatchException("$type not found")
    return proxy(classDef).mutableClass.methods.firstOrNull { method ->
        method.name == name &&
            method.returnType == returnType &&
            method.parameterTypes.map { it.toString() } == parameters
    } ?: throw PatchException("$type->$name(${parameters.joinToString("")})$returnType not found")
}

/** True if this instruction references exactly [reference] (a method, field, string or type). */
private fun Instruction.references(reference: String) =
    (this as? ReferenceInstruction)?.reference?.toString() == reference

/** The index of the only instruction in this method matching [predicate]; throws otherwise. */
private fun MutableMethod.indexOfOnly(what: String, predicate: (Instruction) -> Boolean): Int {
    val matches = instructions.withIndex().filter { predicate(it.value) }.map { it.index }
    if (matches.size != 1) {
        throw PatchException("$definingClass->$name: expected one $what, found ${matches.size}")
    }
    return matches.single()
}

/**
 * Switches rewritten requests to GET in Request.Builder.build() when GalleryFix.forceGet says
 * so, dropping rif's form body.
 */
private val galleryForceGetPatch = bytecodePatch {
    compatibleWith(*RIF_COMPATIBILITY)
    extendWith("extensions/extension.mpe")

    execute {
        val build = requestBuildFingerprint.method
        // Uses v0, which build() only sets later.
        build.addInstructionsWithLabels(
            0,
            """
                invoke-virtual { p0 }, $REQUEST_BUILDER->l()Lokhttp3/x;
                move-result-object v0
                invoke-static { v0 }, $EXTENSION->forceGet(Ljava/lang/Object;)Z
                move-result v0
                if-eqz v0, :keep_method
                invoke-virtual { p0 }, $REQUEST_BUILDER->g()$REQUEST_BUILDER
            """,
            ExternalLabel("keep_method", build.instructions.first()),
        )
    }
}

/**
 * Converts a rewritten request's /comments reply back into the Listing shape rif expects from
 * /api/info (see GalleryFix.java), by hooking rif's request task where it reads the body.
 */
private val galleryResponsesPatch = bytecodePatch {
    compatibleWith(*RIF_COMPATIBILITY)
    extendWith("extensions/extension.mpe")
    dependsOn(galleryForceGetPatch)

    execute {
        val symbols = requestSymbols()
        val run = method(symbols.task, "G", emptyList(), "Ljava/lang/Object;")

        // Rewrite the task's request URI before anything builds a request from it. This is
        // the hook that fires with Patcheddit applied: Patcheddit relocates rif's OkHttp
        // references to its shaded OkHttp, so the stock Request.Builder.url hook in the
        // public patch never sees rif requests (verified in a patched APK: G() calls
        // app.morphe...okhttp3.Request$Builder.url/build, not Lokhttp3/c0$a;->x/b).
        // The task's only Uri field holds the request URI (free Lh3/c;->k).
        val uriField = classes.first { it.type == symbols.task }.fields
            .filter { it.type == "Landroid/net/Uri;" }
            .singleOrNull()
            ?: throw PatchException("${symbols.task}: expected one Uri field")
        requireScratchRegister(run)
        // p0 can be v16 or higher (17+ registers), which iget-object/iput-object cannot
        // address (4-bit registers); smali then drops those lines and the result crashes
        // with VerifyError. Copy `this` into a low local first (v1, like v0 an
        // uninitialized local at method entry, so clobbering it is safe) and address that.
        val implementation = run.implementation
            ?: throw PatchException("${symbols.task}->G has no implementation")
        if (implementation.registerCount - 1 < 2) {
            throw PatchException("${symbols.task}->G: need v0 and v1 as scratch locals")
        }
        run.addInstructions(
            0,
            """
                move-object/from16 v1, p0
                iget-object v0, v1, ${symbols.task}->${uriField.name}:Landroid/net/Uri;
                invoke-static { v0 }, $EXTENSION->uri(Landroid/net/Uri;)Landroid/net/Uri;
                move-result-object v0
                iput-object v0, v1, ${symbols.task}->${uriField.name}:Landroid/net/Uri;
            """,
        )

        // Switch rewritten requests to GET right before build() (reflective in the
        // extension: the Builder may be stock or Patcheddit's shaded one by then).
        // The build() reference is stock at patch time; accept the shaded form too.
        val build = run.indexOfOnly("Request.Builder.build() call") {
            it.opcode == Opcode.INVOKE_VIRTUAL &&
                (it.references("Lokhttp3/c0\$a;->b()Lokhttp3/c0;") ||
                    it.references(
                        "Lapp/morphe/extension/shared/http/libraries/okhttp3/Request\$Builder;" +
                            "->build()Lapp/morphe/extension/shared/http/libraries/okhttp3/Request;",
                    ))
        }
        val builderRegister = (run.instructions.elementAt(build) as FiveRegisterInstruction).registerC
        run.addInstructions(
            build,
            "invoke-static { v$builderRegister }, $EXTENSION->maybeForceGet(Ljava/lang/Object;)V",
        )

        // Once the status code is stored (iput into the task's n), the register read just
        // before holds the okhttp3 Response: remember its URL.
        val status = run.indexOfOnly("status code store") {
            it.opcode == Opcode.IPUT && it.references("${symbols.task}->n:I")
        }
        val response = run.instructions.take(status).lastOrNull {
            it.opcode == Opcode.INVOKE_VIRTUAL &&
                it.references("Lokhttp3/e0;->${symbols.responseHeaders}()Lokhttp3/w;")
        } ?: throw PatchException("${symbols.task}->G: response headers call not found before the status store")
        val responseRegister = (response as FiveRegisterInstruction).registerC
        run.addInstructions(status + 1, "invoke-static { v$responseRegister }, $EXTENSION->response(Ljava/lang/Object;)V")

        // The body stream: ResponseBody.byteStream() then move-result-object; wrap it. The
        // index is looked up after the insert above, so it already accounts for it.
        val stream = run.indexOfOnly("body stream call") {
            it.opcode == Opcode.INVOKE_VIRTUAL && it.references("Lokhttp3/f0;->a()Ljava/io/InputStream;")
        }
        val result = run.instructions.elementAt(stream + 1)
        if (result.opcode != Opcode.MOVE_RESULT_OBJECT) {
            throw PatchException("${symbols.task}->G: expected move-result-object after the body stream call")
        }
        val bodyRegister = (result as OneRegisterInstruction).registerA
        run.addInstructions(
            stream + 2,
            """
                invoke-static { v$bodyRegister }, $EXTENSION->body(Ljava/io/InputStream;)Ljava/io/InputStream;
                move-result-object v$bodyRegister
            """,
        )
    }
}

@Suppress("unused")
val fixRedditGalleriesPatch = bytecodePatch(
    name = "Fix Reddit galleries",
    description = "Fixes Reddit galleries failing to open since Reddit blocked /api/info for rif (Oct 2026). " +
        "rif loads the post from /comments instead.",
) {
    compatibleWith(*RIF_COMPATIBILITY)
    dependsOn(platinumAdSlotFixPatch, galleryResponsesPatch)
    extendWith("extensions/extension.mpe")

    execute {
        requestUrlFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p1 }, $EXTENSION->url($STRING)$STRING
                move-result-object p1
            """,
        )
    }
}
