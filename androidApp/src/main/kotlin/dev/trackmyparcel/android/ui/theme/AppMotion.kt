package dev.trackmyparcel.android.ui.theme

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry

/**
 * Single owner of app-wide expressive motion springs, durations, and transitions.
 */
object AppMotion {
    const val STANDARD_MS = 280
    const val QUICK_MS = 180
    val EmphasizedEasing = FastOutSlowInEasing

    fun progressSpring() = spring<Float>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessLow
    )

    fun pressSpring() = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun colorSpec() = tween<Color>(durationMillis = STANDARD_MS)

    val slideSpec = tween<IntOffset>(durationMillis = STANDARD_MS, easing = EmphasizedEasing)
    val fadeSpec = tween<Float>(durationMillis = QUICK_MS, easing = EmphasizedEasing)

    val enterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideInHorizontally(animationSpec = slideSpec) { width -> width / 4 } +
            fadeIn(fadeSpec) +
            scaleIn(initialScale = 0.96f, animationSpec = tween(STANDARD_MS))
    }

    val exitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutHorizontally(animationSpec = slideSpec) { width -> -width / 6 } +
            fadeOut(fadeSpec) +
            scaleOut(targetScale = 0.96f, animationSpec = tween(STANDARD_MS))
    }

    val popEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideInHorizontally(animationSpec = slideSpec) { width -> -width / 6 } +
            fadeIn(fadeSpec) +
            scaleIn(initialScale = 0.96f, animationSpec = tween(STANDARD_MS))
    }

    val popExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutHorizontally(animationSpec = slideSpec) { width -> width / 4 } +
            fadeOut(fadeSpec) +
            scaleOut(targetScale = 0.96f, animationSpec = tween(STANDARD_MS))
    }
}
