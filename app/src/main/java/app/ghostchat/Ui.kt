package app.ghostchat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* One type scale: screen title 22, heading 14, feature name 15, subtitle 12. */
@Composable fun lu(id: Int) = ImageVector.vectorResource(id)
@Composable fun ScreenTitle(text: String) = Text(text, fontFamily = Serif, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
@Composable fun Heading(text: String) = Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = theme.sage,
    modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
@Composable fun Subtitle(text: String) = Text(text, fontSize = 12.sp, lineHeight = 16.sp, color = theme.text.copy(alpha = 0.75f), fontWeight = FontWeight.Normal)

@Composable
fun TopBar(title: String, back: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
        IconButton(onClick = back) { Icon(lu(R.drawable.lu_arrow_left), "Back") }
        Spacer(Modifier.width(8.dp))
        ScreenTitle(title)
    }
}

@Composable
fun SettingRow(icon: ImageVector?, title: String, subtitle: String? = null, onClick: () -> Unit,
    trailing: @Composable () -> Unit = { Icon(lu(R.drawable.lu_chevron_right), null) }) {
    val shape = RoundedCornerShape(if (subtitle == null) 50 else 30)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).background(theme.elevated)
        .border(1.dp, theme.line, shape).clickable(onClick = onClick).heightIn(min = 52.dp)
        .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = theme.accent); Spacer(Modifier.width(16.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) Subtitle(subtitle)
        }
        trailing()
    }
}
