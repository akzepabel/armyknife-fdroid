import java.util.Locale;
/** java CountryNames.java → "ISO\tEnglish name"; with "iso3" → "ISO\tISO alpha-3". */
public class CountryNames {
    public static void main(String[] a) {
        boolean iso3 = a.length > 0 && a[0].equals("iso3");
        for (String iso : Locale.getISOCountries()) System.out.println(iso + "\t" + (iso3 ? new Locale("", iso).getISO3Country() : new Locale("", iso).getDisplayCountry(Locale.ENGLISH)));
        System.out.println("XK\t" + (iso3 ? "XKX" : "Kosovo"));
    }
}
