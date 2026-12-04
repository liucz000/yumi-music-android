package yumi.music.app.design

import androidx.compose.runtime.staticCompositionLocalOf
import com.kyant.backdrop.Backdrop

/** Ambient 录制的整屏背景，玻璃面板通过它做真实折射与模糊。 */
val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }
