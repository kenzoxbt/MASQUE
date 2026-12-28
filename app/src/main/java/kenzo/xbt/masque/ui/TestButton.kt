package kenzo.xbt.masque.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import kenzo.xbt.masque.data.ServerConfig
import kenzo.xbt.masque.R

/** The Test button of a configuration; the outcome replaces its label, and the detail shows beneath it. */
@Composable
fun TestButton(context: Context, config: ServerConfig, status: TestStatus?, modifier: Modifier = Modifier) {
    val (label, color) = when (status) {
        null -> stringResource(R.string.test) to Palette.Blue
        TestStatus.Running -> stringResource(R.string.cancel_test) to Palette.Coral
        is TestStatus.Done -> if (status.ok) "${status.pingMs} ms" to Palette.Green else stringResource(R.string.test_failed_retry) to Palette.Coral
    }
    Column(modifier, horizontalAlignment = Alignment.End) {
        PillButton(
            text = label,
            onClick = {
                if (status == TestStatus.Running) TestController.cancel(config.id) else TestController.run(context, config)
            },
            color = color,
        )
        if (status is TestStatus.Done) {
            Text(
                status.detail,
                color = Palette.TextMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
