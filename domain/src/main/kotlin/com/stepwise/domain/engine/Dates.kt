package com.stepwise.domain.engine

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus

fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)

fun LocalDate.firstOfMonth(): LocalDate = LocalDate(year, month, 1)

fun LocalDate.plusMonths(months: Int): LocalDate = plus(months, DateTimeUnit.MONTH)

fun LocalDate.lengthOfMonth(): Int = firstOfMonth().plusMonths(1).minus(1, DateTimeUnit.DAY).day

fun LocalDate.weekStart(first: kotlinx.datetime.DayOfWeek): LocalDate =
    plusDays(-((dayOfWeek.ordinal - first.ordinal + DAYS_IN_WEEK) % DAYS_IN_WEEK))

fun daysFrom(
    start: LocalDate,
    end: LocalDate,
): Sequence<LocalDate> = (0..start.daysUntil(end)).asSequence().map(start::plusDays)

const val DAYS_IN_WEEK = 7
