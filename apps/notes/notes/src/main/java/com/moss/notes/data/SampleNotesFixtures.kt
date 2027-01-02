package com.moss.notes.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Sample fixtures closely mirroring the reference screenshots (01..38) for Compose Previews
 * and optional offline exploration before signing in to iCloud.
 */
object SampleNotesFixtures {
    private val zone = ZoneId.systemDefault()
    private fun epochToday(hour: Int, minute: Int): Long =
        LocalDate.now().atTime(LocalTime.of(hour, minute)).atZone(zone).toEpochSecond()

    private fun epochDate(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        LocalDate.of(year, month, day).atTime(LocalTime.of(hour, minute)).atZone(zone).toEpochSecond()

    val folders: List<NoteFolderModel> = listOf(
        NoteFolderModel(
            guid = CALL_RECORDINGS_FOLDER_GUID,
            title = "通话录音",
            account = NoteAccountType.CALL_RECORDINGS,
            count = 2,
            isCallRecordings = true,
        ),
        NoteFolderModel(
            guid = DEFAULT_ICLOUD_FOLDER_GUID,
            title = "备忘录",
            account = NoteAccountType.ICLOUD,
            count = 5,
            isDefault = true,
        ),
        NoteFolderModel(
            guid = LOCAL_ALL_FOLDER_GUID,
            title = "我的 iPhone 全部备忘录",
            account = NoteAccountType.LOCAL,
            count = 1,
            isVirtualAll = true,
        ),
        NoteFolderModel(
            guid = LOCAL_DEFAULT_FOLDER_GUID,
            title = "备忘录",
            account = NoteAccountType.LOCAL,
            count = 0,
            isDefault = true,
        ),
        NoteFolderModel(
            guid = LOCAL_RECOVERED_FOLDER_GUID,
            title = "已恢复备忘录",
            account = NoteAccountType.LOCAL,
            count = 1,
            isRecovered = true,
        ),
    )

    private val gingerBody = "I need ginger\n\n豆角茄子\n\n五花肉费大厨辣椒白木耳\n"
    private val gingerNote = NoteItemModel(
        guid = "sample-ginger",
        folderGuid = DEFAULT_ICLOUD_FOLDER_GUID,
        account = NoteAccountType.ICLOUD,
        title = "I need ginger",
        snippet = "豆角茄子",
        body = gingerBody,
        spans = listOf(
            NoteSpanModel(start = 0, length = 14, style = 0, bold = true),
            NoteSpanModel(start = 14, length = 6),
            NoteSpanModel(start = 20, length = 11),
            NoteSpanModel(start = gingerBody.length - 1, length = 1, style = 103, checked = false),
        ),
        createdAt = epochToday(10, 27),
        modifiedAt = epochToday(10, 27),
    )

    val gingerWithTable: NoteItemModel = gingerNote.copy(
        body = gingerBody + "\uFFFC\n",
        spans = gingerNote.spans + NoteSpanModel(
            start = gingerBody.length,
            length = 1,
            attachment = "att-table-1",
        ),
        attachments = listOf(
            NoteAttachmentModel(
                id = "att-table-1",
                kind = "table",
                name = "表格",
                tableRows = listOf(
                    listOf("", ""),
                    listOf("", ""),
                ),
            ),
        ),
    )

    val callRecordingNote1 = NoteItemModel(
        guid = "sample-call-1",
        folderGuid = DEFAULT_ICLOUD_FOLDER_GUID,
        account = NoteAccountType.ICLOUD,
        title = "Call Recording",
        snippet = "1个录音",
        body = "Call Recording\n\uFFFC",
        spans = listOf(
            NoteSpanModel(start = 0, length = 15, style = 0, bold = true),
            NoteSpanModel(start = 15, length = 1, attachment = "att-call-1"),
        ),
        attachments = listOf(
            NoteAttachmentModel(
                id = "att-call-1",
                kind = "audio",
                name = "Call Recording",
                durationSeconds = 7 * 60,
                recordedAtEpochSec = epochDate(2026, 11, 5, 17, 28),
                transcript = "Time by pressing pound. Our offices are located on the 3rd floor of Schmidt's Hall and are open Monday through Friday from 9am to 5pm.",
            ),
        ),
        createdAt = epochDate(2026, 11, 5, 17, 28),
        modifiedAt = epochDate(2026, 11, 5, 17, 28),
    )

    val callRecordingNote2 = NoteItemModel(
        guid = "sample-call-2",
        folderGuid = DEFAULT_ICLOUD_FOLDER_GUID,
        account = NoteAccountType.ICLOUD,
        title = "Call Recording",
        snippet = "1个录音",
        body = "Call Recording\n\uFFFC",
        spans = listOf(
            NoteSpanModel(start = 0, length = 15, style = 0, bold = true),
            NoteSpanModel(start = 15, length = 1, attachment = "att-call-2"),
        ),
        attachments = listOf(
            NoteAttachmentModel(
                id = "att-call-2",
                kind = "audio",
                name = "Call Recording",
                durationSeconds = 3 * 60 + 18,
                recordedAtEpochSec = epochDate(2026, 10, 31, 14, 10),
                transcript = "Thank you for calling. Please leave your name and number after the tone.",
            ),
        ),
        createdAt = epochDate(2026, 10, 31, 14, 10),
        modifiedAt = epochDate(2026, 10, 31, 14, 10),
    )

    val notes: List<NoteItemModel> = listOf(
        gingerNote,
        NoteItemModel(
            guid = "sample-ibadan",
            folderGuid = DEFAULT_ICLOUD_FOLDER_GUID,
            account = NoteAccountType.ICLOUD,
            title = "Ibadan,",
            snippet = "running splash of rust",
            body = "Ibadan,\nrunning splash of rust\nand gold-flung and scattered\namong seven hills like broken\nchina in the sun.\n\nGuangzhou,\nsilver\nand white 螺旋曲面\namong Canton tower like",
            spans = listOf(NoteSpanModel(start = 0, length = 8, style = 0, bold = true)),
            createdAt = epochDate(2026, 11, 13, 21, 0),
            modifiedAt = epochDate(2026, 11, 13, 21, 0),
        ),
        callRecordingNote1,
        callRecordingNote2,
        NoteItemModel(
            guid = "sample-list",
            folderGuid = DEFAULT_ICLOUD_FOLDER_GUID,
            account = NoteAccountType.ICLOUD,
            title = "Here are the items from the list:",
            snippet = "CSA visual lab",
            body = "Here are the items from the list:\nCSA visual lab\nModern Canvas\n夏嗓\n答题器\nBadminton\nCHShub\n校园信息聚合平台，食堂菜单，社团信息，资讯。平台接入多款工具，包括成绩计算和Honor roll的自动排版工具，丰富了community的资源\nTED",
            spans = listOf(NoteSpanModel(start = 0, length = 34, style = 0, bold = true)),
            createdAt = epochDate(2026, 10, 26, 9, 15),
            modifiedAt = epochDate(2026, 10, 26, 9, 15),
        ),
        NoteItemModel(
            guid = "sample-recovered",
            folderGuid = LOCAL_RECOVERED_FOLDER_GUID,
            account = NoteAccountType.LOCAL,
            title = "GPT X",
            snippet = "Recovered draft",
            body = "GPT X\nRecovered draft",
            createdAt = epochDate(2026, 10, 20, 15, 0),
            modifiedAt = epochDate(2026, 10, 20, 15, 0),
        ),
    )

    val recentNotes: List<NoteItemModel> = listOf(
        gingerNote,
        notes.last(),
        notes[4],
        callRecordingNote1,
    )
}
