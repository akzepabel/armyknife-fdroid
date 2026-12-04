import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * java -cp <sdk-common, common, guava jars> SvgToVector.java in.svg out.xml
 * Android Studio's own SVG → VectorDrawable converter; prints its warnings, exits 1 when it fails.
 */
public class SvgToVector {
    public static void main(String[] a) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String warnings = com.android.ide.common.vectordrawable.Svg2Vector.parseSvgToXml(Path.of(a[0]), out);
        if (!warnings.isEmpty()) System.err.println(a[0] + ": " + warnings);
        if (out.size() == 0) System.exit(1);
        Files.write(Path.of(a[1]), out.toByteArray());
    }
}
