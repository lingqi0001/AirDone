package com.moss.calendar.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.icons.GlasmioChevrons
import io.github.neoruaa.glasmio.icons.GlasmioIconResolver
import io.github.neoruaa.glasmio.icons.MaterialGlasmioIconResolver

private fun sfStroke(name: String, width: Float = 1.85f, builder: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(
            PathData(builder),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

private fun PathBuilder.roundedRect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
    moveTo(l + rad, t)
    lineTo(r - rad, t)
    curveTo(r - rad * 0.45f, t, r, t + rad * 0.45f, r, t + rad)
    lineTo(r, b - rad)
    curveTo(r, b - rad * 0.45f, r - rad * 0.45f, b, r - rad, b)
    lineTo(l + rad, b)
    curveTo(l + rad * 0.45f, b, l, b - rad * 0.45f, l, b - rad)
    lineTo(l, t + rad)
    curveTo(l, t + rad * 0.45f, l + rad * 0.45f, t, l + rad, t)
    close()
}

private object CalendarVectorIcons {
    // 顶部加号：精致苹果 SF Symbols 线条
    val Plus: ImageVector by lazy {
        sfStroke("CalPlus", 2.05f) {
            moveTo(12f, 4.6f); lineTo(12f, 19.4f)
            moveTo(4.6f, 12f); lineTo(19.4f, 12f)
        }
    }

    val Xmark: ImageVector by lazy {
        sfStroke("CalXmark", 2.05f) {
            moveTo(6.0f, 6.0f); lineTo(18.0f, 18.0f)
            moveTo(18.0f, 6.0f); lineTo(6.0f, 18.0f)
        }
    }

    val Checkmark: ImageVector by lazy {
        sfStroke("CalCheck", 2.35f) {
            moveTo(4.8f, 12.6f); lineTo(9.6f, 17.4f); lineTo(19.2f, 6.8f)
        }
    }

    // 顶部搜索放大镜：精致圆润 SF Symbols 比例
    val Search: ImageVector by lazy {
        sfStroke("CalSearch", 1.9f) {
            moveTo(10.6f, 3.8f)
            curveTo(14.36f, 3.8f, 17.4f, 6.84f, 17.4f, 10.6f)
            curveTo(17.4f, 14.36f, 14.36f, 17.4f, 10.6f, 17.4f)
            curveTo(6.84f, 17.4f, 3.8f, 14.36f, 3.8f, 10.6f)
            curveTo(3.8f, 6.84f, 6.84f, 3.8f, 10.6f, 3.8f)
            close()
            moveTo(15.6f, 15.6f); lineTo(20.2f, 20.2f)
        }
    }

    // 底部日历列表图标（对照 2025年.png / 04）：圆角外框 + 顶部实心横栏 + 4x3 精致方格点阵
    val CalendarDrawer: ImageVector by lazy {
        ImageVector.Builder("CalDrawer", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                PathData {
                    roundedRect(3.2f, 4.2f, 20.8f, 19.8f, 3.0f)
                },
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .addPath(
                PathData {
                    // 顶部实心标题栏
                    moveTo(3.2f, 7.2f)
                    curveTo(3.2f, 5.5f, 4.5f, 4.2f, 6.2f, 4.2f)
                    lineTo(17.8f, 4.2f)
                    curveTo(19.5f, 4.2f, 20.8f, 5.5f, 20.8f, 7.2f)
                    lineTo(20.8f, 8.6f)
                    lineTo(3.2f, 8.6f)
                    close()
                    // 4x3 日期点阵
                    val cols = floatArrayOf(6.6f, 10.2f, 13.8f, 17.4f)
                    val rows = floatArrayOf(11.3f, 14.1f, 16.9f)
                    val half = 0.85f
                    for (cy in rows) {
                        for (cx in cols) {
                            roundedRect(cx - half, cy - half, cx + half, cy + half, 0.35f)
                        }
                    }
                },
                fill = SolidColor(Color.Black),
            )
            .build()
    }

    // 底部收件箱托盘图标（对照 2025年.png / 04）：宽梯形敞口托盘 + 居中浅弧凹槽
    val InboxTray: ImageVector by lazy {
        sfStroke("CalInbox", 1.75f) {
            moveTo(3.2f, 13.2f)
            lineTo(5.6f, 6.4f)
            curveTo(6.0f, 5.3f, 7.0f, 4.6f, 8.2f, 4.6f)
            lineTo(15.8f, 4.6f)
            curveTo(17.0f, 4.6f, 18.0f, 5.3f, 18.4f, 6.4f)
            lineTo(20.8f, 13.2f)
            lineTo(20.8f, 17.0f)
            curveTo(20.8f, 18.5f, 19.6f, 19.6f, 18.1f, 19.6f)
            lineTo(5.9f, 19.6f)
            curveTo(4.4f, 19.6f, 3.2f, 18.5f, 3.2f, 17.0f)
            close()
            moveTo(3.4f, 13.2f)
            lineTo(8.5f, 13.2f)
            curveTo(9.1f, 14.9f, 10.4f, 15.8f, 12.0f, 15.8f)
            curveTo(13.6f, 15.8f, 14.9f, 14.9f, 15.5f, 13.2f)
            lineTo(20.6f, 13.2f)
        }
    }

    // 紧凑模式图标（对照 04-月视图-视图模式切换菜单.png）：横向圆角胶囊内含 3 条竖向分隔线
    val ViewModeCompact: ImageVector by lazy {
        sfStroke("CalModeCompact", 1.75f) {
            roundedRect(3.2f, 7.8f, 20.8f, 16.2f, 3.4f)
            moveTo(7.8f, 8.0f); lineTo(7.8f, 16.0f)
            moveTo(12.0f, 8.0f); lineTo(12.0f, 16.0f)
            moveTo(16.2f, 8.0f); lineTo(16.2f, 16.0f)
        }
    }

    // 叠放模式图标（对照 04-月视图-视图模式切换菜单.png）：上下两个圆角宽胶囊叠放
    val ViewModeStacked: ImageVector by lazy {
        sfStroke("CalModeStacked", 1.75f) {
            roundedRect(3.6f, 5.2f, 20.4f, 10.6f, 2.5f)
            roundedRect(3.6f, 13.4f, 20.4f, 18.8f, 2.5f)
        }
    }

    // 详细信息模式图标（对照 04-月视图-视图模式切换菜单.png）：上下两个卡片内各带横向文字线
    val ViewModeDetails: ImageVector by lazy {
        sfStroke("CalModeDetails", 1.75f) {
            roundedRect(3.8f, 4.4f, 20.2f, 10.6f, 2.2f)
            roundedRect(3.8f, 13.4f, 20.2f, 19.6f, 2.2f)
            moveTo(6.8f, 7.5f); lineTo(14.6f, 7.5f)
            moveTo(6.8f, 16.5f); lineTo(12.8f, 16.5f)
        }
    }

    // 列表模式图标（对照 04-月视图-视图模式切换菜单.png）：上方圆角月历框 + 下方两条列表横线
    val ViewModeList: ImageVector by lazy {
        sfStroke("CalModeList", 1.75f) {
            roundedRect(4.0f, 4.2f, 20.0f, 11.4f, 2.2f)
            moveTo(4.4f, 15.2f); lineTo(19.6f, 15.2f)
            moveTo(4.4f, 19.0f); lineTo(19.6f, 19.0f)
        }
    }

    // 日视图-单日图标（对照录屏 00:05）：圆角外框 + 顶部短横 + 中间时间块
    val DaySingle: ImageVector by lazy {
        sfStroke("CalDaySingle", 1.75f) {
            roundedRect(4.2f, 4.2f, 19.8f, 19.8f, 3.0f)
            moveTo(7.4f, 8.6f); lineTo(16.6f, 8.6f)
            roundedRect(7.4f, 11.8f, 16.6f, 16.6f, 1.4f)
        }
    }

    // 日视图-多日图标（对照录屏 00:06）：左右双列并排圆角矩形
    val DayMulti: ImageVector by lazy {
        sfStroke("CalDayMulti", 1.75f) {
            roundedRect(3.6f, 4.4f, 20.4f, 19.6f, 3.0f)
            moveTo(12.0f, 4.6f); lineTo(12.0f, 19.4f)
        }
    }

    // 日视图-列表图标（对照录屏 00:07）：三条带圆点的日程列表行
    val DayList: ImageVector by lazy {
        ImageVector.Builder("CalDayList", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                PathData {
                    moveTo(9.2f, 7.2f); lineTo(19.8f, 7.2f)
                    moveTo(9.2f, 12.0f); lineTo(19.8f, 12.0f)
                    moveTo(9.2f, 16.8f); lineTo(19.8f, 16.8f)
                },
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .addPath(
                PathData {
                    val ys = floatArrayOf(7.2f, 12.0f, 16.8f)
                    for (cy in ys) {
                        roundedRect(4.1f, cy - 1.15f, 6.4f, cy + 1.15f, 1.15f)
                    }
                },
                fill = SolidColor(Color.Black),
            )
            .build()
    }
}

object CalendarIconResolver : GlasmioIconResolver {
    override fun resolve(systemName: String): ImageVector = when (systemName) {
        "plus" -> CalendarVectorIcons.Plus
        "xmark" -> CalendarVectorIcons.Xmark
        "checkmark" -> CalendarVectorIcons.Checkmark
        "magnifyingglass" -> CalendarVectorIcons.Search
        "calendar" -> CalendarVectorIcons.CalendarDrawer
        "calendar.badge.plus" -> Icons.Rounded.CalendarMonth
        "tray" -> CalendarVectorIcons.InboxTray
        "square.grid.2x2", "square.grid.3x3" -> CalendarVectorIcons.ViewModeCompact
        "rectangle.stack" -> CalendarVectorIcons.ViewModeStacked
        "rectangle.grid.1x2", "calendar.day.timeline.left" -> CalendarVectorIcons.ViewModeDetails
        "list.bullet", "list.bullet.below.rectangle" -> CalendarVectorIcons.ViewModeList
        "day.single" -> CalendarVectorIcons.DaySingle
        "day.multi" -> CalendarVectorIcons.DayMulti
        "day.list" -> CalendarVectorIcons.DayList
        "list.dash" -> Icons.Rounded.ViewAgenda
        "rectangle.split.1x2" -> Icons.Rounded.ViewDay
        "star.fill" -> Icons.Rounded.Star
        "chevron.left" -> GlasmioChevrons.Left
        "chevron.backward" -> GlasmioChevrons.Backward
        "chevron.right" -> GlasmioChevrons.Right
        "chevron.forward" -> GlasmioChevrons.Forward
        "chevron.down" -> GlasmioChevrons.Down
        "chevron.up" -> GlasmioChevrons.Up
        "chevron.up.chevron.down" -> Icons.Rounded.UnfoldMore
        "info.circle" -> Icons.Outlined.Info
        "bell" -> Icons.Outlined.Notifications
        "bell.fill", "bell.badge" -> Icons.Rounded.Notifications
        "alarm", "alarm.fill" -> Icons.Rounded.Alarm
        "car" -> Icons.Rounded.DirectionsCar
        "repeat" -> Icons.Rounded.Repeat
        "location", "mappin.and.ellipse" -> Icons.Outlined.LocationOn
        "location.fill" -> Icons.Rounded.LocationOn
        "person.2" -> Icons.Rounded.Group
        "paperclip" -> Icons.Rounded.AttachFile
        "link" -> Icons.Rounded.Link
        "camera" -> Icons.Rounded.CameraAlt
        "photo" -> Icons.Rounded.PhotoLibrary
        "doc.viewfinder" -> Icons.Rounded.DocumentScanner
        "text.viewfinder" -> Icons.Rounded.TextFields
        "flag" -> Icons.Outlined.Flag
        "flag.fill" -> Icons.Rounded.Flag
        "number" -> Icons.Rounded.Tag
        "clock" -> Icons.Rounded.Schedule
        "globe" -> Icons.Rounded.Public
        "translate" -> Icons.Outlined.Translate
        "mic", "mic.fill" -> Icons.Rounded.Mic
        "gift", "birthday.cake" -> Icons.Rounded.Cake
        "checkmark.circle" -> Icons.Outlined.CheckCircle
        "inbox" -> Icons.Rounded.Inbox
        "gearshape" -> Icons.Outlined.Settings
        "doc.on.doc" -> Icons.Outlined.ContentCopy
        "icloud", "icloud.fill" -> Icons.Outlined.Cloud
        "arrow.triangle.2.circlepath" -> Icons.Outlined.Sync
        "lock.shield" -> Icons.Rounded.Security
        "checkmark.shield" -> Icons.Outlined.VerifiedUser
        "exclamationmark.circle" -> Icons.Rounded.ErrorOutline
        "house", "house.fill" -> Icons.Rounded.Home
        "ellipsis" -> Icons.Rounded.MoreHoriz
        else -> MaterialGlasmioIconResolver.resolve(systemName)
    }
}
