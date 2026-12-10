package at.spengergasse.VAG_Diplomarbeit.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.List;
import java.util.Set;

final class RentalLogistics {
    private static final Set<MonthDay> FIXED_HOLIDAYS = Set.of(
            MonthDay.of(1, 1), MonthDay.of(1, 6), MonthDay.of(5, 1), MonthDay.of(8, 15),
            MonthDay.of(10, 26), MonthDay.of(11, 1), MonthDay.of(12, 8), MonthDay.of(12, 25), MonthDay.of(12, 26));

    private RentalLogistics() {}

    static List<LocalDate> holidays(LocalDate from, LocalDate through) {
        return from.datesUntil(through.plusDays(1)).filter(RentalLogistics::isHoliday).toList();
    }

    static boolean isServiceDay(LocalDate date) {
        return date.getDayOfWeek().getValue() <= DayOfWeek.FRIDAY.getValue() && !isHoliday(date);
    }

    static LocalDate deliveryDay(LocalDate start) {
        return adjacentServiceDay(start, -1);
    }

    static LocalDate pickupDay(LocalDate end) {
        return adjacentServiceDay(end, 1);
    }

    private static LocalDate adjacentServiceDay(LocalDate date, int direction) {
        var day = date.plusDays(direction);
        while (!isServiceDay(day)) {
            day = day.plusDays(direction);
        }
        return day;
    }

    private static boolean isHoliday(LocalDate date) {
        if (FIXED_HOLIDAYS.contains(MonthDay.from(date))) return true;
        var easter = easterSunday(date.getYear());
        return date.equals(easter.plusDays(1)) || date.equals(easter.plusDays(39))
                || date.equals(easter.plusDays(50)) || date.equals(easter.plusDays(60));
    }

    // Gregorian computus (Meeus/Jones/Butcher).
    private static LocalDate easterSunday(int year) {
        int goldenNumber = year % 19;
        int century = year / 100;
        int yearWithinCentury = year % 100;
        int lunarCorrection = (century - (century + 8) / 25 + 1) / 3;
        int epact = (19 * goldenNumber + century - century / 4 - lunarCorrection + 15) % 30;
        int weekdayCorrection = (32 + 2 * (century % 4) + 2 * (yearWithinCentury / 4)
                - epact - yearWithinCentury % 4) % 7;
        int springDay = epact + weekdayCorrection
                - 7 * ((goldenNumber + 11 * epact + 22 * weekdayCorrection) / 451) + 114;
        return LocalDate.of(year, springDay / 31, springDay % 31 + 1);
    }
}
