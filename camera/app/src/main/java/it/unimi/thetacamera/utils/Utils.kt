package it.unimi.thetacamera.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun Long.toReadableDate(): String {
    val formatter = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.ITALY)
    return formatter.format(this.toDate())
}

fun Long.toDate(): Date {
    return Date(this)
}
