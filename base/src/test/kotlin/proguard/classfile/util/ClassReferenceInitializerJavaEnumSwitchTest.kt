package proguard.classfile.util

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import proguard.classfile.Clazz
import proguard.classfile.constant.Constant
import proguard.classfile.constant.StringConstant
import proguard.classfile.constant.visitor.AllConstantVisitor
import proguard.classfile.constant.visitor.ConstantVisitor
import proguard.classfile.editor.ClassReferenceFixer
import proguard.classfile.editor.MemberReferenceFixer
import proguard.testutils.ClassPoolBuilder
import proguard.testutils.JavaSource
import proguard.testutils.RequiresJavaExtension

class ClassReferenceInitializerJavaEnumSwitchTest : FreeSpec({
    extensions(RequiresJavaExtension(from = 21))

    "Given a switch with enum constants as labels and a selector of an interface type" - {
        val (programClassPool, _) = ClassPoolBuilder.fromSource(
            JavaSource(
                "Test.java",
                """
                public class Test {
                    public interface Shape {}

                    public enum RoundShape implements Shape { CIRCLE, ELLIPSE }

                    public enum AngularShape implements Shape { SQUARE }

                    public static String test() {
                        return describe(RoundShape.CIRCLE) + ", "
                            + describe(RoundShape.ELLIPSE) + ", "
                            + describe(AngularShape.SQUARE) + ", "
                            + describe(new Shape() {});
                    }

                    private static String describe(Shape shape) {
                        return switch (shape) {
                            case RoundShape.CIRCLE -> "circle";
                            case RoundShape.ELLIPSE -> "ellipse";
                            case AngularShape.SQUARE -> "square";
                            default -> "other";
                        };
                    }
                }
                """.trimIndent(),
            ),
        )

        "Then the names of the enum classes should refer to the enum classes" {
            val referencedClasses = mutableMapOf<String, Clazz?>()

            programClassPool.getClass("Test").accept(
                AllConstantVisitor(
                    object : ConstantVisitor {
                        override fun visitAnyConstant(clazz: Clazz, constant: Constant) {}

                        override fun visitStringConstant(clazz: Clazz, stringConstant: StringConstant) {
                            stringConstant.referencedClass?.let { referencedClasses[stringConstant.getString(clazz)] = it }
                        }
                    },
                ),
            )

            referencedClasses.toList() shouldContainExactly listOf(
                "Test\$RoundShape" to programClassPool.getClass("Test\$RoundShape"),
                "Test\$AngularShape" to programClassPool.getClass("Test\$AngularShape"),
            )
        }

        "Then the switch should still work after renaming the enum classes" {
            programClassPool.classesAccept(
                ClassRenamer {
                    when (it.name) {
                        "Test\$RoundShape" -> "a"
                        "Test\$AngularShape" -> "b"
                        else -> it.name
                    }
                },
            )
            programClassPool.classesAccept(ClassReferenceFixer(false))
            programClassPool.classesAccept(MemberReferenceFixer(false))

            val testClass = ClassPoolClassLoader(programClassPool.refreshedCopy()).loadClass("Test")

            testClass.getMethod("test").invoke(null) shouldBe "circle, ellipse, square, other"
        }
    }
})
