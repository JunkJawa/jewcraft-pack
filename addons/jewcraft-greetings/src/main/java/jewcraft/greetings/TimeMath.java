package jewcraft.greetings;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure date and time math (no Minecraft code), so it can be tested on its own:
 * sunset and sunrise for a place, the Hebrew calendar, and "which night of which greeting is it now".
 */
public final class TimeMath {
    private TimeMath() {}

    // ---------------------------------------------------------------- sunrise / sunset

    /** Sunset (rise=false) or sunrise (rise=true) for a date at a place. Null if the sun never sets or rises that day. */
    public static ZonedDateTime sun(LocalDate date, double lat, double lon, ZoneId zone, boolean rise) {
        // Sunrise equation (as in NOAA / Wikipedia), good to about a minute.
        double jdNoon = date.toEpochDay() + 2440588.0;            // Julian day at 12:00 UTC of this date
        double n = Math.ceil(jdNoon - 2451545.0 + 0.0008);
        double jStar = n - lon / 360.0;                            // lon: east positive, west negative
        double m = mod360(357.5291 + 0.98560028 * jStar);
        double mr = Math.toRadians(m);
        double c = 1.9148 * Math.sin(mr) + 0.0200 * Math.sin(2 * mr) + 0.0003 * Math.sin(3 * mr);
        double lambda = Math.toRadians(mod360(m + c + 180.0 + 102.9372));
        double jTransit = 2451545.0 + jStar + 0.0053 * Math.sin(mr) - 0.0069 * Math.sin(2 * lambda);
        double sinDec = Math.sin(lambda) * Math.sin(Math.toRadians(23.4397));
        double cosDec = Math.cos(Math.asin(sinDec));
        double phi = Math.toRadians(lat);
        double cosW = (Math.sin(Math.toRadians(-0.833)) - Math.sin(phi) * sinDec) / (Math.cos(phi) * cosDec);
        if (cosW < -1 || cosW > 1) return null;
        double w = Math.toDegrees(Math.acos(cosW));
        double jd = rise ? jTransit - w / 360.0 : jTransit + w / 360.0;
        long millis = Math.round((jd - 2440587.5) * 86400000.0);
        ZonedDateTime t = Instant.ofEpochMilli(millis).atZone(zone);
        // The equation can land on the neighbouring local day for far-off time zones; nudge it back.
        if (!t.toLocalDate().equals(date)) t = t.plusDays(date.toEpochDay() - t.toLocalDate().toEpochDay());
        return t;
    }

    private static double mod360(double x) { x %= 360.0; return x < 0 ? x + 360.0 : x; }

    // ---------------------------------------------------------------- time rules ("sunset-18", "18:00", ...)

    /** A time of day: sunset, sunrise, midnight, noon or HH:mm, plus an offset in minutes ("sunset-18"). */
    public record TimeRule(String base, LocalTime clock, int offsetMinutes) {
        public static TimeRule parse(String s) {
            String t = s.trim().toLowerCase(Locale.ROOT).replace(" ", "");
            int off = 0;
            int sign = Math.max(t.lastIndexOf('+'), t.lastIndexOf('-'));
            if (sign > 0 && !t.substring(0, sign).isEmpty()) {
                String num = t.substring(sign + 1).replace("min", "").replace("m", "");
                off = Integer.parseInt(num) * (t.charAt(sign) == '-' ? -1 : 1);
                t = t.substring(0, sign);
            }
            switch (t) {
                case "sunset": case "sundown": return new TimeRule("sunset", null, off);
                case "sunrise": return new TimeRule("sunrise", null, off);
                case "midnight": return new TimeRule("clock", LocalTime.MIDNIGHT, off);
                case "noon": return new TimeRule("clock", LocalTime.NOON, off);
                default: return new TimeRule("clock", LocalTime.parse(t.length() == 4 ? "0" + t : t), off);
            }
        }

        /** True when this time is in the evening, so a holiday that starts on a Hebrew date begins the evening before. */
        public boolean isEvening() {
            return base.equals("sunset") || (clock != null && clock.getHour() >= 12);
        }

        public ZonedDateTime on(LocalDate date, Place p) {
            ZonedDateTime t = null;
            if (base.equals("sunset") || base.equals("sunrise")) t = sun(date, p.lat(), p.lon(), p.zone(), base.equals("sunrise"));
            if (t == null) t = date.atTime(base.equals("sunrise") ? LocalTime.of(6, 0) : base.equals("sunset") ? LocalTime.of(18, 0) : clock).atZone(p.zone());
            return t.plusMinutes(offsetMinutes);
        }
    }

    public record Place(String name, double lat, double lon, ZoneId zone) {}

    // ---------------------------------------------------------------- Hebrew calendar (Reingold & Dershowitz)

    private static final long HEBREW_EPOCH = -1373427; // fixed day (RD) of 1 Tishrei, year 1
    private static final long RD_OF_1970 = 719163;

    public static boolean hebrewLeap(long y) { return Math.floorMod(7 * y + 1, 19) < 7; }

    private static long elapsedDays(long y) {
        long monthsElapsed = Math.floorDiv(235 * y - 234, 19);
        long partsElapsed = 12084 + 13753 * monthsElapsed;
        long day = 29 * monthsElapsed + Math.floorDiv(partsElapsed, 25920);
        return Math.floorMod(3 * (day + 1), 7) < 3 ? day + 1 : day;
    }

    private static long yearCorrection(long y) {
        long ny0 = elapsedDays(y - 1), ny1 = elapsedDays(y), ny2 = elapsedDays(y + 1);
        if (ny2 - ny1 == 356) return 2;
        if (ny1 - ny0 == 382) return 1;
        return 0;
    }

    private static long newYear(long y) { return HEBREW_EPOCH + elapsedDays(y) + yearCorrection(y); }

    private static long daysInYear(long y) { return newYear(y + 1) - newYear(y); }

    /** Months: 1 Nisan, 2 Iyar, 3 Sivan, 4 Tammuz, 5 Av, 6 Elul, 7 Tishrei, 8 Cheshvan, 9 Kislev, 10 Tevet, 11 Shevat, 12 Adar (Adar I), 13 Adar II. */
    private static int monthLength(int m, long y) {
        if (m == 2 || m == 4 || m == 6 || m == 10 || m == 13) return 29;
        if (m == 12 && !hebrewLeap(y)) return 29;
        long len = daysInYear(y);
        if (m == 8 && !(len == 355 || len == 385)) return 29;
        if (m == 9 && (len == 353 || len == 383)) return 29;
        return 30;
    }

    private static long fixedFromHebrew(long y, int m, int d) {
        long days = newYear(y) + d - 1;
        int last = hebrewLeap(y) ? 13 : 12;
        if (m < 7) {
            for (int i = 7; i <= last; i++) days += monthLength(i, y);
            for (int i = 1; i < m; i++) days += monthLength(i, y);
        } else {
            for (int i = 7; i < m; i++) days += monthLength(i, y);
        }
        return days;
    }

    public static LocalDate gregorianFromHebrew(long y, int m, int d) {
        if (m == 13 && !hebrewLeap(y)) m = 12;               // Adar II in a normal year is just Adar
        d = Math.min(d, monthLength(m, y));
        return LocalDate.ofEpochDay(fixedFromHebrew(y, m, d) - RD_OF_1970);
    }

    public static long hebrewYearOf(LocalDate g) {
        long rd = g.toEpochDay() + RD_OF_1970;
        long y = g.getYear() + 3761;
        while (newYear(y) > rd) y--;
        while (newYear(y + 1) <= rd) y++;
        return y;
    }

    /** "25 Kislev", "Kislev 25", "14 Adar", "15 Nisan". Returns {month, day}; month 0 means the name was not understood. */
    public static int[] parseHebrewDate(String s) {
        String t = s.trim().toLowerCase(Locale.ROOT).replace(",", " ").replaceAll("\\s+", " ");
        int day = -1;
        StringBuilder name = new StringBuilder();
        for (String w : t.split(" ")) {
            if (w.matches("\\d+")) day = Integer.parseInt(w);
            else name.append(name.length() > 0 ? " " : "").append(w);
        }
        String n = name.toString().replace("'", "").replace("-", " ");
        int m;
        switch (n) {
            case "nisan": case "nissan": m = 1; break;
            case "iyar": case "iyyar": m = 2; break;
            case "sivan": m = 3; break;
            case "tammuz": case "tamuz": m = 4; break;
            case "av": case "menachem av": m = 5; break;
            case "elul": m = 6; break;
            case "tishrei": case "tishri": m = 7; break;
            case "cheshvan": case "heshvan": case "marcheshvan": case "marheshvan": m = 8; break;
            case "kislev": m = 9; break;
            case "tevet": case "teves": m = 10; break;
            case "shevat": case "shvat": case "shevet": m = 11; break;
            case "adar i": case "adar 1": case "adar aleph": m = 12; break;
            case "adar": case "adar ii": case "adar 2": case "adar bet": case "adar beit": m = 13; break; // Purim-style: Adar II in leap years
            default: m = 0;
        }
        return new int[]{m, day};
    }

    // ---------------------------------------------------------------- which night is it?

    /** What a greeting is "right now": which occurrence (its first day) and which night, 1 based. */
    public record Active(LocalDate occurrence, int night, ZonedDateTime start, ZonedDateTime end) {}

    /**
     * @param fixedStart  a Gregorian first day, or null when hebrew is used
     * @param repeat      "none", "weekly" or "yearly" (Hebrew dates always repeat yearly)
     * @param hebrew      {month, day} or null
     */
    public static Active findActive(ZonedDateTime now, Place place, LocalDate fixedStart, String repeat, int[] hebrew,
                                    int nights, TimeRule startsAt, TimeRule endsAt, boolean eve) {
        LocalDate today = now.withZoneSameInstant(place.zone()).toLocalDate();
        List<LocalDate> candidates = new ArrayList<>();
        if (hebrew != null) {
            long hy = hebrewYearOf(today);
            for (long y = hy - 1; y <= hy + 1; y++) {
                LocalDate g = gregorianFromHebrew(y, hebrew[0], hebrew[1]);
                candidates.add(eve ? g.minusDays(1) : g);
            }
        } else if (fixedStart != null) {
            switch (repeat == null ? "none" : repeat.toLowerCase(Locale.ROOT)) {
                case "weekly": {
                    long diff = ChronoUnit.DAYS.between(fixedStart, today);
                    if (diff < 0) { candidates.add(fixedStart); break; }
                    long k = diff / 7;
                    for (long i = Math.max(0, k - (nights / 7) - 1); i <= k; i++) candidates.add(fixedStart.plusWeeks(i));
                    break;
                }
                case "yearly": case "annually": {
                    for (int y = today.getYear() - 1; y <= today.getYear(); y++) {
                        if (y >= fixedStart.getYear()) candidates.add(fixedStart.withYear(y));
                    }
                    break;
                }
                default: candidates.add(fixedStart);
            }
        }
        for (LocalDate d : candidates) {
            for (int i = 1; i <= nights; i++) {
                ZonedDateTime s = startsAt.on(d.plusDays(i - 1), place);
                ZonedDateTime e = (i < nights ? startsAt : endsAt).on(d.plusDays(i), place);
                if (!now.isBefore(s) && now.isBefore(e)) return new Active(d, i, s, e);
            }
        }
        return null;
    }

    /** For a greeting with no date: today's period, from the day boundary (e.g. midnight or sunset) to the next one. */
    public static Active findDaily(ZonedDateTime now, Place place, TimeRule boundary) {
        LocalDate today = now.withZoneSameInstant(place.zone()).toLocalDate();
        ZonedDateTime s = boundary.on(today, place);
        if (!now.isBefore(s)) return new Active(today, 1, s, boundary.on(today.plusDays(1), place));
        return new Active(today.minusDays(1), 1, boundary.on(today.minusDays(1), place), s);
    }

    // ---------------------------------------------------------------- words

    private static final String[] WORDS = {"zeroth", "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth",
            "ninth", "tenth", "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth",
            "eighteenth", "nineteenth", "twentieth"};

    public static String ordinalWord(int n) { return n >= 0 && n < WORDS.length ? WORDS[n] : ordinalNumber(n); }

    public static String ordinalNumber(int n) {
        int h = n % 100, t = n % 10;
        String suf = (h >= 11 && h <= 13) ? "th" : t == 1 ? "st" : t == 2 ? "nd" : t == 3 ? "rd" : "th";
        return n + suf;
    }
}
