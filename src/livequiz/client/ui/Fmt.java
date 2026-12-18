package livequiz.client.ui;

/** Small text helpers so numbers read the same on every screen. */
public final class Fmt {

    private Fmt() {
    }

    /** 1 → "1st", 2 → "2nd", 11 → "11th", 23 → "23rd". */
    public static String ordinal(long n) {
        long mod100 = n % 100;
        if (mod100 >= 11 && mod100 <= 13) {
            return n + "th";
        }
        return switch ((int) (n % 10)) {
            case 1 -> n + "st";
            case 2 -> n + "nd";
            case 3 -> n + "rd";
            default -> n + "th";
        };
    }

    public static String points(long n) {
        return String.format("%,d", n) + (n == 1 ? " point" : " points");
    }

    public static String plural(long n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }
}
