package com.example.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Formats raw digit text with Indonesian 3-digit thousand-separator dots (e.g., "1500000" -> "1.500.000")
 * while keeping an exact bidirectional OffsetMapping so the user can freely tap or drag the cursor
 * handle anywhere in the number to edit mid-string without clearing the whole value.
 */
class RupiahThousandVisualTransformation : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val (formatted, origToTrans, transToOrig) = buildTransformation(raw)

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val safe = offset.coerceIn(0, origToTrans.lastIndex)
                return origToTrans[safe]
            }

            override fun transformedToOriginal(offset: Int): Int {
                val safe = offset.coerceIn(0, transToOrig.lastIndex)
                return transToOrig[safe]
            }
        }

        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }

    internal data class TransformationResult(
        val formatted: String,
        val originalToTransformed: IntArray,
        val transformedToOriginal: IntArray,
    )

    companion object {
        internal fun buildTransformation(raw: String): TransformationResult {
            val n = raw.length
            val sb = StringBuilder(n + n / 3)
            val origToTrans = IntArray(n + 1)
            val transToOrigList = ArrayList<Int>(n + n / 3 + 1)

            origToTrans[0] = 0
            transToOrigList.add(0)

            for (i in 0 until n) {
                if (i > 0 && (n - i) % 3 == 0) {
                    sb.append('.')
                    transToOrigList.add(i)
                }
                sb.append(raw[i])
                origToTrans[i + 1] = sb.length
                transToOrigList.add(i + 1)
            }

            return TransformationResult(
                formatted = sb.toString(),
                originalToTransformed = origToTrans,
                transformedToOriginal = transToOrigList.toIntArray(),
            )
        }
    }
}

@Composable
fun RupiahOutlinedTextField(
    digitsValue: String,
    onDigitsChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    prefixText: String = "Rp ",
    maxDigits: Int = 13,
    placeholderText: String? = "0",
    supportingText: (@Composable () -> Unit)? = null,
) {
    val visualTransformation = remember { RupiahThousandVisualTransformation() }

    OutlinedTextField(
        value = digitsValue,
        onValueChange = { incoming ->
            onDigitsChange(incoming.filter(Char::isDigit).take(maxDigits))
        },
        label = { Text(label) },
        placeholder = placeholderText?.let { text -> { Text(text) } },
        prefix = { Text(prefixText) },
        supportingText = supportingText,
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = modifier,
    )
}
