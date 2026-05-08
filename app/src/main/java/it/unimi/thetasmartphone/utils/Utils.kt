package it.unimi.thetasmartphone.utils

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.sqrt

fun Long.toReadableDate(): String {
    val dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(this), ZoneId.systemDefault())
    val formatter = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")
    return dateTime.format(formatter)
}

fun removeOutliers(data: List<Double>, threshold: Double = 2.0): List<Double> {
    if (data.size < 2) return data

    val mean = data.average()
    val stdDev = sqrt(data.sumOf { (it - mean) * (it - mean) } / data.size)

    val lowerBound = mean - threshold * stdDev
    val upperBound = mean + threshold * stdDev

    return data.filter { it in lowerBound..upperBound }
}
