package com.khetantechnologies.urjaadmin

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class ThrowsAnnotationGuardTest {
    @Test
    fun publicSuspendFunctionsDeclareThrowsAnnotations() {
        val sourceRoot = File("src/commonMain/kotlin")
        val declarations = sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { sourceFile ->
                val lines = sourceFile.readLines()
                lines.mapIndexedNotNull { index, line ->
                    if (Regex("""^\s*(?:public\s+)?suspend fun\b""").containsMatchIn(line)) {
                        val annotationContext = lines
                            .subList((index - 3).coerceAtLeast(0), index + 1)
                            .joinToString("\n")
                        sourceFile to (line to annotationContext)
                    } else {
                        null
                    }
                }
            }
            .toList()

        val missingAnnotations = declarations.filter { (sourceFile, declaration) ->
            "@Throws(" !in declaration.second
        }.map { (sourceFile, declaration) ->
            "${sourceFile.path}: ${declaration.first.trim()}"
        }

        assertTrue(
            missingAnnotations.isEmpty(),
            "Public suspend functions must declare @Throws:\n${missingAnnotations.joinToString("\n")}",
        )
    }
}
