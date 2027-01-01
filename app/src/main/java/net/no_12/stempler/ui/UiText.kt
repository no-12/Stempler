package net.no_12.stempler.ui

import android.content.res.Resources
import androidx.annotation.ArrayRes
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.io.Serializable

/** A text for the user that can be put together without a Context. Arguments may be texts themselves. */
sealed interface UiText : Serializable {
    data class Plain(val text: String) : UiText
    data class Resource(@param:StringRes val id: Int, val args: List<Any>) : UiText
    data class Counted(@param:PluralsRes val id: Int, val count: Int, val args: List<Any>) : UiText
    data class Item(@param:ArrayRes val id: Int, val index: Int) : UiText
    data class Joined(val parts: List<UiText>, val separator: String) : UiText
}

fun textOf(@StringRes id: Int, vararg args: Any): UiText = UiText.Resource(id, args.toList())

/** The count is the first argument of the text. */
fun countedText(@PluralsRes id: Int, count: Int, vararg args: Any): UiText = UiText.Counted(id, count, listOf(count) + args)

fun List<UiText>.joined(separator: String): UiText = UiText.Joined(this, separator)

fun UiText.resolve(resources: Resources): String {
    fun List<Any>.resolved() = map { if (it is UiText) it.resolve(resources) else it }.toTypedArray()
    return when (this) {
        is UiText.Plain -> text
        is UiText.Resource -> if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args.resolved())
        is UiText.Counted -> resources.getQuantityString(id, count, *args.resolved())
        is UiText.Item -> resources.getStringArray(id)[index]
        is UiText.Joined -> parts.joinToString(separator) { it.resolve(resources) }
    }
}

@Composable
@ReadOnlyComposable
fun UiText.asString(): String {
    LocalConfiguration.current // resolved again when the language changes
    return resolve(LocalContext.current.resources)
}
