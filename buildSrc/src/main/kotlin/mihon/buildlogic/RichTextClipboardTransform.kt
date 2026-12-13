package mihon.buildlogic

import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.InstrumentationParameters
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

abstract class RichTextClipboardTransform : AsmClassVisitorFactory<InstrumentationParameters.None> {

    override fun isInstrumentable(classData: ClassData): Boolean {
        return classData.className == TARGET_CLASS
    }

    override fun createClassVisitor(
        classContext: ClassContext,
        nextClassVisitor: ClassVisitor,
    ): ClassVisitor {
        return object : ClassVisitor(Opcodes.ASM9, nextClassVisitor) {
            private var hasGetClipboardManager = false

            override fun visit(
                version: Int,
                access: Int,
                name: String?,
                signature: String?,
                superName: String?,
                interfaces: Array<out String>?,
            ) {
                val updatedInterfaces = if (interfaces == null) {
                    arrayOf(ANDROID_CLIPBOARD)
                } else if (ANDROID_CLIPBOARD in interfaces) {
                    interfaces
                } else {
                    arrayOf(*interfaces, ANDROID_CLIPBOARD)
                }
                super.visit(version, access, name, signature, superName, updatedInterfaces)
            }

            override fun visitMethod(
                access: Int,
                name: String?,
                descriptor: String?,
                signature: String?,
                exceptions: Array<out String>?,
            ): MethodVisitor? {
                if (name == "getClipboardManager" && descriptor == GET_CLIPBOARD_MANAGER_DESC) {
                    hasGetClipboardManager = true
                }
                return super.visitMethod(access, name, descriptor, signature, exceptions)
            }

            override fun visitEnd() {
                if (!hasGetClipboardManager) {
                    val mv = cv.visitMethod(
                        Opcodes.ACC_PUBLIC,
                        "getClipboardManager",
                        GET_CLIPBOARD_MANAGER_DESC,
                        null,
                        null,
                    )
                    mv.visitCode()
                    mv.visitVarInsn(Opcodes.ALOAD, 0)
                    mv.visitFieldInsn(
                        Opcodes.GETFIELD,
                        TARGET_INTERNAL_NAME,
                        "clipboard",
                        "Landroidx/compose/ui/platform/Clipboard;",
                    )
                    mv.visitMethodInsn(
                        Opcodes.INVOKEINTERFACE,
                        "androidx/compose/ui/platform/Clipboard",
                        "getNativeClipboard",
                        GET_CLIPBOARD_MANAGER_DESC,
                        true,
                    )
                    mv.visitInsn(Opcodes.ARETURN)
                    mv.visitMaxs(1, 1)
                    mv.visitEnd()
                }
                super.visitEnd()
            }
        }
    }

    private companion object {
        const val TARGET_CLASS = "com.mohamedrejeb.richeditor.clipboard.AndroidRichTextClipboardManager"
        const val TARGET_INTERNAL_NAME = "com/mohamedrejeb/richeditor/clipboard/AndroidRichTextClipboardManager"
        const val ANDROID_CLIPBOARD = "androidx/compose/ui/platform/AndroidClipboard"
        const val GET_CLIPBOARD_MANAGER_DESC = "()Landroid/content/ClipboardManager;"
    }
}
