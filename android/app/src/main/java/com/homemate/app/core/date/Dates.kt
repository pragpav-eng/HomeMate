package com.homemate.app.core.date

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val india: ZoneId = ZoneId.of("Asia/Kolkata")
private val shown = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

fun todayInIndia(): String = LocalDate.now(india).toString()

/** "2026-01-31" → "31 Jan 2026". */
fun formatDate(date: String): String = LocalDate.parse(date).format(shown)

/** The Material date picker works in UTC milliseconds. */
fun dateToPickerMillis(date: String): Long =
    LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun pickerMillisToDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
