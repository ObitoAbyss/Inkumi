@file:Suppress("NOTHING_TO_INLINE")

package eu.kanade.tachiyomi.util.view

import android.app.Activity
import android.content.ContextWrapper
import android.content.res.Resources
import android.graphics.Rect
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.MenuRes
import androidx.appcompat.widget.PopupMenu
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import eu.kanade.presentation.theme.TachiyomiTheme
import eu.kanade.tachiyomi.R
import mihon.app.di.appGraph

/**
 * Fixed [MotionDurationScale] installed on window recomposers so Compose animations run at a
 * consistent pace independent of Android's system Window / Transition / Animator duration scales.
 */
@Stable
class AppMotionDurationScale(initialScale: Float = 1.0f) : MotionDurationScale {
    override var scaleFactor: Float by mutableFloatStateOf(initialScale)
}

/**
 * Installs (or reuses) a lifecycle-aware window [Recomposer] pinned to [AppMotionDurationScale]
 * on [ComponentActivity.getWindow]'s decorView so dialogs, popups, and sheets inherit it too.
 */
fun ComponentActivity.installFixedMotionRecomposer(): Recomposer {
    val decorView = window.decorView
    val existing = decorView.compositionContext as? Recomposer
    if (existing != null) return existing
    return decorView.createLifecycleAwareWindowRecomposer(
        coroutineContext = AppMotionDurationScale(1.0f),
        lifecycle = lifecycle,
    ).also {
        decorView.compositionContext = it
    }
}

private fun android.content.Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun android.content.Context.findLifecycleOwner(): LifecycleOwner? {
    var current = this
    while (current is ContextWrapper) {
        if (current is LifecycleOwner) return current
        current = current.baseContext
    }
    return null
}

inline fun ComponentActivity.setComposeContent(
    parent: CompositionContext? = null,
    crossinline content: @Composable () -> Unit,
) {
    val rootParent = parent ?: installFixedMotionRecomposer()
    setContent(rootParent) {
        TachiyomiTheme {
            CompositionLocalProvider(
                LocalTextStyle provides MaterialTheme.typography.bodySmall,
                LocalContentColor provides MaterialTheme.colorScheme.onBackground,
                LocalMetroViewModelFactory provides appGraph.viewModelFactory,
            ) {
                content()
            }
        }
    }
}

fun ComposeView.setComposeContent(
    content: @Composable () -> Unit,
) {
    setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
    val lifecycleOwner = findViewTreeLifecycleOwner() ?: context.findLifecycleOwner()
    if (lifecycleOwner != null) {
        val targetView = context.findActivity()?.window?.decorView ?: this
        val rootRecomposer = (targetView.compositionContext as? Recomposer)
            ?: targetView.createLifecycleAwareWindowRecomposer(
                coroutineContext = AppMotionDurationScale(1.0f),
                lifecycle = lifecycleOwner.lifecycle,
            ).also {
                targetView.compositionContext = it
            }
        setParentCompositionContext(rootRecomposer)
    }
    setContent {
        TachiyomiTheme {
            CompositionLocalProvider(
                LocalTextStyle provides MaterialTheme.typography.bodySmall,
                LocalContentColor provides MaterialTheme.colorScheme.onBackground,
            ) {
                content()
            }
        }
    }
}

/**
 * Shows a popup menu on top of this view.
 *
 * @param menuRes menu items to inflate the menu with.
 * @param initMenu function to execute when the menu after is inflated.
 * @param onMenuItemClick function to execute when a menu item is clicked.
 */
inline fun View.popupMenu(
    @MenuRes menuRes: Int,
    noinline initMenu: (Menu.() -> Unit)? = null,
    noinline onMenuItemClick: MenuItem.() -> Unit,
): PopupMenu {
    val popup = PopupMenu(context, this, Gravity.NO_GRAVITY, R.attr.actionOverflowMenuStyle, 0)
    popup.menuInflater.inflate(menuRes, popup.menu)

    if (initMenu != null) {
        popup.menu.initMenu()
    }
    popup.setOnMenuItemClickListener {
        it.onMenuItemClick()
        true
    }

    popup.show()
    return popup
}

fun View?.isVisibleOnScreen(): Boolean {
    if (this == null) {
        return false
    }
    if (!this.isShown) {
        return false
    }
    val actualPosition = Rect()
    this.getGlobalVisibleRect(actualPosition)
    val screen =
        Rect(0, 0, Resources.getSystem().displayMetrics.widthPixels, Resources.getSystem().displayMetrics.heightPixels)
    return actualPosition.intersect(screen)
}
