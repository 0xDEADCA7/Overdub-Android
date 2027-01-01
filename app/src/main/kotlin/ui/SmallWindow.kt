package app.overdub.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer

/** Показывается ли приложение сейчас окошком поверх других. Кнопки в нём рисует сам Android. */
@Composable
internal fun isInSmallWindow(): Boolean {
    val activity = LocalActivity.current as? ComponentActivity ?: return false
    var small by remember { mutableStateOf(activity.isInPictureInPictureMode) }
    DisposableEffect(activity) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { small = it.isInPictureInPictureMode }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
    }
    return small
}

/** Сообщает Android форму ролика [shape] и можно ли открыть окошко, когда приложение свернут. */
@Composable
internal fun SmallWindow(shape: Float, isOn: Boolean) {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity, shape, isOn) {
        activity.describe(shape, isOn && shape > 0)
        onDispose { activity.describe(shape, false) }
    }
}

internal fun Activity.openSmallWindow() {
    if (hasSmallWindow()) enterPictureInPictureMode(PictureInPictureParams.Builder().build())
}

private fun Activity.describe(shape: Float, auto: Boolean) {
    if (!hasSmallWindow()) return
    val params = PictureInPictureParams.Builder()
    // Слишком вытянутое окошко Android открыть откажется.
    if (shape > 0) params.setAspectRatio(Rational((shape.coerceIn(0.42f, 2.38f) * 1000).toInt(), 1000))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) params.setAutoEnterEnabled(auto)
    setPictureInPictureParams(params.build())
}

private fun Activity.hasSmallWindow() = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
